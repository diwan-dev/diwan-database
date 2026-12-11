// --- about start ---
// desc: PostgreSQL 55P03 and SQLite busy codes 5 and 773 report a lock wait timeout.
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.EnumSet;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LockWaitJdbcFailuresTest {

    private static DriverException translate(String state, int code, String product) {
        return JdbcFailures.translate(new SQLException("raw text", state, code), product);
    }

    @Test
    void postgresLockNotAvailableIsALockWaitAndConcurrency() {
        DriverException failure = translate("55P03", 0, "PostgreSQL");

        assertEquals(EnumSet.of(DriverFailureKind.CONCURRENCY, DriverFailureKind.LOCK_WAIT_TIMEOUT), failure.kinds());
        assertEquals("DWN-TXN-0002", failure.error().code());
        assertTrue(failure.getMessage().startsWith("diwan.database.LOCK_WAIT_TIMEOUT: "));
        assertEquals("diwan.database.LOCK_WAIT_TIMEOUT: Database failure (SQL state 55P03, vendor code 0):"
                + " concurrency, lock wait timeout [DWN-TXN-0002 lock wait timeout]", failure.getMessage());
        assertTrue(failure.isConcurrencyFailure());
    }

    @Test
    void sqliteBusyIsALockWaitAndConcurrency() {
        DriverException failure = translate(null, 5, "SQLite");

        assertEquals(EnumSet.of(DriverFailureKind.CONCURRENCY, DriverFailureKind.LOCK_WAIT_TIMEOUT), failure.kinds());
        assertEquals("DWN-TXN-0002", failure.error().code());
        assertEquals("diwan.database.LOCK_WAIT_TIMEOUT: Database failure (SQL state unknown, vendor code 5):"
                + " concurrency, lock wait timeout, SQLITE_BUSY [DWN-TXN-0002 lock wait timeout]",
                failure.getMessage());
    }

    @Test
    void sqliteBusyTimeoutExtendedCodeIsALockWaitAndConcurrency() {
        DriverException failure = translate(null, 773, "SQLite");

        assertEquals(EnumSet.of(DriverFailureKind.CONCURRENCY, DriverFailureKind.LOCK_WAIT_TIMEOUT), failure.kinds());
        assertEquals("DWN-TXN-0002", failure.error().code());
        assertTrue(failure.isConcurrencyFailure());
    }

    @ParameterizedTest
    @ValueSource(ints = {6, 261, 262, 517})
    void otherSqliteBusyAndLockedCodesStayConcurrencyOnly(int code) {
        DriverException failure = translate(null, code, "SQLite");

        assertEquals(EnumSet.of(DriverFailureKind.CONCURRENCY), failure.kinds());
        assertEquals("DWN-TXN-0001", failure.error().code());
        assertTrue(failure.getMessage().startsWith("diwan.database.CONCURRENCY_FAILURE: "));
    }

    @ParameterizedTest
    @ValueSource(strings = {"40001", "40P01"})
    void serializationAndDeadlockStatesStayConcurrencyOnly(String state) {
        DriverException failure = translate(state, 0, "PostgreSQL");

        assertEquals(EnumSet.of(DriverFailureKind.CONCURRENCY), failure.kinds());
        assertEquals("DWN-TXN-0001", failure.error().code());
    }

    @Test
    void aLostConnectionRemovesTheLockWaitAndConcurrencyKinds() {
        SQLException lockWait = new SQLException("lock", "55P03", 0);
        lockWait.setNextException(new SQLException("reset", "08006", 0));

        DriverException failure = JdbcFailures.translate(lockWait, "PostgreSQL");

        assertTrue(failure.kinds().contains(DriverFailureKind.CONNECTION_LOST));
        assertFalse(failure.kinds().contains(DriverFailureKind.LOCK_WAIT_TIMEOUT));
        assertFalse(failure.kinds().contains(DriverFailureKind.CONCURRENCY));
        assertEquals("DWN-CNX-0001", failure.error().code());
    }

    @Test
    void numbersOfOtherFamiliesAreNotLockWaits() {
        assertFalse(translate("40001", 1205, "Microsoft SQL Server").kinds()
                .contains(DriverFailureKind.LOCK_WAIT_TIMEOUT));
        assertFalse(translate("HY000", 1205, "MySQL").kinds().contains(DriverFailureKind.LOCK_WAIT_TIMEOUT));
        assertFalse(translate("HY000", 773, "MySQL").kinds().contains(DriverFailureKind.LOCK_WAIT_TIMEOUT));
        assertFalse(translate("HY000", 5, "PostgreSQL").kinds().contains(DriverFailureKind.LOCK_WAIT_TIMEOUT));
    }

    @Test
    void messageTextIsNotASource() {
        SQLException failure = new SQLException("database is locked, lock timeout", null, 0);

        assertFalse(JdbcFailures.translate(failure, "SQLite").kinds().contains(DriverFailureKind.LOCK_WAIT_TIMEOUT));
    }
}
