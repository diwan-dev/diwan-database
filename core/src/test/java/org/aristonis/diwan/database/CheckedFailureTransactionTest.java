// --- about start ---
// desc: Tests that a checked exception out of caller code rolls back, gives the session back and
//   reaches the caller as the same object.
// --- about end ---
package org.aristonis.diwan.database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.event.ConnectionListener;
import org.aristonis.diwan.database.event.TransactionEvent;
import org.aristonis.diwan.database.exception.QueryException;
import org.junit.jupiter.api.Test;

/** A checked exception, thrown past the compiler, is handled like an unchecked one. */
class CheckedFailureTransactionTest {

    private final FakeDriver driver = new FakeDriver();
    private final Connection db = Connection.builder().name("main").driver(driver).build();
    private final IOException checked = new IOException("disk");
    private final List<String> ran = new ArrayList<>();

    @Test
    void aTransactionRollsBackAndRunsOnlyTheRollbackCallbacks() {
        IOException thrown = assertThrows(IOException.class, () -> db.transaction(tx -> {
            tx.afterCommit(() -> ran.add("commit"));
            tx.afterRollback(() -> ran.add("rollback"));
            return sneakyThrow(checked);
        }));

        assertSame(checked, thrown);
        assertEquals(Arrays.asList("rollback"), ran);
        assertEquals(Arrays.asList("open", "begin", "rollback", "close"), driver.calls());
    }

    @Test
    void aCheckedFailureIsNotRetried() {
        AtomicInteger runs = new AtomicInteger();

        assertThrows(IOException.class, () -> db.transaction(tx -> {
            runs.incrementAndGet();
            return sneakyThrow(checked);
        }, 3));

        assertEquals(1, runs.get());
    }

    @Test
    void anInterruptedCallbackIsNotRetriedAfterARecordedConflict() {
        driver.failsOn("update t set a = 1", FakeDriver.failure("40001", DriverFailureKind.CONCURRENCY));
        InterruptedException interrupted = new InterruptedException("stop");
        AtomicInteger runs = new AtomicInteger();

        InterruptedException thrown = assertThrows(InterruptedException.class, () -> db.transaction(tx -> {
            runs.incrementAndGet();
            assertThrows(QueryException.class, () -> tx.update("update t set a = 1"));
            return sneakyThrow(interrupted);
        }, 3));

        assertSame(interrupted, thrown);
        assertEquals(1, runs.get());
    }

    @Test
    void aNestedTransactionRollsBackItsSavepointAndTheOuterOneGoesOn() {
        db.transaction(tx -> {
            IOException thrown = assertThrows(IOException.class, () -> tx.transaction(inner -> {
                inner.afterRollback(() -> ran.add("rollback"));
                return sneakyThrow(checked);
            }));
            assertSame(checked, thrown);
            assertEquals(1, tx.transactionLevel());
            return tx.statement("insert after");
        });

        assertEquals(Arrays.asList("rollback"), ran);
        assertTrue(driver.calls().stream().anyMatch(call -> call.startsWith("rollbackTo")));
        assertTrue(driver.calls().contains("commit"));
    }

    @Test
    void aSessionIsDiscardedOnce() {
        IOException thrown = assertThrows(IOException.class,
                () -> db.session(session -> sneakyThrow(checked)));

        assertSame(checked, thrown);
        assertEquals(Arrays.asList("open", "discard"), driver.calls());
    }

    @Test
    void aTransactionInsideASessionRollsBackAndKeepsTheSession() {
        db.session(session -> {
            IOException thrown = assertThrows(IOException.class, () -> session.transaction(tx -> {
                tx.afterRollback(() -> ran.add("rollback"));
                return sneakyThrow(checked);
            }));
            assertSame(checked, thrown);
            return null;
        });

        assertEquals(Arrays.asList("rollback"), ran);
        assertEquals(Arrays.asList("open", "begin", "rollback", "close"), driver.calls());
    }

    @Test
    void aStrictConnectionIsUsableAgainAfterwards() {
        Connection strict = Connection.builder().name("strict").driver(driver)
                .strictTransactions(true).build();

        assertThrows(IOException.class, () -> strict.transaction(tx -> sneakyThrow(checked)));

        strict.statement("insert after");
        assertEquals(0, driver.openSessions());
    }

    @Test
    void aCheckedFailureOfACommitCallbackReachesTheCallerUnwrapped() {
        IOException thrown = assertThrows(IOException.class, () -> db.transaction(tx -> {
            tx.afterCommit(() -> sneakyThrow(checked));
            return null;
        }));

        assertSame(checked, thrown);
    }

    @Test
    void aCheckedFailureOfTheBeginningListenerUndoesTheBegin() {
        db.events().addListener(beginningListener(1));

        IOException thrown = assertThrows(IOException.class, () -> db.transaction(tx -> null));

        assertSame(checked, thrown);
        assertEquals(Arrays.asList("open", "begin", "rollback", "close"), driver.calls());
    }

    @Test
    void aCheckedFailureOfTheSavepointListenerUndoesTheSavepoint() {
        db.events().addListener(beginningListener(2));

        db.transaction(tx -> {
            IOException thrown = assertThrows(IOException.class,
                    () -> tx.transaction(inner -> null));
            assertSame(checked, thrown);
            assertEquals(1, tx.transactionLevel());
            return null;
        });

        assertTrue(driver.calls().stream().anyMatch(call -> call.startsWith("rollbackTo")));
    }

    @Test
    void aCheckedFailureOfARowMapperGivesTheSessionBack() {
        driver.returns("select 1", Collections.singletonList(FakeDriver.row("a", 1)));

        IOException thrown = assertThrows(IOException.class,
                () -> db.cursor("select 1").map(row -> sneakyThrow(checked)).iterator().next());

        assertSame(checked, thrown);
        assertEquals(0, driver.openSessions());
        assertFalse(driver.calls().isEmpty());
    }

    @Test
    void aCheckedFailureOnAScopeCommitReachesTheCallerUnwrapped() {
        db.events().addListener(new ConnectionListener() {
            @Override
            public void transactionCommitted(TransactionEvent event) {
                sneakyThrow(checked);
            }
        });
        TransactionScope scope = db.beginJoinedTransaction();

        assertSame(checked, assertThrows(IOException.class, scope::commit));

        assertEquals(0, db.transactionLevel());
        assertEquals(0, driver.openSessions());
    }

    private ConnectionListener beginningListener(int level) {
        return new ConnectionListener() {
            @Override
            public void transactionBeginning(TransactionEvent event) {
                if (event.level() == level) {
                    sneakyThrow(checked);
                }
            }
        };
    }

    private static <T> T sneakyThrow(Throwable failure) {
        return CheckedFailureTransactionTest.<RuntimeException, T>throwAs(failure);
    }

    @SuppressWarnings("unchecked")
    private static <E extends Throwable, T> T throwAs(Throwable failure) throws E {
        throw (E) failure;
    }
}
