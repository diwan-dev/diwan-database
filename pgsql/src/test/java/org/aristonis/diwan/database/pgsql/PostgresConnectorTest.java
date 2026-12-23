// --- about start ---
// desc: Tests PostgreSQL connector URL building, options read from the config source and
//   migration lock naming, with no value trimmed.
// outline: PostgresConnectorTest
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.aristonis.diwan.contracts.config.DiwanContractsConfigException;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DatabaseConfigException;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.exception.DriverException;
import org.aristonis.diwan.database.exception.QueryException;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.aristonis.diwan.database.manager.ConnectionConfig;
import org.aristonis.diwan.database.manager.DatabaseConfig;
import org.aristonis.diwan.database.manager.DatabaseManager;
import org.aristonis.diwan.database.migrations.Migration;
import org.aristonis.diwan.database.migrations.Migrator;
import org.aristonis.diwan.database.pgsql.fixtures.PostgresServer;
import org.aristonis.diwan.database.schema.Schema;
import org.aristonis.diwan.database.seeding.SeedContext;
import org.aristonis.diwan.database.seeding.Seeder;
import org.aristonis.diwan.database.seeding.Seeding;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;

class PostgresConnectorTest {

    private static final long SHORT_WAIT_MILLIS = 300;

    private static final String LOCK_WAIT_KEY = "database.connections.main.lock_wait";

    // Keys are relative to the connection "main"; pairs are key, value, key, value.
    private static ConnectionConfig pg(String... pairs) {
        Map<String, String> keys = TestConfigs.map("driver", "pgsql");
        keys.putAll(TestConfigs.map(pairs));
        return TestConfigs.connection("main", keys);
    }

    private static ConnectionConfig pgHost(String... pairs) {
        String[] all = new String[pairs.length + 4];
        all[0] = "host";
        all[1] = "h";
        all[2] = "database";
        all[3] = "d";
        System.arraycopy(pairs, 0, all, 4, pairs.length);
        return pg(all);
    }

    private static PostgresMigrationLock connectorLock(DataSource source, String... options) {
        return (PostgresMigrationLock) new PostgresConnector().lock(pgHost(options), source).get();
    }

    @Test
    void theMigrationLockOptionNamesTheLockSoTheSameNameBlocks() {
        DataSource source = PostgresServer.dataSource(PostgresServer.newDatabaseName());
        PostgresMigrationLock holder = connectorLock(source, "migration_lock", "team-a");
        PostgresMigrationLock sameName = new PostgresMigrationLock(source, "team-a", SHORT_WAIT_MILLIS,
                TimeUnit.MILLISECONDS);
        holder.acquire();
        try {
            assertEquals(DiwanDatabaseErrorCode.MIGRATION_LOCK_TIMEOUT,
                    assertThrows(DiwanDatabaseException.class, sameName::acquire).errorCode());
        } finally {
            holder.release();
        }
    }

    @Test
    void twoConnectorLocksWithDifferentOptionNamesAreHeldAtTheSameTime() {
        DataSource source = PostgresServer.dataSource(PostgresServer.newDatabaseName());
        PostgresMigrationLock first = connectorLock(source, "migration_lock", "team-a");
        PostgresMigrationLock second = connectorLock(source, "migration_lock", "team-b");
        first.acquire();
        try {
            assertDoesNotThrow(second::acquire);
        } finally {
            second.release();
            first.release();
        }
    }

    @Test
    void aLockWithoutTheOptionUsesTheDefaultName() {
        DataSource source = PostgresServer.dataSource(PostgresServer.newDatabaseName());
        PostgresMigrationLock holder = connectorLock(source);
        PostgresMigrationLock defaultName = new PostgresMigrationLock(source, PostgresMigrationLock.DEFAULT_NAME,
                SHORT_WAIT_MILLIS, TimeUnit.MILLISECONDS);
        holder.acquire();
        try {
            assertEquals(DiwanDatabaseErrorCode.MIGRATION_LOCK_TIMEOUT,
                    assertThrows(DiwanDatabaseException.class, defaultName::acquire).errorCode());
        } finally {
            holder.release();
        }
    }

    @Test
    void aBlankMigrationLockOptionIsRefusedNamingTheConnectionAndOption() {
        DataSource source = new PGSimpleDataSource();
        for (String blank : new String[] {"", "   ", "\n", "\r\n", "\t"}) {
            DatabaseConfigException error = assertThrows(DatabaseConfigException.class,
                    () -> connectorLock(source, "migration_lock", blank));

            assertTrue(error.getMessage().contains("main") && error.getMessage().contains("migration_lock"),
                    error.getMessage());
            assertEquals("migration_lock", error.key().orElse(null));
        }
    }

    @Test
    void aMigrationLockNameIsKeptAsWrittenWithSpacesAndLineBreaks() {
        DataSource source = PostgresServer.dataSource(PostgresServer.newDatabaseName());
        for (String written : new String[] {" name ", "name\n", "\tname", "name\r\n"}) {
            PostgresMigrationLock configured = connectorLock(source, "migration_lock", written);
            configured.acquire();
            try {
                PostgresMigrationLock sameText = new PostgresMigrationLock(source, written,
                        SHORT_WAIT_MILLIS, TimeUnit.MILLISECONDS);
                PostgresMigrationLock trimmed = new PostgresMigrationLock(source, written.trim());

                assertEquals(DiwanDatabaseErrorCode.MIGRATION_LOCK_TIMEOUT,
                        assertThrows(DiwanDatabaseException.class, sameText::acquire).errorCode());
                assertDoesNotThrow(trimmed::acquire);
                trimmed.release();
            } finally {
                configured.release();
            }
        }
    }

    @Test
    void aMigrationLockStoredAsNullOrMissingUsesTheDefaultName() {
        DataSource source = PostgresServer.dataSource(PostgresServer.newDatabaseName());

        PostgresMigrationLock stored = connectorLock(source, "migration_lock", null);
        PostgresMigrationLock missing = connectorLock(source);
        PostgresMigrationLock probe = new PostgresMigrationLock(source, PostgresMigrationLock.DEFAULT_NAME,
                SHORT_WAIT_MILLIS, TimeUnit.MILLISECONDS);
        stored.acquire();
        try {
            assertEquals(DiwanDatabaseErrorCode.MIGRATION_LOCK_TIMEOUT,
                    assertThrows(DiwanDatabaseException.class, probe::acquire).errorCode());
        } finally {
            stored.release();
        }
        missing.acquire();
        try {
            assertEquals(DiwanDatabaseErrorCode.MIGRATION_LOCK_TIMEOUT,
                    assertThrows(DiwanDatabaseException.class, probe::acquire).errorCode());
        } finally {
            missing.release();
        }
    }

    @Test
    void theUrlComesFromHostPortAndDatabaseWithPort5432ByDefault() {
        assertEquals("jdbc:postgresql://db.local:5432/app",
                PostgresConnector.jdbcUrl(pg("host", "db.local", "database", "app")));
        assertEquals("jdbc:postgresql://db.local:6543/app",
                PostgresConnector.jdbcUrl(pg("host", "db.local", "port", "6543", "database", "app")));
    }

    @Test
    void anIpv6HostIsBracketedAndTheDatabaseIsEncoded() {
        assertEquals("jdbc:postgresql://[::1]:5432/my%20db",
                PostgresConnector.jdbcUrl(pg("host", "::1", "database", "my db")));
    }

    @Test
    void aHostThatCouldInjectUrlPartsIsRefusedWithoutEchoingIt() {
        String[] bad = {"h:5432/db?sslmode=disable", "h?x=1", "h#f", "h&a=b", "h;x", "h=1",
                "user@h", "h h", "h\n", "h%41", "h\\x", "", "[::1", "[]"};
        for (String host : bad) {
            DatabaseConfigException error = assertThrows(DatabaseConfigException.class,
                    () -> PostgresConnector.jdbcUrl(pg("host", host, "database", "d")), host);

            assertTrue(error.getMessage().contains("main") && error.getMessage().contains("host"));
        }
    }

    @Test
    void aSecretLikeBadHostIsNeverEchoed() {
        DatabaseConfigException error = assertThrows(DatabaseConfigException.class,
                () -> PostgresConnector.jdbcUrl(pg("host", "zq9-secret/x", "database", "d")));

        TestConfigs.assertNoValue(error, "zq9-secret");
    }

    @Test
    void aReadSideHostIsRefusedTheSameWay() {
        ConnectionConfig config = pg("host", "primary", "database", "d", "read.host", "r?x=1");

        assertThrows(DatabaseConfigException.class,
                () -> PostgresConnector.jdbcUrl(config.readConfig().get()));
    }

    @Test
    void plainHostsAddressesAndHostListsAreAccepted() {
        assertEquals("jdbc:postgresql://db.example.com:5432/d",
                PostgresConnector.jdbcUrl(pg("host", "db.example.com", "database", "d")));
        assertEquals("jdbc:postgresql://10.0.0.1:5432/d",
                PostgresConnector.jdbcUrl(pg("host", "10.0.0.1", "database", "d")));
        assertEquals("jdbc:postgresql://[::1]:5432/d",
                PostgresConnector.jdbcUrl(pg("host", "[::1]", "database", "d")));
        assertEquals("jdbc:postgresql://[fe80::1%25eth0]:5432/d",
                PostgresConnector.jdbcUrl(pg("host", "[fe80::1%25eth0]", "database", "d")));
        assertEquals("jdbc:postgresql://h1,h2:5432/d",
                PostgresConnector.jdbcUrl(pg("host", "h1,h2", "database", "d")));
    }

    @Test
    void sslmodeAndSearchPathBecomeUrlParameters() {
        String url = PostgresConnector.jdbcUrl(
                pgHost("sslmode", "require", "search_path", "tenant_1"));

        assertEquals("jdbc:postgresql://h:5432/d?sslmode=require&currentSchema=tenant_1", url);
    }

    @Test
    void theSchemaOptionIsAnAliasOfSearchPath() {
        assertTrue(PostgresConnector.jdbcUrl(pgHost("schema", "s"))
                .endsWith("?currentSchema=s"));
    }

    @Test
    void anExplicitUrlIsKeptAndKeepsItsOwnParameters() {
        String url = PostgresConnector.jdbcUrl(pg("url", "jdbc:postgresql://x/y?sslmode=disable",
                "sslmode", "require", "search_path", "s"));

        assertEquals("jdbc:postgresql://x/y?sslmode=disable&currentSchema=s", url);
    }

    @Test
    void thePasswordNeverEntersTheUrl() {
        String url = PostgresConnector.jdbcUrl(pgHost("username", "u", "password", "s3cret"));

        assertFalse(url.contains("s3cret"), url);
        assertFalse(url.contains("password"), url);
    }

    @Test
    void aMissingHostOrDatabaseNamesTheConnection() {
        DatabaseConfigException noHost = assertThrows(DatabaseConfigException.class,
                () -> PostgresConnector.jdbcUrl(pg("database", "d")));
        DatabaseConfigException noDatabase = assertThrows(DatabaseConfigException.class,
                () -> PostgresConnector.jdbcUrl(pg("host", "h")));

        assertTrue(noHost.getMessage().contains("main") && noHost.getMessage().contains("host"));
        assertTrue(noDatabase.getMessage().contains("main") && noDatabase.getMessage().contains("database"));
    }

    @Test
    void theDriverNameIsPgsqlAndALockIsOffered() {
        PostgresConnector connector = new PostgresConnector();
        PGSimpleDataSource source = new PGSimpleDataSource();

        assertEquals("pgsql", connector.driver());
        assertTrue(connector.lock(pgHost(), source).get() instanceof PostgresMigrationLock);
    }

    @Test
    void liveManagerMigratesAndSeedsOverHostAndPort() {
        String database = PostgresServer.newDatabaseName();
        PGSimpleDataSource server = PostgresServer.dataSource(database);
        DatabaseConfig all = TestConfigs.config(TestConfigs.map("database.default", "main",
                "database.connections.main.driver", "pgsql",
                "database.connections.main.host", server.getServerNames()[0],
                "database.connections.main.port", String.valueOf(server.getPortNumbers()[0]),
                "database.connections.main.database", database,
                "database.connections.main.username", "postgres"));

        try (DatabaseManager manager = DatabaseManager.builder().config(all).connector(new PostgresConnector())
                .build()) {
            Migrator.of(manager, "main").add(users()).build().run();
            Seeding.run(manager, () -> seeder("Ann", "Bob"));

            assertEquals(2, manager.query().table("users").count());
        }
    }

    @Test
    void liveManagerUsesASuppliedDataSource() {
        String database = PostgresServer.newDatabaseName();
        PGSimpleDataSource source = PostgresServer.dataSource(database);
        DatabaseConfig all = TestConfigs.config(TestConfigs.map("database.default", "main",
                "database.connections.main.driver", "pgsql"));

        try (DatabaseManager manager = DatabaseManager.builder().config(all).connector(new PostgresConnector())
                .dataSource("main", () -> source).build()) {
            Migrator.of(manager, "main").add(users()).build().run();

            assertTrue(manager.schema().hasTable("users"));
        }
    }

    private static Connection live(String database, String... options) {
        PGSimpleDataSource server = PostgresServer.dataSource(database);
        Map<String, String> keys = TestConfigs.map("driver", "pgsql",
                "host", server.getServerNames()[0], "port", String.valueOf(server.getPortNumbers()[0]),
                "database", database, "username", "postgres");
        keys.putAll(TestConfigs.map(options));
        return new PostgresConnector().connect(TestConfigs.connection("main", keys), null);
    }

    @Test
    void theTimezoneOptionSetsTheSessionTimeZone() {
        Connection db = live(PostgresServer.newDatabaseName(), "timezone", "UTC");

        assertEquals("UTC", db.scalar("show timezone").get());
    }

    @Test
    void aConnectionBuiltByTheConnectorUsesThePostgresDialect() {
        Connection db = live(PostgresServer.newDatabaseName());

        assertEquals("postgresql", db.getDriverInfo().dialect());
    }

    @Test
    void aFirstAcquireThatFailsWithCannotConnectNowIsALostConnection() {
        DataSource starting = (DataSource) Proxy.newProxyInstance(PostgresConnectorTest.class.getClassLoader(),
                new Class<?>[] {DataSource.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getConnection")) {
                        throw new SQLException("the database system is starting up", "57P03");
                    }
                    return null;
                });
        Connection db = new PostgresConnector().connect(pg(), starting);

        QueryException thrown = assertThrows(QueryException.class, db::getDriverInfo);

        DriverException failure = assertInstanceOf(DriverException.class, thrown.getCause());
        assertTrue(failure.kinds().contains(DriverFailureKind.CONNECTION_LOST), failure.kinds().toString());
        assertFalse(failure.isConcurrencyFailure());
    }

    @Test
    void theTimezoneOptionDoesNotChangeTheUrl() {
        String url = PostgresConnector.jdbcUrl(pgHost("timezone", "+03:00"));

        assertEquals("jdbc:postgresql://h:5432/d", url);
    }

    @Test
    void aSuppliedDataSourceGetsTheTimezoneToo() {
        PGSimpleDataSource source = PostgresServer.dataSource(PostgresServer.newDatabaseName());
        ConnectionConfig config = pg("timezone", "Asia/Tokyo");

        Connection db = new PostgresConnector().connect(config, source);

        assertEquals("Asia/Tokyo", db.scalar("show timezone").get());
    }

    @Test
    void theTimezoneSurvivesARollbackOnAConnectionThatComesWithAutoCommitOff() throws SQLException {
        PGSimpleDataSource server = PostgresServer.dataSource(PostgresServer.newDatabaseName());
        DataSource manualCommit = new PGSimpleDataSource() {
            private static final long serialVersionUID = 1L;

            @Override
            public java.sql.Connection getConnection() throws SQLException {
                java.sql.Connection connection = server.getConnection();
                connection.setAutoCommit(false);
                return connection;
            }
        };

        try (java.sql.Connection connection = new SessionTimeZoneDataSource(manualCommit, java.time.ZoneId.of("Asia/Tokyo"))
                .getConnection()) {
            assertFalse(connection.getAutoCommit());
            connection.rollback();
            try (Statement statement = connection.createStatement();
                    ResultSet zone = statement.executeQuery("show timezone")) {
                assertTrue(zone.next());
                assertEquals("Asia/Tokyo", zone.getString(1));
            }
        }
    }

    @Test
    void noTimezoneOptionLeavesTheUrlUntouched() {
        assertEquals("jdbc:postgresql://h:5432/d",
                PostgresConnector.jdbcUrl(pgHost()));
    }

    @Test
    void anInvalidTimezoneIsRefusedNamingTheOptionWithoutEchoingIt() {
        ConnectionConfig config = pgHost("timezone", "UTC'; drop table x");

        DatabaseConfigException error = assertThrows(DatabaseConfigException.class,
                () -> new PostgresConnector().connect(config, null));

        assertTrue(error.getMessage().contains("timezone"));
        assertFalse(error.getMessage().contains("drop table"));
        TestConfigs.assertNoValue(error, "drop table");
    }

    @Test
    void aTimezoneWithSpacesAroundItIsRefusedAndNotTrimmed() {
        for (String written : new String[] {" Asia/Dubai ", "Asia/Dubai\n", "\tAsia/Dubai"}) {
            ConnectionConfig config = pgHost("timezone", written);

            DatabaseConfigException error = assertThrows(DatabaseConfigException.class,
                    () -> new PostgresConnector().connect(config, new PGSimpleDataSource()));

            assertTrue(error.getMessage().contains("timezone"), error.getMessage());
            TestConfigs.assertNoValue(error, "Asia/Dubai");
        }
    }

    @Test
    void timezoneAndSearchPathBothApply() {
        String database = PostgresServer.newDatabaseName();
        Connection setup = Connection.builder().name("setup").dataSource(PostgresServer.dataSource(database)).build();
        setup.statement("create schema tenant_1");

        Connection db = live(database, "timezone", "UTC", "search_path", "tenant_1");

        assertEquals("UTC", db.scalar("show timezone").get());
        assertEquals("tenant_1", db.scalar("select current_schema()").get());
    }

    @Test
    void aReadHostKeepsTheSslmodeSchemaAndLockTimeoutOfTheBaseAndReplacesTheHost() {
        ConnectionConfig config = pg("host", "primary", "database", "d", "sslmode", "require",
                "search_path", "tenant_1", "lock_wait", "1000", "read.host", "replica");

        String readUrl = PostgresConnector.jdbcUrl(config.readConfig().get());
        String writeUrl = PostgresConnector.jdbcUrl(config);

        assertTrue(readUrl.startsWith("jdbc:postgresql://replica:5432/d?"), readUrl);
        assertTrue(readUrl.contains("sslmode=require"), readUrl);
        assertTrue(readUrl.contains("currentSchema=tenant_1"), readUrl);
        assertTrue(readUrl.contains("lock_timeout"), readUrl);
        assertTrue(readUrl.contains("lock_timeout%3D1000"), readUrl);
        assertEquals(writeUrl.replace("//primary:", "//replica:"), readUrl);
    }

    @Test
    void aReadUrlWithTargetServerTypeAndLoadBalanceHostsIsUsedAsGiven() {
        String given = "jdbc:postgresql://r1,r2/d?targetServerType=secondary&loadBalanceHosts=true";
        ConnectionConfig config = pg("host", "primary", "database", "d", "read.url", given);

        String readUrl = PostgresConnector.jdbcUrl(config.readConfig().get());

        assertEquals(given, readUrl);
    }

    @Test
    void aReadSideDoesNotChangeTheWriteUrl() {
        ConnectionConfig plain = pg("host", "primary", "database", "d", "sslmode", "require");
        ConnectionConfig withRead = pg("host", "primary", "database", "d", "sslmode", "require",
                "read.host", "replica", "read.port", "6543");

        assertEquals(PostgresConnector.jdbcUrl(plain), PostgresConnector.jdbcUrl(withRead));
    }

    @Test
    void aLockWaitInMillisecondsBecomesTheSessionLockTimeout() {
        String url = PostgresConnector.jdbcUrl(pgHost("lock_wait", "5000"));

        assertEquals("jdbc:postgresql://h:5432/d?options=-c%20lock_timeout%3D5000", url);
    }

    @Test
    void aLockWaitIsAddedAfterAnOptionsParameterTheUrlAlreadyHas() {
        String url = PostgresConnector.jdbcUrl(
                pg("url", "jdbc:postgresql://x/y?options=-c%20search_path%3Dz", "lock_wait", "250"));

        assertEquals("jdbc:postgresql://x/y?options=-c%20search_path%3Dz%20-c%20lock_timeout%3D250", url);
    }

    @Test
    void aLockWaitWithAUnitIsRefusedByTheContractsErrorNamingTheKey() {
        for (String written : new String[] {"5s", "500ms", "5000\n"}) {
            ConnectionConfig config = pgHost("lock_wait", written);

            DiwanContractsConfigException error = assertThrows(DiwanContractsConfigException.class,
                    () -> PostgresConnector.jdbcUrl(config));

            assertEquals(LOCK_WAIT_KEY, error.context().get("key"));
            TestConfigs.assertNoValue(error, written);
        }
    }

    @Test
    void aLockWaitOutOfRangeIsRefusedAndTheMessageHasNoValue() {
        for (String written : new String[] {"0", "-7", "2147483648"}) {
            ConnectionConfig config = pgHost("lock_wait", written);

            DatabaseConfigException error = assertThrows(DatabaseConfigException.class,
                    () -> PostgresConnector.jdbcUrl(config));

            assertEquals("lock_wait", error.key().orElse(null));
            if (written.length() > 1) {
                TestConfigs.assertNoValue(error, written);
            }
        }
    }

    @Test
    void aLockWaitStoredAsNullOrMissingAddsNothing() {
        assertEquals("jdbc:postgresql://h:5432/d", PostgresConnector.jdbcUrl(pgHost("lock_wait", null)));
        assertEquals("jdbc:postgresql://h:5432/d", PostgresConnector.jdbcUrl(pgHost()));
    }

    @Test
    void sslmodeSearchPathAndSchemaStoredAsNullOrMissingAddNothing() {
        String stored = PostgresConnector.jdbcUrl(
                pgHost("sslmode", null, "search_path", null, "schema", null));
        String missing = PostgresConnector.jdbcUrl(pgHost());

        assertEquals("jdbc:postgresql://h:5432/d", stored);
        assertEquals("jdbc:postgresql://h:5432/d", missing);
    }

    @Test
    void aSearchPathStoredAsNullFallsBackToTheSchemaAlias() {
        String url = PostgresConnector.jdbcUrl(pgHost("search_path", null, "schema", "s"));

        assertEquals("jdbc:postgresql://h:5432/d?currentSchema=s", url);
    }

    @Test
    void sslmodeAndSearchPathValuesAreAddedAsWrittenWithNoTrimming() {
        String url = PostgresConnector.jdbcUrl(pgHost("sslmode", " require ", "search_path", "a\nb"));

        assertEquals("jdbc:postgresql://h:5432/d?sslmode=%20require%20&currentSchema=a%0Ab", url);
    }

    @Test
    void anEmptySslmodeAndSearchPathAreAddedAsEmptyParameters() {
        String url = PostgresConnector.jdbcUrl(pgHost("sslmode", "", "search_path", ""));

        assertEquals("jdbc:postgresql://h:5432/d?sslmode=&currentSchema=", url);
    }

    @Test
    void anEmptySearchPathIsAValueSoTheSchemaAliasIsNotUsed() {
        String url = PostgresConnector.jdbcUrl(pgHost("search_path", "", "schema", "s"));

        assertEquals("jdbc:postgresql://h:5432/d?currentSchema=", url);
    }

    @Test
    void aReadSideReadsTheSameOptionKeysAsTheWriteSide() {
        ConnectionConfig config = pg("host", "primary", "database", "d", "sslmode", " require ",
                "schema", "s", "read.host", "replica");

        String readUrl = PostgresConnector.jdbcUrl(config.readConfig().get());

        assertEquals("jdbc:postgresql://replica:5432/d?sslmode=%20require%20&currentSchema=s", readUrl);
    }

    @Test
    void aReadSideWithALockWaitOfAnUnitIsRefusedNamingTheKey() {
        ConnectionConfig config = pg("host", "primary", "database", "d", "lock_wait", "5s",
                "read.host", "replica");
        ConnectionConfig read = config.readConfig().get();

        DiwanContractsConfigException error =
                assertThrows(DiwanContractsConfigException.class,
                        () -> PostgresConnector.jdbcUrl(read));

        assertEquals(LOCK_WAIT_KEY, error.context().get("key"));
    }

    private static Migration users() {
        return new Migration() {
            @Override
            public String name() {
                return "2026_01_users";
            }

            @Override
            public void up(Schema schema) {
                schema.create("users", t -> {
                    t.id();
                    t.string("name");
                });
            }

            @Override
            public void down(Schema schema) {
                schema.drop("users");
            }
        };
    }

    private static Seeder seeder(String... names) {
        return new Seeder() {
            @Override
            protected void run(SeedContext context) {
                for (String name : names) {
                    context.query().table("users").insert(Map.of("name", name));
                }
            }
        };
    }
}
