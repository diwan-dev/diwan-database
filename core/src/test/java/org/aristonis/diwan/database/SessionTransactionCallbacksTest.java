// --- about start ---
// desc: Tests that commit and rollback callbacks are refused where the commit they need is not
//   theirs, and that a session transaction counts as the thread's transaction.
// outline: SessionTransactionCallbacksTest
// --- about end ---
package org.aristonis.diwan.database;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.event.ConnectionListener;
import org.aristonis.diwan.database.event.TransactionEvent;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.exception.QueryException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Where a commit or rollback callback and a root call are accepted around a session transaction. */
class SessionTransactionCallbacksTest {

    private static final String WRITE = "insert into audit values (1)";
    private static final long WAIT_SECONDS = 5;

    private final FakeDriver driver = new FakeDriver();
    private final List<String> ran = new ArrayList<>();

    private Connection connection(boolean isBound, boolean isStrict) {
        return Connection.builder().name("main").driver(driver)
                .threadBoundTransactions(isBound).strictTransactions(isStrict).build();
    }

    private static void assertCode(DiwanDatabaseErrorCode code, Runnable call) {
        DiwanDatabaseException refused = assertThrows(DiwanDatabaseException.class, call::run);
        assertEquals(code, refused.errorCode());
    }

    private void assertCallbacksRefused(DiwanDatabaseErrorCode code, Connection connection) {
        assertCode(code, () -> connection.afterCommit(() -> ran.add("commit")));
        assertCode(code, () -> connection.afterRollback(() -> ran.add("rollback")));
        assertFalse(connection.canDeferUntilCommit());
    }

    private void assertRootRefused(Connection root) {
        DiwanDatabaseErrorCode code = DiwanDatabaseErrorCode.ROOT_CONNECTION_IN_TRANSACTION;
        assertCallbacksRefused(code, root);
        assertCode(code, () -> root.insert(WRITE));
        assertCode(code, () -> root.select("select 1"));
        assertCode(code, () -> root.session(held -> null));
        assertCode(code, () -> root.transaction(tx -> null));
        assertCode(code, () -> root.beginTransaction());
    }

    // The root behaves as it does with no transaction anywhere on the thread.
    private void assertRootFree(Connection root) {
        ran.clear();
        assertTrue(root.canDeferUntilCommit());
        root.insert(WRITE);
        root.afterCommit(() -> ran.add("now"));
        root.afterRollback(() -> ran.add("never"));
        assertEquals(Arrays.asList("now"), ran);
    }

    @ParameterizedTest(name = "bound {0}, strict {1}")
    @CsvSource({"true,true", "true,false", "false,true", "false,false"})
    void aSessionRefusesCallbacksWhileItsOwnTransactionRuns(boolean isBound, boolean isStrict) {
        Connection db = connection(isBound, isStrict);

        db.session(session -> session.transaction(tx -> {
            assertCallbacksRefused(DiwanDatabaseErrorCode.CALLBACK_ON_WRONG_CONNECTION, session);
            return null;
        }));

        assertTrue(ran.isEmpty());
    }

    @Test
    void aNullCallbackIsReportedBeforeTheRefusal() {
        Connection db = connection(false, true);

        db.session(session -> session.transaction(tx -> {
            assertThrows(NullPointerException.class, () -> session.afterCommit(null));
            assertThrows(NullPointerException.class, () -> session.afterRollback(null));
            assertThrows(NullPointerException.class, () -> db.afterCommit(null));
            assertThrows(NullPointerException.class, () -> db.afterRollback(null));
            return null;
        }));
    }

    @Test
    void aSessionOutsideATransactionRunsAndDropsCallbacksAsBefore() {
        Connection db = connection(true, true);

        db.session(session -> {
            assertRootFree(session);
            session.transaction(tx -> null);
            assertRootFree(session);
            return null;
        });
    }

    @ParameterizedTest(name = "bound {0}")
    @CsvSource({"true", "false"})
    void strictModeRefusesEveryRootCallInsideASessionTransaction(boolean isBound) {
        Connection db = connection(isBound, true);

        db.session(session -> session.transaction(tx -> {
            assertRootRefused(db);
            return null;
        }));

        assertFalse(driver.calls().contains("execute " + WRITE + " []"), driver.calls().toString());
        assertRootFree(db);
    }

    @ParameterizedTest(name = "bound {0}")
    @CsvSource({"true", "false"})
    void lenientModeKeepsTheRootAsBeforeInsideASessionTransaction(boolean isBound) {
        Connection db = connection(isBound, false);

        db.session(session -> session.transaction(tx -> {
            assertRootFree(db);
            return null;
        }));
    }

    @Test
    void theRootStaysRefusedAfterANestedSavepointEnds() {
        Connection db = connection(true, true);

        db.session(session -> session.transaction(tx -> {
            tx.transaction(inner -> null);
            assertRootRefused(db);
            assertCallbacksRefused(DiwanDatabaseErrorCode.CALLBACK_ON_WRONG_CONNECTION, session);
            return null;
        }));
    }

    @Test
    void everyRetriedAttemptCountsOnceAndLeavesNothingBehind() {
        driver.failsWithConcurrency("update t set a = 1", 2);
        Connection db = connection(true, true);

        db.session(session -> session.transaction(tx -> {
            assertRootRefused(db);
            return tx.update("update t set a = 1");
        }, 3));

        assertRootFree(db);
    }

    @Test
    void aFailedBeginLeavesTheThreadOutsideAnyTransaction() {
        driver.failsToBeginOnce(FakeDriver.failure("HY000", DriverFailureKind.CONCURRENCY));
        Connection db = connection(true, true);

        db.session(session -> {
            assertThrows(QueryException.class, () -> session.transaction(tx -> null));
            assertRootFree(db);
            assertRootFree(session);
            return null;
        });
    }

    @Test
    void aFailedBeginningListenerLeavesTheThreadOutsideAnyTransaction() {
        IllegalStateException failure = new IllegalStateException("listener");
        Connection db = connection(true, true);
        db.events().addListener(new ConnectionListener() {
            @Override
            public void transactionBeginning(TransactionEvent event) {
                throw failure;
            }
        });

        db.session(session -> {
            assertThrows(RuntimeException.class, () -> session.transaction(tx -> null));
            assertRootFree(db);
            assertRootFree(session);
            return null;
        });
    }

    @Test
    void aScopeClosedOnAnotherThreadFreesItsOpener() throws InterruptedException {
        Connection db = connection(false, true);
        TransactionScope scope = db.beginTransaction();
        assertFalse(db.canDeferUntilCommit());
        AtomicReference<Throwable> failure = new AtomicReference<>();

        Thread other = new Thread(() -> {
            try {
                scope.close();
            } catch (Throwable error) {
                failure.set(error);
            }
        });
        other.start();
        other.join(TimeUnit.SECONDS.toMillis(WAIT_SECONDS));

        assertFalse(other.isAlive());
        assertNull(failure.get());
        assertRootFree(db);
    }

    @Test
    void anUnboundRootTransactionRefusesRootCallbacksOnlyInStrictMode() {
        Connection strict = connection(false, true);

        strict.transaction(tx -> {
            assertCallbacksRefused(DiwanDatabaseErrorCode.ROOT_CONNECTION_IN_TRANSACTION, strict);
            return null;
        });
        try (TransactionScope scope = strict.beginTransaction()) {
            assertCallbacksRefused(DiwanDatabaseErrorCode.ROOT_CONNECTION_IN_TRANSACTION, strict);
            scope.commit();
        }
        assertTrue(ran.isEmpty());

        Connection lenient = connection(false, false);
        lenient.transaction(tx -> {
            assertRootFree(lenient);
            return null;
        });
        try (TransactionScope scope = lenient.beginTransaction()) {
            assertRootFree(lenient);
            scope.commit();
        }
    }

    @Test
    void aBoundRootTransactionStillDefersRootCallbacks() {
        Connection db = connection(true, true);

        db.transaction(tx -> {
            assertTrue(db.canDeferUntilCommit());
            db.afterCommit(() -> ran.add("commit"));
            assertTrue(ran.isEmpty());
            return null;
        });

        assertEquals(Arrays.asList("commit"), ran);
    }

    @Test
    void callbacksAfterTheCommitUseTheRootAndRegisterAgain() {
        Connection db = connection(true, true);
        List<String> later = new ArrayList<>();

        db.session(session -> session.transaction(tx -> {
            tx.afterCommit(() -> {
                db.insert(WRITE);
                db.afterCommit(() -> later.add("root"));
                session.afterCommit(() -> later.add("session"));
            });
            return null;
        }));

        assertEquals(Arrays.asList("root", "session"), later);
    }

    @Test
    void callbacksAfterTheRollbackUseTheRootAndRegisterAgain() {
        Connection db = connection(true, true);
        List<String> later = new ArrayList<>();

        assertThrows(IllegalStateException.class, () -> db.session(session -> session.transaction(tx -> {
            tx.afterRollback(() -> {
                db.insert(WRITE);
                db.afterCommit(() -> later.add("root"));
                session.afterCommit(() -> later.add("session"));
            });
            throw new IllegalStateException("fails");
        })));

        assertEquals(Arrays.asList("root", "session"), later);
    }

    @Test
    void aJoinedTransactionKeepsAnInnerSessionDeferring() {
        Connection db = connection(false, true);

        try (TransactionScope joined = db.beginJoinedTransaction()) {
            db.session(session -> session.transaction(tx -> {
                assertTrue(session.canDeferUntilCommit());
                session.afterCommit(() -> ran.add("commit"));
                return null;
            }));
            assertTrue(ran.isEmpty());
            joined.commit();
        }

        assertEquals(Arrays.asList("commit"), ran);
    }

    @Test
    void aTransactionCannotBeJoinedInsideASessionTransaction() {
        Connection db = connection(true, true);

        db.session(session -> session.transaction(tx -> {
            assertCode(DiwanDatabaseErrorCode.ROOT_CONNECTION_IN_TRANSACTION,
                    () -> db.beginJoinedTransaction());
            return null;
        }));
    }

    @Test
    void theSessionTransactionOfOneRootLeavesAnotherRootAlone() {
        Connection first = connection(true, true);
        FakeDriver otherDriver = new FakeDriver();
        Connection second = Connection.builder().name("second").driver(otherDriver).build();

        first.session(session -> session.transaction(tx -> {
            assertRootFree(second);
            second.session(held -> {
                assertRootFree(held);
                held.transaction(inner -> {
                    assertCallbacksRefused(DiwanDatabaseErrorCode.CALLBACK_ON_WRONG_CONNECTION, held);
                    return null;
                });
                return null;
            });
            assertRootRefused(first);
            return null;
        }));
    }

    @Test
    void eachListenerPhaseAcceptsRootCallsAsItsOpenPathAllows() {
        assertEquals(Arrays.asList("beginning:refused", "committing:refused", "beginning:refused",
                "rolledBack:refused"), rootCallsSeenByListeners(db -> {
                    db.transaction(tx -> null);
                    assertThrows(IllegalStateException.class, () -> db.transaction(tx -> {
                        throw new IllegalStateException("fails");
                    }));
                }));
        assertEquals(Arrays.asList("beginning:refused", "committing:refused", "beginning:refused",
                "rolledBack:allowed"), rootCallsSeenByListeners(db -> db.session(session -> {
                    session.transaction(tx -> null);
                    assertThrows(IllegalStateException.class, () -> session.transaction(tx -> {
                        throw new IllegalStateException("fails");
                    }));
                    return null;
                })));
        assertEquals(Arrays.asList("beginning:allowed", "committing:refused", "beginning:allowed",
                "rolledBack:allowed"), rootCallsSeenByListeners(db -> {
                    try (TransactionScope scope = db.beginTransaction()) {
                        scope.commit();
                    }
                    db.beginTransaction().close();
                }));
        assertEquals(Arrays.asList("beginning:allowed", "committing:allowed", "beginning:allowed",
                "rolledBack:allowed"), rootCallsSeenByListeners(db -> {
                    try (TransactionScope scope = db.beginJoinedTransaction()) {
                        scope.commit();
                    }
                    db.beginJoinedTransaction().close();
                }));
    }

    private List<String> rootCallsSeenByListeners(Consumer<Connection> work) {
        Connection db = connection(false, true);
        List<String> seen = Collections.synchronizedList(new ArrayList<String>());
        db.events().addListener(new ConnectionListener() {
            private void probe(String phase) {
                try {
                    db.insert(WRITE);
                    seen.add(phase + ":allowed");
                } catch (DiwanDatabaseException refused) {
                    assertEquals(DiwanDatabaseErrorCode.ROOT_CONNECTION_IN_TRANSACTION, refused.errorCode());
                    seen.add(phase + ":refused");
                }
            }

            @Override
            public void transactionBeginning(TransactionEvent event) {
                probe("beginning");
            }

            @Override
            public void transactionCommitting(TransactionEvent event) {
                probe("committing");
            }

            @Override
            public void transactionRolledBack(TransactionEvent event) {
                probe("rolledBack");
            }
        });
        assertDoesNotThrow(() -> work.accept(db));
        return new ArrayList<>(seen);
    }
}
