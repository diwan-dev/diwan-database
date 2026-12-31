// --- about start ---
// desc: Tests the raw SQL table report: what the row hooks and table listeners receive, and when.
// outline: RawTableReportTest
// --- about end ---
package org.aristonis.diwan.database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.aristonis.diwan.database.event.ConnectionEvents;
import org.aristonis.diwan.database.event.RowChangeKind;
import org.aristonis.diwan.database.event.RowsChanged;
import org.aristonis.diwan.database.event.TableChangeKind;
import org.aristonis.diwan.database.event.TablesChanged;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.internal.RowChanges;
import org.aristonis.diwan.database.manager.ConnectionEstablished;
import org.aristonis.diwan.database.manager.DatabaseManager;
import org.aristonis.diwan.database.manager.FakeConnector;
import org.aristonis.diwan.database.manager.ManagerFixtures;
import org.aristonis.diwan.database.manager.ManagerListener;
import org.junit.jupiter.api.Test;

class RawTableReportTest {

    private final FakeDriver driver = new FakeDriver();
    private final Connection db = Connection.builder().name("main").driver(driver).build();
    private final List<RowsChanged> rows = new ArrayList<>();
    private final List<TablesChanged> tables = new ArrayList<>();

    private void hookAndListen() {
        db.events().onRowsChanged((tx, change) -> rows.add(change));
        db.events().onTablesChanged(tables::add);
    }

    private List<String> hookedTables() {
        List<String> names = new ArrayList<>();
        for (RowsChanged change : rows) {
            names.add(change.table());
        }
        return names;
    }

    @Test
    void outsideATransactionTheHookRunsInItsOwn() {
        hookAndListen();

        db.tablesChanged("orders as o");

        assertEquals(1, rows.size());
        assertEquals("main", rows.get(0).connectionName());
        assertEquals("orders", rows.get(0).table());
        assertEquals(RowChangeKind.AFFECTED, rows.get(0).kind());
        assertFalse(rows.get(0).isEveryRowKnown());
        assertTrue(rows.get(0).keys().isEmpty());
        assertTrue(rows.get(0).columns().isEmpty());
        assertTrue(driver.calls().contains("begin"), driver.calls().toString());
        assertTrue(driver.calls().contains("commit"), driver.calls().toString());
        assertTrue(tables.get(0).touches("orders"));
    }

    @Test
    void theHookWritesWithTheConnectionOfTheReport() {
        List<Integer> levels = new ArrayList<>();
        db.events().onRowsChanged((tx, change) -> levels.add(tx.transactionLevel()));

        db.transaction(tx -> {
            tx.tablesChanged("orders");
            return null;
        });

        assertEquals(Collections.singletonList(2), levels);
    }

    @Test
    void oneKindIsPassedOn() {
        hookAndListen();

        db.tablesChanged("orders", TableChangeKind.DELETED, TableChangeKind.DELETED);

        assertEquals(RowChangeKind.DELETED, rows.get(0).kind());
        assertEquals(EnumSet.of(TableChangeKind.DELETED), tables.get(0).kinds("orders"));
    }

    @Test
    void noKindGivesAffectedAndAllThreeTableKinds() {
        hookAndListen();

        db.tablesChanged("orders");

        assertEquals(RowChangeKind.AFFECTED, rows.get(0).kind());
        assertEquals(EnumSet.allOf(TableChangeKind.class), tables.get(0).kinds("orders"));
    }

    @Test
    void twoKindsGiveAffected() {
        hookAndListen();

        db.tablesChanged("orders", TableChangeKind.INSERTED, TableChangeKind.UPDATED);

        assertEquals(RowChangeKind.AFFECTED, rows.get(0).kind());
        assertEquals(EnumSet.of(TableChangeKind.INSERTED, TableChangeKind.UPDATED), tables.get(0).kinds("orders"));
    }

    @Test
    void theTableEventWaitsForTheCommit() {
        hookAndListen();

        db.transaction(tx -> {
            tx.tablesChanged("orders");
            assertEquals(1, rows.size());
            assertTrue(tables.isEmpty());
            return null;
        });

        assertEquals(1, tables.size());
    }

    @Test
    void aRolledBackTransactionAnnouncesNothing() {
        hookAndListen();

        assertThrows(IllegalStateException.class, () -> db.transaction(tx -> {
            tx.tablesChanged("orders");
            throw new IllegalStateException("undo");
        }));

        assertTrue(tables.isEmpty());
    }

    @Test
    void aHookFailureRollsBackAndAnnouncesNothing() {
        IllegalStateException failure = new IllegalStateException("no");
        db.events().onTablesChanged(tables::add);
        db.events().onRowsChanged((tx, change) -> {
            throw failure;
        });

        IllegalStateException thrown =
                assertThrows(IllegalStateException.class, () -> db.tablesChanged("orders"));

        assertSame(failure, thrown);
        assertTrue(driver.calls().contains("rollback"), driver.calls().toString());
        assertFalse(driver.calls().contains("commit"), driver.calls().toString());
        assertTrue(tables.isEmpty());
    }

    @Test
    void aCaughtHookFailureStillAnnouncesNothingAfterTheCommit() {
        db.events().onTablesChanged(tables::add);
        db.events().onRowsChanged((tx, change) -> {
            throw new IllegalStateException("no");
        });

        db.transaction(tx -> {
            assertThrows(IllegalStateException.class, () -> tx.tablesChanged("orders"));
            return null;
        });

        assertTrue(tables.isEmpty());
    }

    @Test
    void aSkippedTableTakesNoTransactionAndIsStillAnnounced() {
        db.events().onRowsChangedExcept(Arrays.asList("ORDERS"), (tx, change) -> rows.add(change));
        db.events().onTablesChanged(tables::add);

        db.tablesChanged("orders as o");

        assertTrue(rows.isEmpty());
        assertEquals(1, tables.size());
        assertFalse(driver.calls().contains("begin"), driver.calls().toString());
    }

    @Test
    void aSwitchedOffCallRunsNoHookAndIsStillAnnounced() {
        hookAndListen();

        db.events().withoutRowChanges(() -> db.tablesChanged("orders"));

        assertTrue(rows.isEmpty());
        assertEquals(1, tables.size());
    }

    @Test
    void withoutAHookNoTransactionIsOpened() {
        db.events().onTablesChanged(tables::add);

        db.tablesChanged("orders");

        assertEquals(1, tables.size());
        assertEquals(0, driver.sessionsOpened());
    }

    @Test
    void aReportMadeByATableListenerReachesTheHook() {
        hookAndListen();
        db.events().onTablesChanged(event -> {
            if (event.touches("orders")) {
                db.tablesChanged("audit");
            }
        });

        db.tablesChanged("orders");

        assertEquals(Arrays.asList("orders", "audit"), hookedTables());
    }

    @Test
    void aReportMadeInAHookDoesNotReachTheHooks() {
        db.events().onTablesChanged(tables::add);
        db.events().onRowsChanged((tx, change) -> {
            rows.add(change);
            tx.tablesChanged("audit");
        });

        db.tablesChanged("orders");

        assertEquals(Collections.singletonList("orders"), hookedTables());
        assertTrue(tables.get(0).touches("audit"));
    }

    @Test
    void pretendModeDoesNothing() {
        hookAndListen();

        db.pretend(pretend -> pretend.tablesChanged("orders"));

        assertTrue(rows.isEmpty());
        assertTrue(tables.isEmpty());
        assertEquals(0, driver.sessionsOpened());
    }

    @Test
    void refusesABlankTableAndNulls() {
        DiwanDatabaseException error =
                assertThrows(DiwanDatabaseException.class, () -> db.tablesChanged(" "));

        assertEquals(DiwanDatabaseErrorCode.INVALID_TABLE_NAME, error.errorCode());
        assertThrows(NullPointerException.class, () -> db.tablesChanged(null));
        assertThrows(NullPointerException.class, () -> db.tablesChanged("orders", (TableChangeKind) null));
    }

    private static Connection wrapped(ConnectionEvents events) {
        InvocationHandler handler = (proxy, method, args) -> {
            if (method.isDefault() && method.getName().equals("tablesChanged")) {
                return InvocationHandler.invokeDefault(proxy, method, args);
            }
            return method.getName().equals("events") ? events : null;
        };
        return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                new Class<?>[] {Connection.class}, handler);
    }

    @Test
    void aWrappedConnectionCannotTakeAReport() {
        DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                () -> wrapped(db.events()).tablesChanged("orders"));

        assertEquals(DiwanDatabaseErrorCode.UNSUPPORTED_BY_DRIVER, error.errorCode());
    }

    @Test
    void aWrappedConnectionWithRowHooksIsRefused() {
        hookAndListen();

        DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                () -> RowChanges.isWatched(wrapped(db.events()), "orders"));

        assertEquals(DiwanDatabaseErrorCode.ROW_CHANGE_UNSUPPORTED, error.errorCode());
    }

    @Test
    void aWrappedConnectionWithoutRowHooksIsNotWatched() {
        assertFalse(RowChanges.isWatched(wrapped(db.events()), "orders"));
        assertFalse(RowChanges.isWatched(wrapped(null), "orders"));
    }

    @Test
    void theBridgeRemovesTheAliasAndIsNotWatchedInPretendMode() {
        db.events().onRowsChangedExcept(Arrays.asList("orders"), (tx, change) -> rows.add(change));

        assertFalse(RowChanges.isWatched(db, "orders as o"));
        assertTrue(RowChanges.isWatched(db, "users as u"));
        db.pretend(pretend -> assertFalse(RowChanges.isWatched(pretend, "users")));
    }

    @Test
    void theBridgeHandsKeysAndColumnsToTheHook() {
        hookAndListen();
        Map<String, Object> key = new LinkedHashMap<>();
        key.put("id", 1);

        db.transaction(tx -> {
            RowChanges.fire(tx, "orders as o", RowChangeKind.UPDATED,
                    Collections.singletonList(key), Collections.singletonList("total"));
            return null;
        });

        assertEquals("orders", rows.get(0).table());
        assertEquals(Collections.singletonList(key), rows.get(0).keys());
        assertEquals(Collections.singleton("total"), rows.get(0).columns());
        assertTrue(rows.get(0).isEveryRowKnown());
    }

    @Test
    void aHookSetOnTheBuilderIsRegisteredOnTheConnection() {
        Connection built = Connection.builder().name("main").driver(driver)
                .onRowsChangedExcept(Arrays.asList("audit"), (tx, change) -> rows.add(change))
                .build();

        built.tablesChanged("audit");
        built.tablesChanged("orders");

        assertEquals(Collections.singletonList("orders"), hookedTables());
    }

    @Test
    void aHookSetOnTheManagerSurvivesPurge() {
        FakeConnector connector = new FakeConnector(ManagerFixtures.DRIVER).connectionFactory(
                config -> Connection.builder().name(config.name()).driver(new FakeDriver()).build());
        ManagerListener writing = new ManagerListener() {
            @Override
            public void connectionEstablished(ConnectionEstablished event) {
                event.connection().tablesChanged("seeded");
            }
        };

        try (DatabaseManager manager = DatabaseManager.builder()
                .config(ManagerFixtures.config("main"))
                .connector(connector)
                .managerListener(writing)
                .onRowsChanged((tx, change) -> rows.add(change))
                .build()) {
            manager.connection("main").tablesChanged("orders");
            manager.purge("main");
            manager.connection("main").tablesChanged("orders");
        }

        assertEquals(Arrays.asList("seeded", "orders", "seeded", "orders"), hookedTables());
    }
}
