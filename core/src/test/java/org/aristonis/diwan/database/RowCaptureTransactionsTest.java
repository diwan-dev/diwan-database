// --- about start ---
// desc: Tests the transaction or savepoint of a watched write, the order of hooks and table events
//   around it, and truncate.
// outline: RowCaptureTransactionsTest, CaptureGrammar
// --- about end ---
package org.aristonis.diwan.database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.aristonis.diwan.database.event.ConnectionListener;
import org.aristonis.diwan.database.event.RowChangeKind;
import org.aristonis.diwan.database.event.RowsChanged;
import org.aristonis.diwan.database.event.TablesChanged;
import org.aristonis.diwan.database.event.TransactionEvent;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.query.Builder;
import org.aristonis.diwan.database.query.Processor;
import org.aristonis.diwan.database.query.QueryFactory;
import org.aristonis.diwan.database.query.QueryGrammar;
import org.aristonis.diwan.database.query.ReturningRowWrites;
import org.aristonis.diwan.database.query.RowWrites;
import org.junit.jupiter.api.Test;

class RowCaptureTransactionsTest {

    private static final String UPDATE = "update \"orders\" set \"status\" = ? where \"id\" = ?";
    private static final String WATCHED = UPDATE + "\nreturning \"id\"";
    private static final String WATCHED_CALL = "query " + WATCHED + " [paid, 1]";

    private final FakeDriver driver = new FakeDriver()
            .returns(WATCHED, Collections.singletonList(FakeDriver.row("id", 1)));
    private final List<String> order = new ArrayList<>();
    private final List<RowsChanged> changes = new ArrayList<>();
    private final List<TablesChanged> tableEvents = new ArrayList<>();

    private Connection connection(boolean isBound, boolean isStrict) {
        Connection db = Connection.builder().name("main").driver(driver)
                .threadBoundTransactions(isBound).strictTransactions(isStrict).build();
        db.events().onTablesChanged(event -> {
            order.add(driver.calls().contains("commit") ? "tables after commit" : "tables");
            tableEvents.add(event);
        });
        return db;
    }

    private Connection watched() {
        Connection db = connection(true, true);
        watch(db);
        return db;
    }

    private void watch(Connection db) {
        db.events().onRowsChanged((tx, change) -> {
            order.add("hook");
            changes.add(change);
        });
    }

    private static QueryFactory factory(Connection connection) {
        return QueryFactory.of(connection, new CaptureGrammar(), new Processor());
    }

    private static int pay(Connection connection) {
        return factory(connection).table("orders").where("id", 1)
                .update(Collections.singletonMap("status", "paid"));
    }

    @Test
    void outsideATransactionTheWriteGetsItsOwn() {
        assertEquals(1, pay(watched()));

        assertEquals(Arrays.asList("open", "begin", WATCHED_CALL, "commit", "close"), driver.calls());
        assertEquals(Arrays.asList("hook", "tables after commit"), order);
    }

    @Test
    void insideATransactionTheWriteGetsASavepoint() {
        Connection db = watched();

        db.transaction(tx -> {
            pay(tx);
            assertTrue(tableEvents.isEmpty());
            return null;
        });

        assertEquals(Arrays.asList("open", "begin", "savepoint diwan_2", WATCHED_CALL,
                "releaseSavepoint diwan_2", "commit", "close"), driver.calls());
        assertEquals(1, tableEvents.size());
    }

    @Test
    void theHookWritesOnTheSameTransactionWithoutCallingItself() {
        Connection db = connection(true, true);
        db.events().onRowsChanged((tx, change) -> {
            changes.add(change);
            factory(tx).table("log").insert(Collections.singletonMap("t", change.table()));
        });

        pay(db);

        assertEquals(1, changes.size());
        assertTrue(driver.calls().contains("execute insert into \"log\" (\"t\") values (?) [orders]"));
        assertEquals(1, driver.sessionsOpened());
    }

    @Test
    void withAReadDriverEverythingOfAWatchedWriteRunsOnTheWriteSide() {
        FakeDriver read = new FakeDriver();
        Connection db = Connection.builder().name("main").driver(driver).readDriver(read).build();
        db.events().onRowsChanged((tx, change) -> tx.select("select a from t"));

        pay(db);

        assertEquals(Arrays.asList("open", "begin", WATCHED_CALL, "query select a from t []", "commit",
                "close"), driver.calls());
        assertTrue(read.calls().isEmpty(), read.calls().toString());
    }

    @Test
    void thePreparationRunsFirstInTheTransactionAndItsEventsFollowIt() {
        Connection db = watched();
        List<String> heard = new ArrayList<>();
        db.events().listen(query -> {
            if (query.sql().startsWith("prepare")) {
                heard.add(query.sql() + " " + driver.calls().contains("execute prepare two []"));
            }
        });

        QueryFactory.of(db, new CaptureGrammar(true), new Processor()).table("orders").where("id", 1)
                .update(Collections.singletonMap("status", "paid"));

        assertEquals(Arrays.asList("open", "begin", "execute prepare one []", "execute prepare two []",
                WATCHED_CALL, "commit", "close"), driver.calls());
        assertEquals(Arrays.asList("prepare one true", "prepare two true"), heard);
    }

    @Test
    void aFailingHookRollsBackItsSavepointOnly() {
        Connection db = connection(true, true);
        db.events().onRowsChanged((tx, change) -> {
            throw new IllegalStateException("no log");
        });

        db.transaction(tx -> {
            assertThrows(IllegalStateException.class, () -> pay(tx));
            return null;
        });

        assertTrue(driver.calls().contains("rollbackToSavepoint diwan_2"), driver.calls().toString());
        assertTrue(driver.calls().contains("commit"), driver.calls().toString());
        assertTrue(tableEvents.isEmpty());
    }

    @Test
    void aFailingQueryListenerUndoesTheWrite() {
        Connection db = watched();
        db.events().listen(query -> {
            if (query.sql().equals(WATCHED)) {
                throw new IllegalStateException("listener");
            }
        });

        db.transaction(tx -> {
            assertThrows(RuntimeException.class, () -> pay(tx));
            return null;
        });

        assertTrue(driver.calls().contains("rollbackToSavepoint diwan_2"), driver.calls().toString());
        assertTrue(changes.isEmpty());
        assertTrue(tableEvents.isEmpty());
    }

    @Test
    void aTransactionScopeGivesTheWriteASavepoint() {
        Connection db = watched();

        try (TransactionScope scope = db.beginTransaction()) {
            pay(scope);
            scope.commit();
        }

        assertTrue(driver.calls().contains("savepoint diwan_2"), driver.calls().toString());
        assertEquals(Arrays.asList("hook", "tables after commit"), order);
    }

    @Test
    void aJoinedTransactionTakesTheRootWrite() {
        Connection db = watched();

        try (TransactionScope scope = db.beginJoinedTransaction()) {
            pay(db);
            scope.commit();
        }

        assertTrue(driver.calls().contains("savepoint diwan_2"), driver.calls().toString());
        assertEquals(1, driver.sessionsOpened());
    }

    @Test
    void aSessionWriteBeginsOnTheSessionConnection() {
        Connection db = watched();

        db.session(held -> pay(held));

        assertEquals(Arrays.asList("begin", WATCHED_CALL, "commit"), driver.calls().subList(1, 4));
        assertEquals(1, driver.sessionsOpened());
    }

    @Test
    void aBoundRootWriteJoinsTheTransaction() {
        Connection db = watched();

        db.transaction(tx -> pay(db));

        assertEquals(1, driver.sessionsOpened());
        assertTrue(driver.calls().contains("savepoint diwan_2"), driver.calls().toString());
    }

    @Test
    void anUnboundStrictRootWriteIsRefusedAsWithoutAHook() {
        Connection db = connection(false, true);
        watch(db);

        DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                () -> db.transaction(tx -> pay(db)));

        assertEquals(DiwanDatabaseErrorCode.ROOT_CONNECTION_IN_TRANSACTION, error.errorCode());
        assertFalse(driver.calls().contains(WATCHED_CALL));
    }

    @Test
    void anUnboundRootWriteRunsInItsOwnTransaction() {
        Connection db = connection(false, false);
        watch(db);

        db.transaction(tx -> pay(db));

        assertEquals(2, driver.sessionsOpened());
    }

    @Test
    void aWriteOfACommittingListenerReachesTheHook() {
        Connection db = watched();
        AtomicReference<Boolean> isDone = new AtomicReference<>(false);
        db.events().addListener(new ConnectionListener() {
            @Override
            public void transactionCommitting(TransactionEvent event) {
                if (!isDone.getAndSet(true)) {
                    pay(db);
                }
            }
        });

        db.transaction(tx -> null);

        assertEquals(1, changes.size());
        assertEquals(1, driver.sessionsOpened());
    }

    @Test
    void aSkippedOrSwitchedOffTableTakesTheUsualPath() {
        Connection db = connection(true, true);
        db.events().onRowsChangedExcept(Collections.singletonList("orders"), (tx, change) -> changes.add(change));

        pay(db);

        assertEquals(Arrays.asList("open", "update " + UPDATE + " [paid, 1]", "close"), driver.calls());
        assertTrue(changes.isEmpty());
    }

    @Test
    void aPretendedWriteRunsNoHook() {
        Connection db = watched();

        List<LoggedQuery> logged = db.pretend(pretend -> pay(pretend));

        assertEquals(1, logged.size());
        assertEquals(UPDATE, logged.get(0).sql());
        assertTrue(changes.isEmpty());
    }

    @Test
    void truncateOfAWatchedTableTellsTheHookInsideOneTransaction() {
        factory(watched()).table("orders").truncate();

        assertEquals(Arrays.asList("open", "begin", "execute truncate table \"orders\" []", "commit", "close"),
                driver.calls());
        assertEquals(RowChangeKind.DELETED, changes.get(0).kind());
        assertFalse(changes.get(0).isEveryRowKnown());
        assertEquals(Arrays.asList("hook", "tables after commit"), order);
    }

    @Test
    void truncateOfSeveralTablesTellsTheWatchedOnesOnly() {
        Connection db = connection(true, true);
        db.events().onRowsChangedExcept(Collections.singletonList("logs"), (tx, change) -> changes.add(change));

        factory(db).truncate(Arrays.asList("orders", "logs"));

        assertEquals(1, changes.size());
        assertEquals("orders", changes.get(0).table());
        assertEquals(1, driver.calls().stream().filter("begin"::equals).count());
        assertEquals(1, tableEvents.size());
        assertEquals(Arrays.asList("orders", "logs"), new ArrayList<>(tableEvents.get(0).tables()));
    }

    @Test
    void aFailingHookUndoesATruncate() {
        Connection db = connection(true, true);
        db.events().onRowsChanged((tx, change) -> {
            throw new IllegalStateException("no log");
        });

        assertThrows(IllegalStateException.class,
                () -> factory(db).truncate(Collections.singletonList("orders")));

        assertTrue(driver.calls().contains("rollback"), driver.calls().toString());
        assertTrue(tableEvents.isEmpty());
    }

    @Test
    void aReportOnAnEndedTransactionIsRefused() {
        Connection db = connection(true, true);
        AtomicReference<Connection> ended = new AtomicReference<>();
        db.transaction(tx -> {
            ended.set(tx);
            return null;
        });

        DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                () -> ended.get().tablesChanged("orders"));

        assertSame(DiwanDatabaseErrorCode.CALLBACK_CONNECTION_ENDED, error.errorCode());
    }

    /** The base grammar with a fixed key column. */
    private static final class CaptureGrammar extends QueryGrammar {
        private final boolean isPreparing;

        CaptureGrammar() {
            this(false);
        }

        CaptureGrammar(boolean isPreparing) {
            super("");
            this.isPreparing = isPreparing;
        }

        @Override
        public int eagerKeyChunkSize() {
            return 900;
        }

        @Override
        public int inlineKeyChunkSize() {
            return 20_000;
        }

        @Override
        protected RowWrites rowWrites() {
            return new ReturningRowWrites() {
                @Override
                public void prepare(Builder query) {
                    if (isPreparing) {
                        withoutListeners(query, () -> {
                            query.getConnection().statement("prepare one");
                            return query.getConnection().statement("prepare two");
                        });
                    }
                }

                @Override
                public List<String> keyColumns(Builder query) {
                    return Collections.singletonList("id");
                }
            };
        }
    }
}
