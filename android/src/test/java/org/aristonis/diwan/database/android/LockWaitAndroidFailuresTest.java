// --- about start ---
// desc: Android busy failures report a lock wait timeout by code first, by class without a code.
// --- about end ---
package org.aristonis.diwan.database.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.database.sqlite.SQLiteDatabaseLockedException;
import android.database.sqlite.SQLiteException;
import android.database.sqlite.SQLiteTableLockedException;
import java.util.EnumSet;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class LockWaitAndroidFailuresTest {

    private static final EnumSet<DriverFailureKind> BOTH =
            EnumSet.of(DriverFailureKind.CONCURRENCY, DriverFailureKind.LOCK_WAIT_TIMEOUT);
    private static final EnumSet<DriverFailureKind> CONCURRENCY_ONLY = EnumSet.of(DriverFailureKind.CONCURRENCY);

    private static DriverException translate(RuntimeException failure) {
        return AndroidSqliteFailures.translate(failure);
    }

    @Test
    public void theLockedClassWithoutACodeIsALockWait() {
        DriverException failure = translate(new SQLiteDatabaseLockedException("database is locked"));

        assertEquals(BOTH, failure.kinds());
        assertEquals("DWN-TXN-0002", failure.error().code());
    }

    @Test
    public void theLockedClassWithCodeFiveIsALockWait() {
        DriverException failure = translate(
                new SQLiteDatabaseLockedException("database is locked (code 5 SQLITE_BUSY)"));

        assertEquals(BOTH, failure.kinds());
        assertTrue(failure.getMessage().startsWith("diwan.database.LOCK_WAIT_TIMEOUT: "));
    }

    @Test
    public void theLockedClassWithCode773IsALockWait() {
        assertEquals(BOTH, translate(new SQLiteDatabaseLockedException("busy (code 773)")).kinds());
    }

    @Test
    public void theLockedClassWithCodeSixStaysConcurrencyOnly() {
        DriverException failure = translate(
                new SQLiteDatabaseLockedException("database table is locked (code 6 SQLITE_LOCKED)"));

        assertEquals(CONCURRENCY_ONLY, failure.kinds());
        assertEquals("DWN-TXN-0001", failure.error().code());
    }

    @Test
    public void theLockedClassWithCode261StaysConcurrencyOnly() {
        DriverException failure = translate(new SQLiteDatabaseLockedException("busy (code 261)"));

        assertEquals(CONCURRENCY_ONLY, failure.kinds());
    }

    @Test
    public void plainExceptionsAreReadByTheParsedCode() {
        assertEquals(BOTH, translate(new SQLiteException("busy (code 5)")).kinds());
        assertEquals(BOTH, translate(new SQLiteException("busy (code 773)")).kinds());
        assertEquals(CONCURRENCY_ONLY, translate(new SQLiteException("locked (code 6)")).kinds());
        assertEquals(CONCURRENCY_ONLY, translate(new SQLiteException("busy (code 517)")).kinds());
        assertEquals(CONCURRENCY_ONLY, translate(new SQLiteException("locked (code 262)")).kinds());
    }

    @Test
    public void messageTextWithoutACodeIsNotASource() {
        assertTrue(translate(new SQLiteException("database is locked")).kinds().isEmpty());
    }

    @Test
    public void theTableLockedClassKeepsItsExistingBehaviour() {
        DriverException failure = translate(new SQLiteTableLockedException("table is locked"));

        assertFalse(failure.kinds().contains(DriverFailureKind.LOCK_WAIT_TIMEOUT));
    }
}
