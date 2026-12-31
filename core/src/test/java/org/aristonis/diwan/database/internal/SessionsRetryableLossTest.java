// --- about start ---
// desc: Tests which failures count as a retryable connection loss.
// --- about end ---
package org.aristonis.diwan.database.internal;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Collections;
import java.util.EnumSet;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class SessionsRetryableLossTest {

    private static DriverException failure(String sqlState, DriverFailureKind... kinds) {
        EnumSet<DriverFailureKind> set = EnumSet.noneOf(DriverFailureKind.class);
        Collections.addAll(set, kinds);
        return new DriverException("driver failure " + sqlState, sqlState, 0, null, set);
    }

    @Test
    void aConnectionLostKindIsRetryable() {
        assertNotNull(Sessions.retryableLoss(failure("08006", DriverFailureKind.CONNECTION_LOST)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"08006", "08003", "08001", "08S01"})
    void aClassZeroEightSqlStateWithoutKindIsRetryable(String state) {
        assertNotNull(Sessions.retryableLoss(failure(state)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"57P01", "57P02", "57P03", "57P05"})
    void aServerShutdownSqlStateWithoutKindIsNotRetryable(String state) {
        assertNull(Sessions.retryableLoss(failure(state)));
    }

    @Test
    void aServerShutdownSqlStateWithTheLostKindIsRetryable() {
        assertNotNull(Sessions.retryableLoss(failure("57P01", DriverFailureKind.CONNECTION_LOST)));
    }

    @Test
    void anUnknownCommitOutcomeOnALostFailureIsNotRetryable() {
        assertNull(Sessions.retryableLoss(failure("08006",
                DriverFailureKind.CONNECTION_LOST, DriverFailureKind.COMMIT_OUTCOME_UNKNOWN)));
    }

    @Test
    void sqlState08007IsNotRetryableWithOrWithoutTheLostKind() {
        assertNull(Sessions.retryableLoss(failure("08007", DriverFailureKind.CONNECTION_LOST)));
        assertNull(Sessions.retryableLoss(failure("08007")));
    }

    @Test
    void aLostFailureAsTheCauseOfAWrapperIsRetryable() {
        RuntimeException wrapper = new RuntimeException("wrapped", failure("08006", DriverFailureKind.CONNECTION_LOST));
        assertNotNull(Sessions.retryableLoss(wrapper));
    }

    @Test
    void aLostFailureSuppressedByAnotherFailureIsRetryable() {
        DriverException outer = failure("23505");
        outer.addSuppressed(failure("08006", DriverFailureKind.CONNECTION_LOST));
        assertNotNull(Sessions.retryableLoss(outer));
    }

    @Test
    void failuresThatAreNotConnectionLossAreNotRetryable() {
        assertNull(Sessions.retryableLoss(failure("23505")));
        assertNull(Sessions.retryableLoss(failure("40001")));
        assertNull(Sessions.retryableLoss(new IllegalStateException("plain")));
    }

    @ParameterizedTest
    @CsvSource({"57014,CANCELLED", "55P03,CONCURRENCY"})
    void aCancelledStatementOrAnUnavailableLockIsNotRetryable(String state, DriverFailureKind kind) {
        assertNull(Sessions.retryableLoss(failure(state)));
        assertNull(Sessions.retryableLoss(failure(state, kind)));
    }

    @Test
    void failuresSuppressingEachOtherWithoutLossTerminateAsNotRetryable() {
        DriverException a = failure("23505");
        DriverException b = failure("40001");
        a.addSuppressed(b);
        b.addSuppressed(a);
        assertNull(Sessions.retryableLoss(a));
    }

    @Test
    void aLostCauseWithASuppressed08007FailureIsNotRetryable() {
        RuntimeException wrapper = new RuntimeException("wrapped", failure("08006", DriverFailureKind.CONNECTION_LOST));
        wrapper.addSuppressed(failure("08007"));
        assertNull(Sessions.retryableLoss(wrapper));
    }
}
