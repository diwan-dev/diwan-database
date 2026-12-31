// --- about start ---
// desc: Tests that a lock wait timeout is retried like any concurrency failure, and that a failed
//   commit is not retried.
// --- about end ---
package org.aristonis.diwan.database;

import static org.aristonis.diwan.database.FakeDriver.failure;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.aristonis.diwan.database.exception.QueryException;
import org.junit.jupiter.api.Test;

/** A failure with the lock wait kind retries exactly as the concurrency failure it also is. */
class LockWaitRetryTest {

    private static final String UPDATE = "update t set a = 1";
    private static final int ATTEMPTS = 3;

    private final FakeDriver driver = new FakeDriver();
    private final AtomicInteger runs = new AtomicInteger();

    private Connection connection() {
        return Connection.builder().name("main").driver(driver).build();
    }

    private static DriverException lockWait() {
        return failure("55P03", DriverFailureKind.CONCURRENCY, DriverFailureKind.LOCK_WAIT_TIMEOUT);
    }

    private int runWithAttempts() {
        return connection().transaction(tx -> {
            runs.incrementAndGet();
            return tx.update(UPDATE);
        }, ATTEMPTS);
    }

    @Test
    void aCallbackFailingWithALockWaitIsRetriedUntilItSucceeds() {
        driver.affects(UPDATE, 1).failsTimes(UPDATE, lockWait(), 2);

        int changed = runWithAttempts();

        assertEquals(1, changed);
        assertEquals(3, runs.get());
    }

    @Test
    void aLockWaitUsesTheSameNumberOfAttemptsAsASerializationFailure() {
        driver.failsOn(UPDATE, lockWait());
        assertThrows(QueryException.class, this::runWithAttempts);
        int lockWaitRuns = runs.getAndSet(0);

        FakeDriver other = new FakeDriver();
        other.failsOn(UPDATE, failure("40001", DriverFailureKind.CONCURRENCY));
        assertThrows(QueryException.class, () -> Connection.builder().name("main").driver(other).build()
                .transaction(tx -> {
                    runs.incrementAndGet();
                    return tx.update(UPDATE);
                }, ATTEMPTS));

        assertEquals(ATTEMPTS, lockWaitRuns);
        assertEquals(lockWaitRuns, runs.get());
    }

    @Test
    void aFailureThatKeepsTimingOutIsAConcurrencyFailure() {
        driver.failsOn(UPDATE, lockWait());

        QueryException thrown = assertThrows(QueryException.class, this::runWithAttempts);

        assertTrue(thrown.isConcurrencyFailure());
    }

    @Test
    void aCommitFailingWithALockWaitIsNotRetried() {
        driver.failsToCommit(lockWait());

        assertThrows(QueryException.class, this::runWithAttempts);

        assertEquals(1, runs.get());
    }
}
