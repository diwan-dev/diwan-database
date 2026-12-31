// --- about start ---
// desc: Tests the SQLite connector's URL building, memory and file databases, migration lock,
//   read side, values used as written, refused settings and the set prefix and flags.
// --- about end ---
package org.aristonis.diwan.database.sqlite.jdbc;

import static org.aristonis.diwan.database.sqlite.jdbc.ManagerFixtures.createUsers;
import static org.aristonis.diwan.database.sqlite.jdbc.ManagerFixtures.manager;
import static org.aristonis.diwan.database.sqlite.jdbc.ManagerFixtures.sqlite;
import static org.aristonis.diwan.database.sqlite.jdbc.ManagerFixtures.step;
import static org.aristonis.diwan.database.sqlite.jdbc.ManagerFixtures.users;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.aristonis.diwan.contracts.config.DiwanContractsConfigException;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.TransactionScope;
import org.aristonis.diwan.database.config.DatabaseConfigFile;
import org.aristonis.diwan.database.exception.DatabaseConfigException;
import org.aristonis.diwan.database.exception.DiwanDatabaseDriverException;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.exception.ForeignKeyViolationException;
import org.aristonis.diwan.database.fixtures.TestConfigSource;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.aristonis.diwan.database.jdbc.DriverManagerDataSource;
import org.aristonis.diwan.database.manager.ConnectionConfig;
import org.aristonis.diwan.database.manager.DatabaseConfig;
import org.aristonis.diwan.database.manager.DatabaseManager;
import org.aristonis.diwan.database.manager.MigrationLock;
import org.aristonis.diwan.database.migrations.Migrator;
import org.aristonis.diwan.database.seeding.Seeding;
import org.aristonis.diwan.database.sqlite.FileMigrationLock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class SQLiteConnectorTest {

    private static final int WAIT_SECONDS = 10;
    private static final long SETTLE_MILLIS = 200;

    @TempDir
    Path folder;

    @Test
    void aFileDatabaseMigratesThenSeedsThroughTheManager() {
        try (DatabaseManager manager = manager(sqlite("main", folder.resolve("app.db").toString()))) {
            Migrator.of(manager, "main").add(createUsers()).build().run();
            Seeding.run(manager, () -> users("Ann", "Bob"));

            assertEquals(2, manager.query("main").table("users").count());
        }
    }

    @Test
    void anInMemoryDatabaseSurvivesAcrossSessionsAndMigratesThenSeeds() {
        try (DatabaseManager manager = manager(sqlite("mem", ":memory:"))) {
            Migrator.of(manager, "mem").add(createUsers()).build().run();
            Seeding.run(manager, () -> users("Ann"));
            Seeding.run(manager, () -> users("Bob"));

            assertEquals(2, manager.query().table("users").count());
            assertTrue(manager.schema().hasTable("users"));
        }
    }

    @Test
    void purgeDropsTheInMemoryDatabase() {
        try (DatabaseManager manager = manager(sqlite("mem", ":memory:"))) {
            Migrator.of(manager, "mem").add(createUsers()).build().run();
            assertTrue(manager.schema("mem").hasTable("users"));

            manager.purge("mem");

            assertFalse(manager.schema("mem").hasTable("users"));
        }
    }

    @Test
    void twoInMemoryConnectionsAreIndependentDatabases() {
        try (DatabaseManager manager = manager(sqlite("a", ":memory:"), sqlite("b", ":memory:"))) {
            Migrator.of(manager, "a").add(createUsers()).build().run();

            assertTrue(manager.schema("a").hasTable("users"));
            assertFalse(manager.schema("b").hasTable("users"));
        }
    }

    @Test
    void withoutTheForeignKeysOptionTheUrlIsPlainAndForeignKeysAreOff() {
        String path = folder.resolve("fk.db").toString();
        ConnectionConfig config = sqlite("main", path);

        assertEquals("jdbc:sqlite:" + path, SQLiteConnector.jdbcUrl(config));
        try (DatabaseManager manager = manager(config)) {
            Object pragma = manager.connection().scalar("pragma foreign_keys").orElseThrow();

            assertEquals(0, ((Number) pragma).intValue());
        }
    }

    @Test
    void theForeignKeysOptionTurnsEnforcementOn() {
        ConnectionConfig config = conn("main", "database", folder.resolve("on.db").toString(),
                "foreign_keys", "true");
        try (DatabaseManager manager = manager(config)) {
            Migrator.of(manager, "main").add(parentAndChild()).build().run();

            assertThrows(ForeignKeyViolationException.class,
                    () -> manager.query().table("children").insert(Map.of("parent_id", 99)));
        }
    }

    @Test
    void theForeignKeysOptionTurnsEnforcementOff() {
        ConnectionConfig config = conn("main", "database", folder.resolve("nofk.db").toString(), "foreign_keys", "false");
        try (DatabaseManager manager = manager(config)) {
            Migrator.of(manager, "main").add(parentAndChild()).build().run();

            manager.query().table("children").insert(java.util.Map.of("parent_id", 99));

            assertEquals(1, manager.query().table("children").count());
        }
    }

    @Test
    void theUrlIsBuiltFromThePathOrTheMemoryName() {
        assertEquals("jdbc:sqlite:/tmp/x.db",
                SQLiteConnector.jdbcUrl(sqlite("main", "/tmp/x.db")));
        assertEquals("jdbc:sqlite::memory:",
                SQLiteConnector.jdbcUrl(sqlite("my conn", ":memory:")));
    }

    @Test
    void anExplicitUrlIsUsedAsGivenPlusTheForeignKeysOption() {
        ConnectionConfig config = conn("main", "url", "jdbc:sqlite:/tmp/y.db");
        ConnectionConfig off = conn("main", "url", "jdbc:sqlite:/tmp/y.db?a=b", "foreign_keys", "false");
        ConnectionConfig on = conn("main", "url", "jdbc:sqlite:/tmp/y.db", "foreign_keys", "true");
        ConnectionConfig own = conn("main", "url", "jdbc:sqlite:/tmp/y.db?foreign_keys=false",
                "foreign_keys", "true");

        assertEquals("jdbc:sqlite:/tmp/y.db", SQLiteConnector.jdbcUrl(config));
        assertEquals("jdbc:sqlite:/tmp/y.db?foreign_keys=true", SQLiteConnector.jdbcUrl(on));
        assertEquals("jdbc:sqlite:/tmp/y.db?a=b&foreign_keys=false", SQLiteConnector.jdbcUrl(off));
        assertEquals("jdbc:sqlite:/tmp/y.db?foreign_keys=false", SQLiteConnector.jdbcUrl(own));
    }

    @Test
    void memoryUrlsAreRecognized() {
        assertTrue(SQLiteConnector.isMemoryUrl("jdbc:sqlite::memory:"));
        assertTrue(SQLiteConnector.isMemoryUrl("jdbc:sqlite::memory:?foreign_keys=true"));
        assertTrue(SQLiteConnector.isMemoryUrl("jdbc:sqlite:file::memory:"));
        assertTrue(SQLiteConnector.isMemoryUrl("jdbc:sqlite:file:x?mode=memory&cache=shared"));
        assertFalse(SQLiteConnector.isMemoryUrl("jdbc:sqlite:/tmp/x.db"));
        assertFalse(SQLiteConnector.isMemoryUrl("jdbc:sqlite:/tmp/a_mode=memory/x.db"));
        assertFalse(SQLiteConnector.isMemoryUrl("jdbc:postgresql://h/db"));
    }

    @Test
    void aUserMemoryUrlGetsOneSharedConnectionAndForeignKeys() {
        ConnectionConfig config = conn("mem", "url", "jdbc:sqlite::memory:",
                "foreign_keys", "true");
        try (DatabaseManager manager = manager(config)) {
            Migrator.of(manager, "mem").add(parentAndChild()).build().run();

            assertTrue(manager.schema("mem").hasTable("children"));
            assertThrows(ForeignKeyViolationException.class,
                    () -> manager.query().table("children").insert(java.util.Map.of("parent_id", 99)));
        }
    }

    @Test
    void sessionsOnDifferentThreadsSeeTheSameInMemoryTables() throws Exception {
        try (DatabaseManager manager = manager(sqlite("mem", ":memory:"))) {
            ExecutorService pool = Executors.newFixedThreadPool(2);
            try {
                pool.submit(() -> Migrator.of(manager, "mem").add(createUsers()).build().run())
                        .get(WAIT_SECONDS, TimeUnit.SECONDS);
                pool.submit(() -> manager.query("mem").table("users").insert(java.util.Map.of("name", "Ann")))
                        .get(WAIT_SECONDS, TimeUnit.SECONDS);

                long count = pool.submit(() -> manager.query("mem").table("users").count())
                        .get(WAIT_SECONDS, TimeUnit.SECONDS);

                assertEquals(1L, count);
            } finally {
                pool.shutdownNow();
            }
        }
    }

    @Test
    void aSecondSessionWaitsForTheFirstThenProceeds() throws Exception {
        try (DatabaseManager manager = manager(sqlite("mem", ":memory:"))) {
            Migrator.of(manager, "mem").add(createUsers()).build().run();
            CountDownLatch holding = new CountDownLatch(1);
            CountDownLatch release = new CountDownLatch(1);
            ExecutorService pool = Executors.newFixedThreadPool(2);
            try {
                Future<?> first = pool.submit(() -> manager.connection("mem").transaction(tx -> {
                    holding.countDown();
                    awaitQuietly(release);
                    return null;
                }));
                assertTrue(holding.await(WAIT_SECONDS, TimeUnit.SECONDS));
                Future<Long> second = pool.submit(() -> manager.query("mem").table("users").count());

                Thread.sleep(SETTLE_MILLIS);
                assertFalse(second.isDone());
                release.countDown();

                first.get(WAIT_SECONDS, TimeUnit.SECONDS);
                assertEquals(0L, second.get(WAIT_SECONDS, TimeUnit.SECONDS));
            } finally {
                release.countDown();
                pool.shutdownNow();
            }
        }
    }

    @Test
    void aSessionThatWaitsLongerThanBusyTimeoutFailsNamingTheDatabase() throws Exception {
        ConnectionConfig config = conn("mem", "database", ":memory:", "busy_timeout", "100");
        try (DatabaseManager manager = manager(config)) {
            Migrator.of(manager, "mem").add(createUsers()).build().run();
            CountDownLatch holding = new CountDownLatch(1);
            CountDownLatch release = new CountDownLatch(1);
            ExecutorService pool = Executors.newSingleThreadExecutor();
            try {
                Future<?> first = pool.submit(() -> manager.connection("mem").transaction(tx -> {
                    holding.countDown();
                    awaitQuietly(release);
                    return null;
                }));
                assertTrue(holding.await(WAIT_SECONDS, TimeUnit.SECONDS));

                RuntimeException e = assertThrows(RuntimeException.class,
                        () -> manager.query("mem").table("users").count());

                assertTrue(messages(e).contains("In-memory SQLite database [mem] is busy: one session at a time"),
                        messages(e));
                release.countDown();
                first.get(WAIT_SECONDS, TimeUnit.SECONDS);
                assertEquals(0L, manager.query("mem").table("users").count());
            } finally {
                release.countDown();
                pool.shutdownNow();
            }
        }
    }

    @Test
    void aRootWriteInsideATransactionIsRolledBackWithItByDefault() {
        try (DatabaseManager manager = manager(sqlite("main", folder.resolve("default.db").toString()))) {
            Migrator.of(manager, "main").add(createUsers()).build().run();
            Connection connection = manager.connection("main");

            assertThrows(IllegalStateException.class, () -> connection.transaction(tx -> {
                manager.query("main").table("users").insert(Map.of("name", "Ann"));
                throw new IllegalStateException("boom");
            }));

            assertEquals(0L, manager.query("main").table("users").count());
        }
    }

    @Test
    void aRootWriteInsideATransactionSurvivesRollbackWhenThreadBindingIsOff() {
        Map<String, String> values = TestConfigs.map(
                "database.default", "main",
                "database.connections.main.driver", "sqlite",
                "database.connections.main.database", folder.resolve("unbound.db").toString(),
                "database.connections.main.thread_bound_transactions", "false",
                "database.connections.main.strict_transactions", "false");
        ConnectionConfig main = TestConfigs.config(values).connection("main").get();
        try (DatabaseManager manager = manager(main)) {
            Migrator.of(manager, "main").add(createUsers()).build().run();
            Connection connection = manager.connection("main");

            assertThrows(IllegalStateException.class, () -> connection.transaction(tx -> {
                manager.query("main").table("users").insert(Map.of("name", "Ann"));
                throw new IllegalStateException("boom");
            }));

            assertEquals(1L, manager.query("main").table("users").count());
        }
    }

    @Test
    void aDatabaseValueWithAQuestionMarkIsRefusedWithoutEchoingIt() {
        ConnectionConfig config = conn("main", "database", "/tmp/a?open_mode=1");

        DatabaseConfigException refusal =
                assertRefused("database", () -> SQLiteConnector.jdbcUrl(config));

        TestConfigs.assertNoValue(refusal, "open_mode");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        ":resource:", ":resource:app.db", ":resource:http://secret-host/app.db"
    })
    void aDatabaseValueNamingAResourceIsRefusedWithoutEchoingIt(String database) {
        ConnectionConfig config = conn("main", "database", database);

        DatabaseConfigException refusal =
                assertRefused("database", () -> new SQLiteConnector().connect(config, null));

        TestConfigs.assertNoValue(refusal, "secret-host");
    }

    // The driver reads only the lower case prefix as a resource; any other case is a file name.
    @ParameterizedTest
    @ValueSource(strings = {
        ":RESOURCE:app.db", ":Resource:app.db", " :resource:app.db", ":memory:"
    })
    void otherNamesWithColonsStayAsWritten(String database) {
        ConnectionConfig config = conn("main", "database", database);

        assertEquals("jdbc:sqlite:" + database, SQLiteConnector.jdbcUrl(config));
    }

    @Test
    void aUrlNamingAResourceIsUsedAsWritten() {
        ConnectionConfig config = urlConfig("jdbc:sqlite::resource:app.db");

        assertEquals("jdbc:sqlite::resource:app.db", SQLiteConnector.jdbcUrl(config));
    }

    @Test
    void aPathContainingTheOptionNameStillGetsTheForeignKeysOption() {
        ConnectionConfig file = conn("main", "database", "/tmp/foreign_keys=x/a.db",
                "foreign_keys", "true");
        ConnectionConfig rawUrl = conn("main", "url", "jdbc:sqlite:/tmp/foreign_keys=x/a.db",
                "foreign_keys", "true");

        assertEquals("jdbc:sqlite:/tmp/foreign_keys=x/a.db?foreign_keys=true", SQLiteConnector.jdbcUrl(file));
        assertEquals("jdbc:sqlite:/tmp/foreign_keys=x/a.db?foreign_keys=true", SQLiteConnector.jdbcUrl(rawUrl));
    }

    @Test
    void aQueryParameterIsMatchedByExactNameOnly() {
        ConnectionConfig config = conn("main", "url", "jdbc:sqlite:/tmp/a.db?x_foreign_keys=1",
                "foreign_keys", "true");

        assertEquals("jdbc:sqlite:/tmp/a.db?x_foreign_keys=1&foreign_keys=true", SQLiteConnector.jdbcUrl(config));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "\t\n"})
    void aMissingOrBlankDatabaseIsRefused(String database) {
        ConnectionConfig config = conn("main", "database", database);

        assertRefused("database", () -> SQLiteConnector.jdbcUrl(config));
    }

    @Test
    void theShippedFileTurnsForeignKeysOnAndNeverReadsTheUnusedPort() {
        TestConfigSource env = new TestConfigSource(Map.of(
                "DB_DATABASE", folder.resolve("shipped.db").toString(), "DB_PORT", "abc"));
        ConnectionConfig config = DatabaseConfig.from(new DatabaseConfigFile(), env)
                .connection("sqlite").orElseThrow();

        Connection db = new SQLiteConnector().connect(config, null);

        assertEquals(1, ((Number) db.scalar("pragma foreign_keys").orElseThrow()).intValue());
    }

    @ParameterizedTest
    @CsvSource({"database,''", "url,jdbc:sqlite:"})
    void aTrailingSpaceIsKeptInTheOpenedFileAndTheLockFile(String option, String prefix) {
        ConnectionConfig config = conn("main", option, prefix + folder.resolve("x.db") + " ");
        SQLiteConnector connector = new SQLiteConnector();

        connector.connect(config, null).statement("create table t (id integer)");
        MigrationLock lock = connector.lock(config, null).orElseThrow();
        lock.acquire();
        try {
            assertTrue(Files.exists(folder.resolve("x.db ")));
            assertFalse(Files.exists(folder.resolve("x.db")));
            assertTrue(Files.exists(folder.resolve("x.db .migrate.lock")));
        } finally {
            lock.release();
        }
    }

    @Test
    void aBareQuestionMarkIsAddedOnlyWhenTheNameWouldBeTrimmed() {
        assertEquals("jdbc:sqlite:/tmp/a.db\t?",
                SQLiteConnector.jdbcUrl(conn("main", "database", "/tmp/a.db\t")));
        assertEquals("jdbc:sqlite:/tmp/a.db ?foreign_keys=true", SQLiteConnector.jdbcUrl(
                conn("main", "database", "/tmp/a.db ", "foreign_keys", "true")));
        assertEquals("jdbc:sqlite:/tmp/a.db?cache=shared ", SQLiteConnector.jdbcUrl(
                urlConfig("jdbc:sqlite:/tmp/a.db?cache=shared ")));
    }

    // SQLite takes only the exact text :memory: as memory, so a space makes it a file name.
    @Test
    void aMemoryNameWithATrailingSpaceIsAFile() {
        ConnectionConfig config = conn("main", "database", ":memory: ");

        String url = SQLiteConnector.jdbcUrl(config);

        assertEquals("jdbc:sqlite::memory: ?", url);
        assertFalse(SQLiteConnector.isMemoryUrl(url));
        assertEquals(new File(":memory: "), SQLiteConnector.databaseFile(config).orElseThrow());
    }

    @Test
    void aUrlOfAnotherDriverIsRefusedWithoutTheValue() {
        ConnectionConfig config = urlConfig("jdbc:postgresql://secret-host/app");

        DatabaseConfigException refusal =
                assertRefused("url", () -> new SQLiteConnector().connect(config, null));

        TestConfigs.assertNoValue(refusal, "secret-host");
    }

    @Test
    void theUrlPrefixIsAcceptedInAnyLetterCase() {
        File file = folder.resolve("upper.db").toFile();

        Connection db = new SQLiteConnector().connect(urlConfig("JDBC:SQLITE:" + file), null);
        db.statement("create table t (id integer)");

        assertTrue(file.exists());
    }

    @Test
    void aSuppliedDataSourceIsNotHeldToTheUrlPrefix() {
        DriverManagerDataSource supplied = new DriverManagerDataSource(
                "jdbc:sqlite:" + folder.resolve("own.db"), null, null);

        Connection db = new SQLiteConnector()
                .connect(urlConfig("jdbc:postgresql://h/app"), supplied);

        assertEquals("main", db.getName());
    }

    @Test
    void aRefusedReadDatabaseNamesTheReadKey() {
        ConnectionConfig config = conn("main", "database", folder.resolve("w.db").toString(),
                "read.database", "/tmp/secret-name?open_mode=1");

        DatabaseConfigException refusal = assertRefused(
                "read.database", () -> new SQLiteConnector().connect(config, null));

        TestConfigs.assertNoValue(refusal, "secret-name");
    }

    // The driver trims a parameter name and reads it in any letter case.
    @ParameterizedTest
    @ValueSource(strings = {"open_mode", "OPEN_MODE=6", "cache=shared& Open_Mode =6"})
    void aReadUrlThatSetsOpenModeIsRefused(String parameters) {
        File write = folder.resolve("w.db").toFile();
        ConnectionConfig config = conn("main", "database", write.toString(), "read.url",
                "jdbc:sqlite:" + folder.resolve("secret-name.db") + "?" + parameters);

        DatabaseConfigException refusal = assertRefused(
                "read.url", () -> new SQLiteConnector().connect(config, null));

        TestConfigs.assertNoValue(refusal, "secret-name");
        assertFalse(write.exists());
    }

    @Test
    void anInheritedUrlThatSetsOpenModeIsRefusedForTheReadSideNamingTheWriteKey() {
        String url = "jdbc:sqlite:" + folder.resolve("secret-name.db") + "?open_mode=6";
        ConnectionConfig config = conn("main", "url", url, "read.username", "reader");

        DatabaseConfigException refusal =
                assertRefused("url", () -> new SQLiteConnector().connect(config, null));

        TestConfigs.assertNoValue(refusal, "secret-name");
    }

    @Test
    void theWriteSideUsesOpenModeFromItsUrlAsGiven() {
        SQLiteConnector connector = new SQLiteConnector();
        String file = "jdbc:sqlite:" + folder.resolve("mode.db");
        connector.connect(urlConfig(file + "?open_mode=6"), null)
                .statement("create table t (id integer)");

        Connection db = connector.connect(urlConfig(file + "?open_mode=1"), null);

        assertThrows(DiwanDatabaseDriverException.class,
                () -> db.statement("insert into t (id) values (1)"));
    }

    @Test
    void theDriverNameIsSqlite() {
        assertEquals("sqlite", new SQLiteConnector().driver());
    }

    @Test
    void anInMemoryDatabaseHasNoMigrationLock() {
        SQLiteConnector connector = new SQLiteConnector();

        assertFalse(connector.lock(sqlite("mem", ":memory:"), null).isPresent());
        assertFalse(connector.lock(urlConfig("jdbc:sqlite::memory:"), null).isPresent());
        assertFalse(connector.lock(urlConfig("jdbc:sqlite:file:x?mode=memory&cache=shared"), null).isPresent());
    }

    @Test
    void aFileDatabaseHasAMigrationLock() {
        assertTrue(new SQLiteConnector().lock(sqlite("main", folder.resolve("a.db").toString()), null).isPresent());
    }

    @Test
    void theUrlTargetKeepsItsCaseAndDropsTheQuery() {
        assertEquals("/Tmp/MyDb.DB", SQLiteConnector.urlTarget("jdbc:sqlite:/Tmp/MyDb.DB?foreign_keys=true"));
        assertEquals("/Tmp/MyDb.DB", SQLiteConnector.urlTarget("JDBC:SQLITE:/Tmp/MyDb.DB"));
        assertEquals(null, SQLiteConnector.urlTarget("jdbc:postgresql://h/db"));
    }

    @Test
    void aMixedCaseUrlPathIsLockedAsWritten() {
        Optional<File> file = SQLiteConnector.databaseFile(urlConfig("jdbc:sqlite:/Var/Data/MyApp.db?mode=rw"));

        assertEquals(new File("/Var/Data/MyApp.db"), file.orElseThrow(AssertionError::new));
    }

    @Test
    void aFileUriIsDecodedForTheLockFile() {
        Optional<File> triple = SQLiteConnector.databaseFile(urlConfig("jdbc:sqlite:file:///tmp/data/app.db?cache=shared"));
        Optional<File> encoded = SQLiteConnector.databaseFile(urlConfig("jdbc:sqlite:file:/tmp/my%20data/app.db"));
        Optional<File> relative = SQLiteConnector.databaseFile(urlConfig("jdbc:sqlite:file:app.db"));

        assertEquals(new File("/tmp/data/app.db"), triple.orElseThrow(AssertionError::new));
        assertEquals(new File("/tmp/my data/app.db"), encoded.orElseThrow(AssertionError::new));
        assertEquals(new File("app.db"), relative.orElseThrow(AssertionError::new));
    }

    @Test
    void aSuppliedDataSourceGetsTheLockOnlyWhenASettingNamesTheFile() {
        SQLiteConnector connector = new SQLiteConnector();
        File db = folder.resolve("supplied.db").toFile();
        DriverManagerDataSource supplied = new DriverManagerDataSource("jdbc:sqlite:" + db, null, null);
        ConnectionConfig noPath = conn("main");

        assertTrue(connector.lock(sqlite("main", db.toString()), supplied).isPresent());
        assertFalse(connector.lock(noPath, supplied).isPresent());
    }

    @Test
    void theLockWaitOptionSetsHowLongTheLockWaits() {
        File db = folder.resolve("wait.db").toFile();
        ConnectionConfig config = conn("main", "database", db.toString(), "lock_wait", "300");
        MigrationLock lock = new SQLiteConnector().lock(config, null).orElseThrow(AssertionError::new);
        MigrationLock holder = new FileMigrationLock(() -> db);
        holder.acquire();
        try {
            DiwanDatabaseException e = assertThrows(DiwanDatabaseException.class, lock::acquire);

            assertEquals(DiwanDatabaseErrorCode.MIGRATION_LOCK_TIMEOUT, e.errorCode());
            assertTrue(e.getMessage().contains("waited 300 ms"), e.getMessage());
            assertTrue(e.getMessage().contains("wait.db.migrate.lock"), e.getMessage());
        } finally {
            holder.release();
        }
    }

    @Test
    void anInvalidLockWaitIsAConfigError() {
        ConnectionConfig config = conn("main", "database", folder.resolve("bad.db").toString(),
                "lock_wait", "soon");

        assertThrows(DiwanContractsConfigException.class,
                () -> new SQLiteConnector().lock(config, null));
    }

    @Test
    void anInMemoryReadDatabaseIsRefusedNamingTheConnectionAndOpensNothing() {
        File write = folder.resolve("write.db").toFile();
        ConnectionConfig config = conn("main", "database", write.toString(), "read.database", ":memory:");

        assertRefused("read", () -> new SQLiteConnector().connect(config, null));

        assertFalse(write.exists());
    }

    @Test
    void aMemoryModeReadUrlIsRefusedNamingTheConnectionAndOpensNothing() {
        File write = folder.resolve("write.db").toFile();
        ConnectionConfig config = conn("main", "database", write.toString(),
                "read.url", "jdbc:sqlite:file:r?mode=memory&cache=shared");

        assertRefused("read", () -> new SQLiteConnector().connect(config, null));

        assertFalse(write.exists());
    }

    @Test
    void aReadUrlOfAnotherDriverIsRefusedNamingTheConnectionAndKeyWithoutTheValue() {
        File write = folder.resolve("write.db").toFile();
        ConnectionConfig config = conn("main", "database", write.toString(), "read.url", "jdbc:postgresql://r/app");

        DatabaseConfigException e = assertThrows(DatabaseConfigException.class,
                () -> new SQLiteConnector().connect(config, null));

        assertEquals("main", e.connection().orElseThrow());
        assertEquals("database.connections.main.read.url", e.key().orElseThrow());
        assertFalse(e.getMessage().contains("postgresql"), e.getMessage());
        assertFalse(write.exists());
    }

    @Test
    void anInMemoryWriteDatabaseWithAReadSideIsRefusedBeforeAnythingOpens() {
        File read = folder.resolve("read.db").toFile();
        ConnectionConfig config = conn("main", "database", ":memory:", "read.database", read.toString());
        ConnectionConfig modeUrl = conn("main", "url", "jdbc:sqlite:file:w?mode=memory&cache=shared",
                "read.database", read.toString());

        assertRefused("read", () -> new SQLiteConnector().connect(config, null));
        assertRefused("read", () -> new SQLiteConnector().connect(modeUrl, null));

        assertFalse(read.exists());
    }

    @Test
    void theReadSourceRefusesAWrite() throws Exception {
        File read = folder.resolve("read.db").toFile();
        try (java.sql.Connection seed = java.sql.DriverManager.getConnection("jdbc:sqlite:" + read);
                java.sql.Statement statement = seed.createStatement()) {
            statement.execute("create table t (id integer)");
        }
        ConnectionConfig config = conn("main", "database", folder.resolve("write.db").toString(),
                "read.database", read.toString());

        try (java.sql.Connection connection = SQLiteConnector.readSource(config, null).getConnection();
                java.sql.Statement statement = connection.createStatement()) {
            assertThrows(java.sql.SQLException.class, () -> statement.executeUpdate("insert into t (id) values (1)"));
        }
    }

    @Test
    void aMissingReadFileIsNotCreatedAndTheReadFails() {
        File read = folder.resolve("absent.db").toFile();
        ConnectionConfig config = conn("main", "database", folder.resolve("write.db").toString(),
                "read.database", read.toString());

        assertThrows(java.sql.SQLException.class, () -> {
            try (java.sql.Connection connection = SQLiteConnector.readSource(config, null).getConnection();
                    java.sql.Statement statement = connection.createStatement()) {
                statement.execute("select 1");
            }
        });

        assertFalse(read.exists());
    }

    @Test
    void aSetPrefixAndBothFlagsReachTheConnection() {
        SQLiteConnector connector = new SQLiteConnector();
        ConnectionConfig config = conn("main", "database", folder.resolve("flags.db").toString(),
                "prefix", "x_", "strict_transactions", "false",
                "thread_bound_transactions", "false");

        Connection db = connector.connect(config, null);
        try {
            assertEquals("x_", db.getTablePrefix());
            // Accepted only with strict mode off, because this scope never binds its thread.
            try (TransactionScope scope = db.beginTransaction()) {
                assertTrue(db.scalar("select 1").isPresent());
                scope.commit();
            }
            // A bound thread would see the depth of its own transaction here.
            int level = db.transaction(tx -> db.transactionLevel());
            assertEquals(0, level);
        } finally {
            connector.close(db);
        }
    }

    @Test
    void aFileReadDatabaseConnects() {
        SQLiteConnector connector = new SQLiteConnector();
        ConnectionConfig config = conn("main", "database", folder.resolve("write.db").toString(),
                "read.database", folder.resolve("read.db").toString());

        Connection connection = connector.connect(config, null);
        try {
            assertEquals("main", connection.getName());
        } finally {
            connector.close(connection);
        }
    }

    @Test
    void aReadSideThatSetsOnlyTheDatabaseInheritsTheWriteOptions() {
        ConnectionConfig config = conn("main", "database", folder.resolve("write.db").toString(), "foreign_keys", "false",
                "busy_timeout", "250", "read.database", "/tmp/replica.db");

        ConnectionConfig read = config.readConfig().orElseThrow(AssertionError::new);

        assertEquals("jdbc:sqlite:/tmp/replica.db?foreign_keys=false&busy_timeout=250", SQLiteConnector.jdbcUrl(read));
    }

    @Test
    void theMigrationLockOpensTheWriteFileOnly() {
        File write = folder.resolve("write.db").toFile();
        ConnectionConfig config = conn("main", "database", write.toString(), "lock_wait", "200",
                "read.database", folder.resolve("read.db").toString());
        MigrationLock lock = new SQLiteConnector().lock(config, null).orElseThrow(AssertionError::new);
        MigrationLock holder = new FileMigrationLock(() -> write);
        holder.acquire();
        try {
            DiwanDatabaseException e = assertThrows(DiwanDatabaseException.class, lock::acquire);

            assertEquals(DiwanDatabaseErrorCode.MIGRATION_LOCK_TIMEOUT, e.errorCode());
            assertTrue(e.getMessage().contains("write.db.migrate.lock"), e.getMessage());
            assertFalse(e.getMessage().contains("read.db"), e.getMessage());
        } finally {
            holder.release();
        }
        assertFalse(folder.resolve("read.db.migrate.lock").toFile().exists());
    }

    private static DatabaseConfigException assertRefused(String option, Executable action) {
        DatabaseConfigException refusal =
                assertThrows(DatabaseConfigException.class, action);

        String key = "database.connections.main." + option;
        assertEquals(key, refusal.key().orElseThrow());
        assertEquals("main", refusal.connection().orElseThrow());
        assertTrue(refusal.getMessage().startsWith(
                "diwan.database.INVALID_CONFIG: Config key [" + key + "] "),
                refusal.getMessage());
        return refusal;
    }

    private static ConnectionConfig urlConfig(String url) {
        return conn("main", "url", url);
    }

    private static ConnectionConfig conn(String name, String... pairs) {
        String[] keys = new String[pairs.length + 2];
        keys[0] = "driver";
        keys[1] = "sqlite";
        System.arraycopy(pairs, 0, keys, 2, pairs.length);
        return TestConfigs.connection(name, TestConfigs.map(keys));
    }

    private static String messages(Throwable e) {
        StringBuilder out = new StringBuilder();
        for (Throwable t = e; t != null; t = t.getCause()) {
            out.append(t.getMessage()).append(" | ");
        }
        return out.toString();
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static org.aristonis.diwan.database.migrations.Migration parentAndChild() {
        return step("2026_01_family", schema -> {
            schema.create("parents", t -> t.id());
            schema.create("children", t -> {
                t.id();
                t.foreignId("parent_id").constrained("parents");
            });
        }, schema -> {
            schema.drop("children");
            schema.drop("parents");
        });
    }
}
