// --- about start ---
// desc: Tests when the steps kept with keepForRollback run: at once when their transaction
//   level rolls back, never after a commit.
// --- about end ---
package org.aristonis.diwan.database;

import static org.aristonis.diwan.database.FakeDriver.failure;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.event.ConnectionListener;
import org.aristonis.diwan.database.event.TransactionEvent;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.exception.QueryException;
import org.junit.jupiter.api.Test;

class RollbackRestoreTest {

    private static final int GC_ROUNDS = 100;
    private static final long GC_PAUSE_MILLIS = 10;
    /** Deeper than any level, so the step is filed at the current one. */
    private static final int CURRENT = Integer.MAX_VALUE;

    /** An owner with identity equality, as keepForRollback asks for. */
    private static final class Owner {
    }

    private final FakeDriver driver = new FakeDriver();
    private final Connection db = Connection.builder().name("main").driver(driver).build();
    private final List<String> ran = new ArrayList<>();
    private final Owner owner = new Owner();
    // Held in fields: a kept owner that nobody else holds may be collected before the rollback.
    private final Owner other = new Owner();
    private final Owner third = new Owner();
    private final IllegalStateException boom = new IllegalStateException("boom");

    private void keep(Connection connection, Owner kept, String label) {
        connection.keepForRollback(CURRENT, kept, restored -> ran.add(label));
    }

    private void rollBack(TransactionCallback<Object> work) {
        IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> db.transaction(tx -> {
            work.run(tx);
            throw boom;
        }));
        assertSame(boom, thrown);
    }

    @Test
    void theStepReceivesItsOwner() {
        List<Owner> restored = new ArrayList<>();

        rollBack(tx -> {
            tx.keepForRollback(CURRENT, owner, restored::add);
            return null;
        });

        assertEquals(Collections.singletonList(owner), restored);
    }

    @Test
    void theFirstStepOfALevelWins() {
        rollBack(tx -> {
            keep(tx, owner, "first");
            keep(tx, owner, "second");
            return null;
        });

        assertEquals(Arrays.asList("first"), ran);
    }

    @Test
    void aReleasedSavepointLeavesTheOlderStepOfTheOuterLevel() {
        rollBack(tx -> {
            keep(tx, owner, "outer");
            tx.transaction(inner -> {
                keep(inner, owner, "inner");
                return null;
            });
            assertEquals(Collections.emptyList(), ran);
            return null;
        });

        assertEquals(Arrays.asList("outer"), ran);
    }

    @Test
    void theFirstOfTwoReleasedSavepointsWins() {
        rollBack(tx -> {
            tx.transaction(inner -> {
                keep(inner, owner, "first");
                return null;
            });
            tx.transaction(inner -> {
                keep(inner, owner, "second");
                return null;
            });
            return null;
        });

        assertEquals(Arrays.asList("first"), ran);
    }

    @Test
    void aSavepointRollbackRunsOnlyItsOwnStepAtOnce() {
        db.transaction(tx -> {
            keep(tx, other, "outer");
            assertThrows(IllegalStateException.class, () -> tx.transaction(inner -> {
                keep(inner, owner, "inner");
                throw boom;
            }));
            assertEquals(Arrays.asList("inner"), ran);
            return null;
        });

        assertEquals(Arrays.asList("inner"), ran);
    }

    @Test
    void aReleaseInTheThirdLevelHandsItsStepToTheSecond() {
        db.transaction(tx -> {
            keep(tx, owner, "one");
            assertThrows(IllegalStateException.class, () -> tx.transaction(two -> {
                two.transaction(three -> {
                    keep(three, owner, "three");
                    return null;
                });
                keep(two, owner, "two");
                throw boom;
            }));
            assertEquals(Arrays.asList("three"), ran);
            return null;
        });
    }

    @Test
    void theDeeperLevelRunsFirst() {
        rollBack(tx -> {
            keep(tx, owner, "outer");
            TransactionScope child = tx.beginTransaction();
            keep(child, owner, "inner");
            return null;
        });

        assertEquals(Arrays.asList("inner", "outer"), ran);
    }

    @Test
    void theStepRunsBeforeTheEventAndTheAfterRollbackCallbacks() {
        Connection listened = listened(new ConnectionListener() {
            @Override
            public void transactionRolledBack(TransactionEvent event) {
                ran.add("event " + event.level());
            }
        });

        assertThrows(IllegalStateException.class, () -> listened.transaction(tx -> {
            tx.afterRollback(() -> ran.add("callback"));
            keep(tx, owner, "outer");
            assertThrows(IllegalStateException.class, () -> tx.transaction(inner -> {
                keep(inner, other, "inner");
                throw boom;
            }));
            throw boom;
        }));

        assertEquals(Arrays.asList("inner", "event 2", "outer", "event 1", "callback"), ran);
    }

    @Test
    void theStepRunsBeforeTheNextAttempt() {
        driver.failsWithConcurrency("update t set a = 1", 1);

        db.transaction(tx -> {
            ran.add("attempt");
            keep(tx, owner, "restore");
            return tx.update("update t set a = 1");
        }, 3);

        assertEquals(Arrays.asList("attempt", "restore", "attempt"), ran);
    }

    @Test
    void aSessionTransactionRunsTheStepBeforeTheNextAttempt() {
        driver.failsWithConcurrency("update t set a = 1", 1);

        db.session(session -> session.transaction(tx -> {
            ran.add("attempt");
            keep(tx, owner, "restore");
            return tx.update("update t set a = 1");
        }, 3));

        assertEquals(Arrays.asList("attempt", "restore", "attempt"), ran);
    }

    @Test
    void aCommitRunsNothing() {
        db.transaction(tx -> {
            keep(tx, owner, "restore");
            return null;
        });
        try (TransactionScope scope = db.beginTransaction()) {
            keep(scope, owner, "scope");
            scope.commit();
        }

        assertEquals(Collections.emptyList(), ran);
    }

    @Test
    void aFailingAfterCommitCallbackRunsNothing() {
        assertThrows(IllegalStateException.class, () -> db.transaction(tx -> {
            keep(tx, owner, "restore");
            tx.afterCommit(() -> {
                throw boom;
            });
            return null;
        }));

        assertEquals(Collections.emptyList(), ran);
    }

    @Test
    void aScopeClosedWithoutCommitRunsTheStep() {
        try (TransactionScope scope = db.beginTransaction()) {
            keep(scope, owner, "restore");
        }

        assertEquals(Arrays.asList("restore"), ran);
    }

    @Test
    void aJoinedTransactionTakesStepsFromTheRootAndFromANestedTransaction() {
        try (TransactionScope scope = db.beginJoinedTransaction()) {
            assertEquals(1, scope.transactionLevel());
            keep(db, owner, "root");
            db.transaction(tx -> {
                keep(tx, owner, "nested");
                return null;
            });
            assertEquals(Collections.emptyList(), ran);
        }

        assertEquals(Arrays.asList("root"), ran);
    }

    @Test
    void aWriteThroughAScopeBelongsToTheOpenChildLevel() {
        try (TransactionScope outer = db.beginTransaction()) {
            TransactionScope child = outer.beginTransaction();
            keep(outer, owner, "restore");
            child.close();
            assertEquals(Arrays.asList("restore"), ran);
            outer.commit();
        }
    }

    @Test
    void aStepLeftByARollbackOnlySavepointStaysTheOlderOne() {
        driver.failsWithConcurrency("update t set a = 1", 1);

        assertThrows(DiwanDatabaseException.class, () -> db.transaction(tx -> {
            tx.transaction(inner -> {
                keep(inner, owner, "inner");
                assertThrows(QueryException.class, () -> inner.update("update t set a = 1"));
                return null;
            });
            keep(tx, owner, "outer");
            return null;
        }));

        assertEquals(Arrays.asList("inner"), ran);
    }

    @Test
    void anExternalTransactionRunsTheStepWhenItsSavepointRollsBack() {
        driver.insideExternalTransaction();

        rollBack(tx -> {
            keep(tx, owner, "restore");
            return null;
        });

        assertEquals(Arrays.asList("restore"), ran);
    }

    @Test
    void aRefusedSavepointRunsTheStepOfItsListener() {
        AtomicReference<Connection> current = new AtomicReference<>();
        Connection listened = listened(new ConnectionListener() {
            @Override
            public void transactionBeginning(TransactionEvent event) {
                if (event.level() == 2) {
                    keep(current.get(), owner, "restore");
                    throw boom;
                }
            }
        });

        listened.transaction(tx -> {
            current.set(tx);
            assertThrows(IllegalStateException.class, () -> tx.transaction(inner -> null));
            assertEquals(Arrays.asList("restore"), ran);
            return null;
        });

        assertEquals(Arrays.asList("restore"), ran);
    }

    @Test
    void aFailedRollbackCommandStillRunsTheStep() {
        driver.failsToRollback(failure("08006"));

        rollBack(tx -> {
            keep(tx, owner, "restore");
            return null;
        });

        assertEquals(Arrays.asList("restore"), ran);
    }

    @Test
    void aFailedSavepointRollbackStillRunsTheStep() {
        driver.losesSavepoints();

        assertThrows(DiwanDatabaseException.class, () -> db.transaction(tx -> {
            assertThrows(IllegalStateException.class, () -> tx.transaction(inner -> {
                keep(inner, owner, "restore");
                throw boom;
            }));
            assertEquals(Arrays.asList("restore"), ran);
            return null;
        }));

        assertEquals(Arrays.asList("restore"), ran);
    }

    @Test
    void aFailedCommitRunsTheStep() {
        driver.failsToCommit(failure("08006", DriverFailureKind.CONNECTION_LOST));

        assertThrows(QueryException.class, () -> db.transaction(tx -> {
            keep(tx, owner, "restore");
            return null;
        }));

        assertEquals(Arrays.asList("restore"), ran);
    }

    @Test
    void aThrowingStepLosesNoFailureAndStopsNoOtherStep() {
        IllegalArgumentException broken = new IllegalArgumentException("step");

        IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> db.transaction(tx -> {
            keep(tx, other, "first");
            tx.keepForRollback(CURRENT, owner, restored -> {
                throw broken;
            });
            keep(tx, third, "last");
            throw boom;
        }));

        assertSame(boom, thrown);
        assertTrue(isAttached(thrown, broken));
        assertEquals(2, ran.size());
    }

    @Test
    void aThrowingStepAndAThrowingListenerAreBothAttachedToTheFirstFailure() {
        IllegalArgumentException broken = new IllegalArgumentException("step");
        UnsupportedOperationException refused = new UnsupportedOperationException("listener");
        Connection listened = listened(new ConnectionListener() {
            @Override
            public void transactionRolledBack(TransactionEvent event) {
                if (event.level() == 2) {
                    throw refused;
                }
            }
        });

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> listened.transaction(tx -> tx.transaction(inner -> {
                    inner.keepForRollback(CURRENT, owner, restored -> {
                        throw broken;
                    });
                    throw boom;
                })));

        assertSame(boom, thrown);
        assertTrue(isAttached(thrown, broken));
        assertTrue(isAttached(thrown, refused));
    }

    @Test
    void closingAScopeThrowsTheFailureOfItsStep() {
        IllegalArgumentException broken = new IllegalArgumentException("step");
        TransactionScope scope = db.beginTransaction();
        scope.keepForRollback(CURRENT, owner, restored -> {
            throw broken;
        });

        IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class, scope::close);

        assertSame(broken, thrown);
        assertEquals(0, driver.openSessions());
    }

    @Test
    void aCheckedFailureRunsTheStep() {
        IOException checked = new IOException("disk");

        IOException thrown = assertThrows(IOException.class, () -> db.transaction(tx -> {
            keep(tx, owner, "restore");
            return sneakyThrow(checked);
        }));

        assertSame(checked, thrown);
        assertEquals(Arrays.asList("restore"), ran);
    }

    @Test
    void nothingIsKeptOutsideATransactionOrInPretend() {
        keep(db, owner, "outside");
        db.pretend(connection -> keep(connection, owner, "pretend"));
        rollBack(tx -> {
            tx.pretend(connection -> keep(connection, owner, "nested pretend"));
            return null;
        });

        assertEquals(Collections.emptyList(), ran);
    }

    @Test
    void anUnboundRootCallInsideATransactionKeepsNothing() {
        Connection unbound = Connection.builder().name("unbound").driver(driver)
                .threadBoundTransactions(false).strictTransactions(false).build();

        assertThrows(IllegalStateException.class, () -> unbound.transaction(tx -> {
            keep(unbound, owner, "root");
            keep(tx, owner, "tx");
            throw boom;
        }));

        assertEquals(Arrays.asList("tx"), ran);
    }

    @Test
    void anEndedConnectionRefusesAStep() {
        AtomicReference<Connection> leaked = new AtomicReference<>();
        db.transaction(tx -> {
            leaked.set(tx);
            return null;
        });

        assertThrows(DiwanDatabaseException.class, () -> keep(leaked.get(), owner, "late"));
    }

    @Test
    void aStepFiledForAnOuterLevelWinsOverOneAReleasedSavepointHandsUp() {
        rollBack(tx -> {
            tx.transaction(inner -> {
                inner.keepForRollback(1, owner, restored -> ran.add("outer"));
                keep(inner, owner, "inner");
                return null;
            });
            assertEquals(Collections.emptyList(), ran);
            return null;
        });

        assertEquals(Arrays.asList("outer"), ran);
    }

    @Test
    void aStepFiledForAnOuterLevelLeavesTheOpenSavepointAlone() {
        rollBack(tx -> {
            assertThrows(IllegalStateException.class, () -> tx.transaction(inner -> {
                keep(inner, owner, "inner");
                inner.keepForRollback(1, owner, restored -> ran.add("outer"));
                throw boom;
            }));
            assertEquals(Arrays.asList("inner"), ran);
            return null;
        });

        assertEquals(Arrays.asList("inner", "outer"), ran);
    }

    @Test
    void aStepForALevelBelowOneIsNotKept() {
        rollBack(tx -> {
            tx.keepForRollback(0, owner, restored -> ran.add("none"));
            return null;
        });

        assertEquals(Collections.emptyList(), ran);
    }

    @Test
    void aStepThatThrowsAnErrorStopsNoOtherAndTheSavepointsCommitCallbackNeverRuns() {
        AssertionError broken = new AssertionError("step");

        db.transaction(tx -> {
            IllegalStateException thrown = assertThrows(IllegalStateException.class,
                    () -> tx.transaction(inner -> {
                        inner.afterCommit(() -> ran.add("commit"));
                        keep(inner, other, "first");
                        inner.keepForRollback(CURRENT, owner, restored -> {
                            throw broken;
                        });
                        keep(inner, third, "last");
                        throw boom;
                    }));
            assertSame(boom, thrown);
            assertTrue(isAttached(thrown, broken));
            return null;
        });

        assertEquals(2, ran.size());
        assertTrue(ran.containsAll(Arrays.asList("first", "last")));
    }

    @Test
    void anOwnerNobodyHoldsIsCollectedWhileTheTransactionIsOpen() {
        db.transaction(tx -> {
            WeakReference<Owner> unheld = keepUnheld(tx);
            for (int round = 0; round < GC_ROUNDS && unheld.get() != null; round++) {
                System.gc();
                pause();
            }
            assertNull(unheld.get());
            return null;
        });
    }

    private WeakReference<Owner> keepUnheld(Connection connection) {
        Owner unheld = new Owner();
        keep(connection, unheld, "unheld");
        return new WeakReference<>(unheld);
    }

    private static void pause() {
        try {
            Thread.sleep(GC_PAUSE_MILLIS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AssertionError("interrupted while waiting for the collector", interrupted);
        }
    }

    private Connection listened(ConnectionListener listener) {
        return Connection.builder().name("listened").driver(driver).listener(listener).build();
    }

    private static boolean isAttached(Throwable failure, Throwable wanted) {
        for (Throwable suppressed : failure.getSuppressed()) {
            if (suppressed == wanted || isAttached(suppressed, wanted)) {
                return true;
            }
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable, R> R sneakyThrow(Throwable failure) throws T {
        throw (T) failure;
    }
}
