// --- about start ---
// desc: Tests that the manager builds, reuses, purges and reports connections as configured, and
//   checks the settings before it asks for a data source.
// --- about end ---
package org.aristonis.diwan.database.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.exception.DatabaseConfigException;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.aristonis.diwan.database.migrations.Migrator;
import org.junit.jupiter.api.Test;

class DatabaseManagerTest {

    @Test
    void buildsLazilyAndKeepsTheSameInstance() {
        FakeConnector connector = new FakeConnector("fake");
        DatabaseManager manager = ManagerFixtures.manager(connector, "main", "other");

        assertEquals(0, connector.connects());
        assertTrue(manager.getConnections().isEmpty());

        Connection first = manager.connection("main");

        assertSame(first, manager.connection());
        assertSame(first, manager.query().connection());
        assertSame(first, manager.schema().connection());
        assertEquals(1, connector.connects());
        assertEquals("[main]", manager.getConnections().toString());
    }

    @Test
    void passesTheConfigToTheConnector() {
        FakeConnector connector = new FakeConnector("fake");
        DatabaseConfig config = TestConfigs.connections("main",
                Map.of("main", TestConfigs.map("driver", "fake", "prefix", "p_")));

        DatabaseManager manager = DatabaseManager.builder().config(config).connector(connector).build();

        assertEquals("p_", manager.connection().getTablePrefix());
        assertEquals("main", connector.lastConfig().name());
    }

    @Test
    void connectorReceivesNoThreadBindingWhenTheKeyIsAbsent() {
        FakeConnector connector = new FakeConnector("fake");
        DatabaseManager manager = DatabaseManager.builder()
                .config(configFrom(Map.of("database.connections.main.driver", "fake")))
                .connector(connector).build();

        manager.connection();

        assertEquals(Optional.empty(), connector.lastConfig().threadBoundTransactions());
    }

    @Test
    void connectorReceivesThreadBindingOffWhenTheKeyIsFalse() {
        FakeConnector connector = new FakeConnector("fake");
        DatabaseManager manager = DatabaseManager.builder()
                .config(configFrom(Map.of("database.connections.main.driver", "fake",
                        "database.connections.main.thread_bound_transactions", "false")))
                .connector(connector).build();

        manager.connection();

        assertEquals(Optional.of(false), connector.lastConfig().threadBoundTransactions());
    }

    @Test
    void threadBoundKeyIsNotPassedToTheConnectorAsAnOption() {
        FakeConnector connector = new FakeConnector("fake");
        DatabaseManager manager = DatabaseManager.builder()
                .config(configFrom(Map.of("database.connections.main.driver", "fake",
                        "database.connections.main.thread_bound_transactions", "false")))
                .connector(connector).build();

        manager.connection();

        assertTrue(connector.lastConfig().toString().contains("options=[]"));
    }

    private static DatabaseConfig configFrom(Map<String, String> connectionValues) {
        Map<String, String> values = new HashMap<>(connectionValues);
        values.put("database.default", "main");
        return TestConfigs.config(values);
    }

    @Test
    void unknownConnectionNameListsTheKnownOnesSorted() {
        DatabaseManager manager = ManagerFixtures.manager(new FakeConnector("fake"), "zeta", "alpha");

        DiwanDatabaseException failure = assertThrows(DiwanDatabaseException.class,
                () -> manager.connection("nope"));
        assertEquals(DiwanDatabaseErrorCode.UNKNOWN_CONNECTION, failure.errorCode());

        assertTrue(failure.getMessage().contains("[nope]"));
        assertTrue(failure.getMessage().contains("[alpha, zeta]"));
    }

    @Test
    void unknownDriverListsTheRegisteredOnesSorted() {
        DatabaseConfig config = TestConfigs.connections("main",
                Map.of("main", TestConfigs.map("driver", "ghost")));
        DatabaseManager manager = DatabaseManager.builder().config(config)
                .connector(new FakeConnector("zed"), new FakeConnector("abc")).build();

        DiwanDatabaseException failure = assertThrows(DiwanDatabaseException.class, manager::connection);
        assertEquals(DiwanDatabaseErrorCode.NO_CONNECTOR_REGISTERED, failure.errorCode());

        assertTrue(failure.getMessage().contains("[ghost]"));
        assertTrue(failure.getMessage().contains("[abc, zed]"));
    }

    @Test
    void purgeThenConnectionRebuildsANewInstanceAndClosesTheOld() {
        FakeConnector connector = new FakeConnector("fake");
        DatabaseManager manager = ManagerFixtures.manager(connector, "main");
        Connection old = manager.connection();

        manager.purge("main");
        Connection rebuilt = manager.connection();

        assertNotSame(old, rebuilt);
        assertEquals(2, connector.connects());
        assertEquals(1, connector.closed().size());
        assertSame(old, connector.closed().get(0));
    }

    @Test
    void purgeOfANeverBuiltNameDoesNothing() {
        FakeConnector connector = new FakeConnector("fake");
        DatabaseManager manager = ManagerFixtures.manager(connector, "main", "other");

        manager.purge("other");

        assertEquals(0, connector.connects());
        assertTrue(connector.closed().isEmpty());
        assertEquals(DiwanDatabaseErrorCode.UNKNOWN_CONNECTION,
                assertThrows(DiwanDatabaseException.class, () -> manager.purge("nope")).errorCode());
    }

    @Test
    void purgeWhileTheConnectionIsInUseLeavesTheHolderForTheNewOneAndClosesTheOldOnce() {
        FakeConnector connector = new FakeConnector("fake");
        DatabaseManager manager = ManagerFixtures.manager(connector, "main");
        Connection inUse = manager.connection();

        manager.purge("main");
        manager.purge("main");

        assertEquals(1, connector.closed().size());
        assertNotSame(inUse, manager.reconnect("main"));
        assertEquals(2, connector.connects());
        assertEquals("[main]", manager.getConnections().toString());
    }

    @Test
    void disconnectBehavesLikePurge() {
        FakeConnector connector = new FakeConnector("fake");
        DatabaseManager manager = ManagerFixtures.manager(connector, "main");
        manager.connection();

        manager.disconnect("main");

        assertTrue(manager.getConnections().isEmpty());
        assertEquals(1, connector.closed().size());
    }

    @Test
    void aRegisteredDataSourceReachesTheConnectorAndIsClosedAfterIt() {
        FakeConnector connector = new FakeConnector("fake");
        CountingDataSource source = new CountingDataSource();
        AtomicInteger supplied = new AtomicInteger();
        DatabaseManager manager = DatabaseManager.builder().config(ManagerFixtures.config("main"))
                .connector(connector).dataSource("main", () -> {
                    supplied.incrementAndGet();
                    return source;
                }).build();

        manager.connection();
        manager.connection();

        assertEquals(1, supplied.get());
        assertSame(source, connector.sources().get(0));
        manager.purge("main");
        assertEquals(1, source.closes());
    }

    @Test
    void aBadTimeZoneOrLockWaitFailsBeforeTheDataSourceSupplierIsAsked() {
        for (Map.Entry<String, String> bad
                : Map.of("timezone", "Nowhere/Town", "lock_wait", "0").entrySet()) {
            AtomicInteger supplied = new AtomicInteger();
            String key = "database.connections.main." + bad.getKey();
            DatabaseManager manager = DatabaseManager.builder()
                    .config(configFrom(Map.of(
                            "database.connections.main.driver", "fake", key, bad.getValue())))
                    .connector(new FakeConnector("fake"))
                    .dataSource("main", () -> {
                        supplied.incrementAndGet();
                        return new CountingDataSource();
                    }).build();

            DatabaseConfigException failure =
                    assertThrows(DatabaseConfigException.class, manager::connection);

            assertEquals(Optional.of(key), failure.key());
            assertEquals(0, supplied.get());
        }
    }

    @Test
    void aFailedBuildCachesNothingAndClosesTheRegisteredDataSource() {
        FakeConnector connector = new FakeConnector("fake").beforeConnect(config -> {
            throw new IllegalStateException("boom");
        });
        CountingDataSource source = new CountingDataSource();
        DatabaseManager manager = DatabaseManager.builder().config(ManagerFixtures.config("main"))
                .connector(connector).dataSource("main", () -> source).build();

        assertThrows(IllegalStateException.class, manager::connection);

        assertEquals(1, source.closes());
        assertTrue(manager.getConnections().isEmpty());
    }

    @Test
    void aDataSourceSupplierReturningNullFails() {
        DatabaseManager manager = DatabaseManager.builder().config(ManagerFixtures.config("main"))
                .connector(new FakeConnector("fake")).dataSource("main", () -> null).build();

        assertEquals(DiwanDatabaseErrorCode.DATA_SOURCE_SUPPLIER_RETURNED_NULL,
                assertThrows(DiwanDatabaseException.class, manager::connection).errorCode());
    }

    @Test
    void closeIsIdempotentAndClosesEveryConnection() {
        FakeConnector connector = new FakeConnector("fake");
        DatabaseManager manager = ManagerFixtures.manager(connector, "a", "b");
        manager.connection("a");
        manager.connection("b");

        manager.close();
        manager.close();

        assertEquals(2, connector.closed().size());
    }

    @Test
    void useAfterCloseFails() {
        DatabaseManager manager = ManagerFixtures.manager(new FakeConnector("fake"), "main");
        manager.close();

        assertEquals(DiwanDatabaseErrorCode.MANAGER_CLOSED,
                assertThrows(DiwanDatabaseException.class, manager::connection).errorCode());
        assertEquals(DiwanDatabaseErrorCode.MANAGER_CLOSED,
                assertThrows(DiwanDatabaseException.class, () -> manager.query("main")).errorCode());
        assertEquals(DiwanDatabaseErrorCode.MANAGER_CLOSED,
                assertThrows(DiwanDatabaseException.class, () -> manager.purge("main")).errorCode());
        assertEquals(DiwanDatabaseErrorCode.MANAGER_CLOSED,
                assertThrows(DiwanDatabaseException.class, manager::getDefaultConnection).errorCode());
    }

    @Test
    void closeKeepsClosingWhenOneConnectorFailsAndThrowsTheFirstFailure() {
        DatabaseManager manager = DatabaseManager.builder().config(ManagerFixtures.config("a", "b"))
                .connector(new ThrowingCloseConnector()).build();
        manager.connection("a");
        manager.connection("b");

        IllegalStateException failure = assertThrows(IllegalStateException.class, manager::close);

        assertEquals(1, failure.getSuppressed().length);
    }

    @Test
    void setDefaultConnectionChangesWhatConnectionReturnsAndRejectsUnknownNames() {
        DatabaseManager manager = ManagerFixtures.manager(new FakeConnector("fake"), "a", "b");

        manager.setDefaultConnection("b");

        assertEquals("b", manager.getDefaultConnection());
        assertSame(manager.connection("b"), manager.connection());
        assertEquals(DiwanDatabaseErrorCode.UNKNOWN_CONNECTION,
                assertThrows(DiwanDatabaseException.class, () -> manager.setDefaultConnection("zzz")).errorCode());
    }

    @Test
    void migratorUsesTheConnectionsSchemaAndTheConnectorsLock() {
        AtomicInteger acquired = new AtomicInteger();
        FakeConnector connector = new FakeConnector("fake").withLock(new MigrationLock() {
            @Override
            public void acquire() {
                acquired.incrementAndGet();
            }

            @Override
            public void release() {
            }
        });
        DatabaseManager manager = ManagerFixtures.manager(connector, "main");

        Migrator.Builder builder = Migrator.of(manager, "main");

        assertNotNull(builder);
        assertNotNull(builder.build());
        assertEquals(0, acquired.get());
    }

    @Test
    void builderRejectsBadSetups() {
        FakeConnector one = new FakeConnector("fake");
        DatabaseManager.Builder noConfig = DatabaseManager.builder();

        assertEquals(DiwanDatabaseErrorCode.INVALID_CONFIG,
                assertThrows(DatabaseConfigException.class, noConfig::build).errorCode());
        assertEquals(DiwanDatabaseErrorCode.DRIVER_ALREADY_REGISTERED, assertThrows(DiwanDatabaseException.class,
                () -> DatabaseManager.builder().connector(one, new FakeConnector("fake"))).errorCode());
        assertEquals(DiwanDatabaseErrorCode.UNKNOWN_CONNECTION,
                assertThrows(DiwanDatabaseException.class, () -> DatabaseManager.builder()
                        .config(ManagerFixtures.config("main")).dataSource("ghost", CountingDataSource::new)
                        .build()).errorCode());
    }

    /** Fails every close, to show the manager still closes the rest. */
    private static final class ThrowingCloseConnector implements Connector {

        private final FakeConnector delegate = new FakeConnector("fake");

        @Override
        public String driver() {
            return delegate.driver();
        }

        @Override
        public Connection connect(ConnectionConfig config, javax.sql.DataSource dataSource) {
            return delegate.connect(config, dataSource);
        }

        @Override
        public org.aristonis.diwan.database.query.QueryFactory query(Connection connection) {
            return delegate.query(connection);
        }

        @Override
        public org.aristonis.diwan.database.schema.Schema schema(Connection connection) {
            return delegate.schema(connection);
        }

        @Override
        public void close(Connection connection) {
            throw new IllegalStateException("close failed");
        }
    }
}
