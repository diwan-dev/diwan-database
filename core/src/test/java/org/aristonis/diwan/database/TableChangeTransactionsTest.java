// --- about start ---
// desc: Tests when table change events fire around transactions, savepoints, sessions and
//   pretend mode.
// outline: TableChangeTransactionsTest, KeyProcessor, OrderListener
// --- about end ---
package org.aristonis.diwan.database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.event.ConnectionListener;
import org.aristonis.diwan.database.event.TableChangeKind;
import org.aristonis.diwan.database.event.TablesChanged;
import org.aristonis.diwan.database.event.TransactionEvent;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.exception.ListenerFailedException;
import org.aristonis.diwan.database.exception.QueryException;
import org.aristonis.diwan.database.query.Builder;
import org.aristonis.diwan.database.query.Processor;
import org.aristonis.diwan.database.query.QueryFactory;
import org.aristonis.diwan.database.sqlite.SQLiteQueryGrammar;
import org.junit.jupiter.api.Test;

/** Table change events fire right after a write outside a transaction and once, merged, after the outermost commit. */
class TableChangeTransactionsTest {

    private static final String UPDATE_BOOKINGS = "update \"bookings\" set \"status\" = ? where \"id\" = ?";
    private static final String DELETE_BOOKINGS = "delete from \"bookings\" where \"id\" = ?";
    private static final String UPDATE_FLAKY = "update \"flaky\" set \"a\" = ?";
    private static final long INSERTED_ID = 7L;

    private final FakeDriver driver = new FakeDriver();
    private final List<TablesChanged> events = new ArrayList<>();
    private final List<String> order = new ArrayList<>();

    private Connection connection() {
        Connection db = Connection.builder().name("main").driver(driver).build();
        db.events().onTablesChanged(events::add);
        return db;
    }

    private static QueryFactory factory(Connection connection) {
        return QueryFactory.of(connection, new SQLiteQueryGrammar(""), new KeyProcessor());
    }

    private static Builder table(Connection connection, String name) {
        return factory(connection).table(name);
    }

    private static void insert(Connection connection, String table) {
        table(connection, table).insert(Map.of("name", "x"));
    }

    private static int update(Connection connection, String table) {
        return table(connection, table).where("id", 1).update(Map.of("status", "paid"));
    }

    private List<String> tables(int event) {
        return new ArrayList<>(events.get(event).tables());
    }

    /** Returns the key from the insert that the builder ran, as the SQLite processor does. */
    private static final class KeyProcessor extends Processor {
        @Override
        public Object processInsertGetId(Builder query, String sql, List<Object> values, String sequence) {
            query.getConnection().insert(sql, values);
            return INSERTED_ID;
        }
    }

    @Test
    void firesOneEventRightAfterEachWriteOutsideATransaction() {
        Connection db = connection();

        insert(db, "bookings");
        assertEquals(1, events.size());
        driver.affects(UPDATE_BOOKINGS, 1);
        update(db, "bookings");

        assertEquals(2, events.size());
        assertEquals(EnumSet.of(TableChangeKind.INSERTED), events.get(0).kinds("bookings"));
        assertEquals(EnumSet.of(TableChangeKind.UPDATED), events.get(1).kinds("bookings"));
    }

    @Test
    void carriesTheNameOfTheConnection() {
        insert(connection(), "bookings");

        assertEquals("main", events.get(0).connectionName());
    }

    @Test
    void firesNothingBeforeTheCommitAndOneMergedEventAfterIt() {
        driver.affects(UPDATE_BOOKINGS, 1);
        driver.affects(DELETE_BOOKINGS, 1);
        Connection db = connection();

        db.transaction(tx -> {
            insert(tx, "bookings");
            insert(tx, "payments");
            update(tx, "bookings");
            table(tx, "bookings").where("id", 1).delete();
            assertTrue(events.isEmpty());
            return null;
        });

        assertEquals(1, events.size());
        assertEquals(Arrays.asList("bookings", "payments"), tables(0));
        assertEquals(EnumSet.of(TableChangeKind.INSERTED, TableChangeKind.UPDATED, TableChangeKind.DELETED),
                events.get(0).kinds("bookings"));
        assertEquals(EnumSet.of(TableChangeKind.INSERTED), events.get(0).kinds("payments"));
    }

    @Test
    void keepsTheChangeOrderOfTheTables() {
        connection().transaction(tx -> {
            insert(tx, "zebras");
            insert(tx, "apples");
            insert(tx, "zebras");
            return null;
        });

        assertEquals(Arrays.asList("zebras", "apples"), tables(0));
    }

    @Test
    void firesNothingWhenTheTransactionRollsBack() {
        Connection db = connection();

        assertThrows(IllegalStateException.class, () -> db.transaction(tx -> {
            insert(tx, "bookings");
            throw new IllegalStateException("business rule");
        }));

        assertTrue(events.isEmpty());
    }

    @Test
    void dropsTheTablesOfARolledBackSavepointAndKeepsTheRest() {
        connection().transaction(tx -> {
            insert(tx, "bookings");
            try {
                tx.transaction(inner -> {
                    insert(inner, "payments");
                    throw new IllegalStateException("inner failed");
                });
            } catch (IllegalStateException expected) {
                // the outer transaction carries on
            }
            return null;
        });

        assertEquals(1, events.size());
        assertEquals(Arrays.asList("bookings"), tables(0));
    }

    @Test
    void keepsTheTablesOfAReleasedSavepoint() {
        connection().transaction(tx -> {
            insert(tx, "bookings");
            tx.transaction(inner -> {
                insert(inner, "payments");
                return null;
            });
            return null;
        });

        assertEquals(1, events.size());
        assertEquals(Arrays.asList("bookings", "payments"), tables(0));
    }

    @Test
    void firesNothingWhenTheOnlyWriteSitsInARolledBackSavepoint() {
        connection().transaction(tx -> {
            try {
                tx.transaction(inner -> {
                    insert(inner, "payments");
                    throw new IllegalStateException("inner failed");
                });
            } catch (IllegalStateException expected) {
                // the outer transaction carries on
            }
            return null;
        });

        assertTrue(events.isEmpty());
    }

    @Test
    void firesOnceWithOnlyTheTablesOfTheAttemptThatCommitted() {
        driver.failsWithConcurrency(UPDATE_FLAKY, 1);
        Connection db = connection();
        int[] attempt = {0};

        db.transaction(tx -> {
            attempt[0]++;
            if (attempt[0] == 1) {
                insert(tx, "bookings");
                table(tx, "flaky").update(Map.of("a", 1));
            }
            insert(tx, "payments");
            return null;
        }, 3);

        assertEquals(2, attempt[0]);
        assertEquals(1, events.size());
        assertEquals(Arrays.asList("payments"), tables(0));
    }

    @Test
    void firesWhenTheCommitOutcomeIsUnknown() {
        driver.failsToCommit(FakeDriver.failure("08006", DriverFailureKind.CONNECTION_LOST,
                DriverFailureKind.COMMIT_OUTCOME_UNKNOWN));
        Connection db = connection();

        assertThrows(QueryException.class, () -> db.transaction(tx -> {
            insert(tx, "bookings");
            return null;
        }));
        try (TransactionScope scope = db.beginTransaction()) {
            insert(scope, "payments");
            assertThrows(QueryException.class, scope::commit);
        }

        assertEquals(2, events.size());
        assertEquals(Arrays.asList("bookings"), tables(0));
        assertEquals(Arrays.asList("payments"), tables(1));
    }

    @Test
    void firesNothingWhenTheCommitFailsForSure() {
        driver.failsToCommit(FakeDriver.failure("23000"));
        Connection db = connection();

        assertThrows(QueryException.class, () -> db.transaction(tx -> {
            insert(tx, "bookings");
            return null;
        }));

        assertTrue(events.isEmpty());
    }

    @Test
    void firesOnCommitOfABeginTransactionScope() {
        Connection db = connection();

        try (TransactionScope scope = db.beginTransaction()) {
            insert(scope, "bookings");
            assertTrue(events.isEmpty());
            scope.commit();
        }

        assertEquals(1, events.size());
        assertEquals(Arrays.asList("bookings"), tables(0));
    }

    @Test
    void firesNothingWhenABeginTransactionScopeRollsBack() {
        Connection db = connection();

        try (TransactionScope scope = db.beginTransaction()) {
            insert(scope, "bookings");
        }

        assertTrue(events.isEmpty());
    }

    @Test
    void refusesAReportOnTheRootInsideABeginTransactionScope() {
        Connection db = connection();

        try (TransactionScope scope = db.beginTransaction()) {
            insert(scope, "payments");
            DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                    () -> db.tablesChanged("bookings"));

            assertEquals(DiwanDatabaseErrorCode.ROOT_CONNECTION_IN_TRANSACTION, error.errorCode());
        }

        assertTrue(events.isEmpty());
    }

    @Test
    void refusesAReportOnTheRootInsideASessionTransaction() {
        Connection db = connection();

        DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                () -> db.session(session -> session.transaction(tx -> {
                    db.tablesChanged("bookings");
                    return null;
                })));

        assertEquals(DiwanDatabaseErrorCode.ROOT_CONNECTION_IN_TRANSACTION, error.errorCode());
        assertTrue(events.isEmpty());
    }

    @Test
    void firesAtOnceForAReportOnTheRootInsideATransactionWhenStrictModeIsOff() {
        Connection db = Connection.builder().name("main").driver(driver)
                .strictTransactions(false).build();
        db.events().onTablesChanged(events::add);

        try (TransactionScope scope = db.beginTransaction()) {
            insert(scope, "payments");
            db.tablesChanged("bookings");

            assertEquals(1, events.size());
        }
    }

    @Test
    void defersAWriteMadeThroughTheRootOnAThreadJoinedToATransaction() {
        Connection db = connection();

        db.transaction(tx -> {
            insert(db, "bookings");
            assertTrue(events.isEmpty());
            return null;
        });

        assertEquals(1, events.size());
        assertEquals(Arrays.asList("bookings"), tables(0));
    }

    @Test
    void defersAWriteMadeInASessionInsideATransaction() {
        connection().transaction(tx -> tx.session(session -> {
            insert(session, "bookings");
            assertTrue(events.isEmpty());
            return null;
        }));

        assertEquals(1, events.size());
    }

    @Test
    void firesAtOnceForAWriteInASessionOutsideATransaction() {
        Connection db = connection();

        db.session(session -> {
            insert(session, "bookings");
            assertEquals(1, events.size());
            return null;
        });

        assertEquals(1, events.size());
    }

    @Test
    void firesRightAfterTheWriteInsideAnExternalTransaction() {
        driver.insideExternalTransaction();
        Connection db = connection();

        db.transaction(tx -> {
            insert(tx, "bookings");
            assertEquals(1, events.size());
            insert(tx, "payments");
            assertEquals(2, events.size());
            return null;
        });

        assertEquals(2, events.size());
    }

    @Test
    void stillFiresForAWriteInAnExternalSavepointThatRollsBack() {
        driver.insideExternalTransaction();

        connection().transaction(tx -> {
            try {
                tx.transaction(inner -> {
                    insert(inner, "payments");
                    throw new IllegalStateException("inner failed");
                });
            } catch (IllegalStateException expected) {
                // the outer transaction carries on
            }
            return null;
        });

        assertEquals(1, events.size());
        assertEquals(Arrays.asList("payments"), tables(0));
    }

    @Test
    void deliversEarlierWritesToAListenerRegisteredMidTransaction() {
        Connection db = Connection.builder().name("main").driver(driver).build();

        db.transaction(tx -> {
            insert(tx, "bookings");
            db.events().onTablesChanged(events::add);
            return null;
        });

        assertEquals(1, events.size());
        assertEquals(Arrays.asList("bookings"), tables(0));
    }

    @Test
    void tellsTheCommitListenerThenTheTablesThenTheAfterCommitCallbacks() {
        Connection db = Connection.builder().name("main").driver(driver)
                .listener(new OrderListener()).build();

        db.transaction(tx -> {
            insert(tx, "bookings");
            tx.afterCommit(() -> order.add("afterCommit"));
            return null;
        });

        assertEquals(Arrays.asList("committed", "tablesChanged", "afterCommit"), order);
    }

    @Test
    void runsAfterCommitCallbacksAndRethrowsWhenAListenerFailsInsideATransaction() {
        Connection db = connection();
        db.events().onTablesChanged(event -> {
            throw new IllegalStateException("listener failed");
        });

        assertThrows(ListenerFailedException.class, () -> db.transaction(tx -> {
            insert(tx, "bookings");
            tx.afterCommit(() -> order.add("afterCommit"));
            return null;
        }));

        assertEquals(Arrays.asList("afterCommit"), order);
        assertTrue(driver.calls().contains("commit"));
        assertEquals(1, events.size());
    }

    @Test
    void throwsFromTheWriteAfterTheStatementRanWhenAListenerFailsOutsideATransaction() {
        Connection db = connection();
        db.events().onTablesChanged(event -> {
            throw new IllegalStateException("listener failed");
        });

        assertThrows(ListenerFailedException.class, () -> table(db, "bookings").insertGetId(Map.of("name", "x")));

        assertTrue(driver.calls().stream().anyMatch(call -> call.startsWith("execute insert into \"bookings\"")));
    }

    @Test
    void firesNoNewEventForAWriteMadeInsideATablesChangedListener() {
        Connection db = connection();
        db.events().onTablesChanged(event -> insert(db, "audit"));

        insert(db, "bookings");

        assertEquals(1, events.size());
        assertEquals(Arrays.asList("bookings"), tables(0));
        assertTrue(driver.calls().stream().anyMatch(call -> call.startsWith("execute insert into \"audit\"")));
    }

    @Test
    void firesNothingInPretendMode() {
        Connection db = connection();

        db.pretend(pretend -> insert(pretend, "bookings"));

        assertTrue(events.isEmpty());
    }

    @Test
    void staysSilentForAConnectionThatIsNotDiwansOwn() {
        List<String> seen = new ArrayList<>();
        Connection foreign = (Connection) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {Connection.class}, (proxy, method, args) -> {
                    seen.add(method.getName());
                    Class<?> type = method.getReturnType();
                    if (type == String.class) {
                        return "";
                    }
                    if (type == boolean.class) {
                        return true;
                    }
                    return type == int.class ? Integer.valueOf(1) : null;
                });
        connection();

        insert(foreign, "bookings");

        assertTrue(seen.contains("insert"));
        assertTrue(events.isEmpty());
    }

    @Test
    void aListenerRunningOnOneThreadDoesNotSilenceAWriteOnAnotherThread() throws Exception {
        Connection db = connection();
        CountDownLatch inListener = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        List<TablesChanged> otherEvents = new CopyOnWriteArrayList<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        db.events().onTablesChanged(event -> {
            if (event.touches("blocker")) {
                inListener.countDown();
                await(release);
            } else {
                otherEvents.add(event);
            }
        });
        Thread blocker = new Thread(() -> {
            try {
                insert(db, "blocker");
            } catch (Throwable e) {
                failure.set(e);
            }
        });
        blocker.start();
        assertTrue(inListener.await(5, TimeUnit.SECONDS));

        Thread other = new Thread(() -> {
            try {
                insert(db, "guests");
            } catch (Throwable e) {
                failure.set(e);
            }
        });
        other.start();
        other.join(5000);
        release.countDown();
        blocker.join(5000);

        assertEquals(null, failure.get());
        assertEquals(1, otherEvents.size());
        assertEquals(List.of("guests"), new ArrayList<>(otherEvents.get(0).tables()));
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Records the order of the commit notification and the table change notification. */
    private final class OrderListener implements ConnectionListener {
        @Override
        public void transactionCommitted(TransactionEvent event) {
            order.add("committed");
        }

        @Override
        public void tablesChanged(TablesChanged event) {
            order.add("tablesChanged");
        }
    }
}
