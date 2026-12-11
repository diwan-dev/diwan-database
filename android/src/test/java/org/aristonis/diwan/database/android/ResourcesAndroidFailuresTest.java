// --- about start ---
// desc: Tests that Android memory and disk-full failures map to the insufficient resources kind.
// --- about end ---
package org.aristonis.diwan.database.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.database.sqlite.SQLiteDatabaseLockedException;
import android.database.sqlite.SQLiteException;
import android.database.sqlite.SQLiteFullException;
import android.database.sqlite.SQLiteOutOfMemoryException;
import org.aristonis.diwan.database.driver.DiwanErrorCodes;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * The exception class decides first; a plain {@code SQLiteException} falls back to the parsed code.
 *
 * <p>There is no live test: disk full and out of memory cannot be triggered cheaply, so synthetic
 * exceptions stand in for the driver.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class ResourcesAndroidFailuresTest {

    private static boolean isResources(RuntimeException failure) {
        return AndroidSqliteFailures.translate(failure).kinds().contains(DriverFailureKind.INSUFFICIENT_RESOURCES);
    }

    @Test
    public void outOfMemoryClassIsResourcesWithoutACode() {
        DriverException failure = AndroidSqliteFailures.translate(new SQLiteOutOfMemoryException("no number"));

        assertTrue(failure.kinds().contains(DriverFailureKind.INSUFFICIENT_RESOURCES));
        assertEquals("DWN-RES-0001", DiwanErrorCodes.codeOf(failure.kinds()));
    }

    @Test
    public void fullClassIsResourcesWithoutACode() {
        DriverException failure = AndroidSqliteFailures.translate(new SQLiteFullException("no number"));

        assertTrue(failure.kinds().contains(DriverFailureKind.INSUFFICIENT_RESOURCES));
        assertEquals("DWN-RES-0001", DiwanErrorCodes.codeOf(failure.kinds()));
    }

    @Test
    public void aPlainExceptionFallsBackToTheParsedCode() {
        assertTrue(isResources(new SQLiteException("error (code 7 SQLITE_NOMEM)")));
        assertTrue(isResources(new SQLiteException("error (code 13 SQLITE_FULL)")));
        assertTrue(isResources(new SQLiteException("error (code 269)")));
    }

    @Test
    public void ioErrNomemStaysOnTheIoSide() {
        assertFalse(isResources(new SQLiteException("error (code 3082 SQLITE_IOERR_NOMEM)")));
    }

    @Test
    public void otherCodesAndMissingNumbersGiveNoKind() {
        assertFalse(isResources(new SQLiteException("error (code 8)")));
        assertFalse(isResources(new SQLiteException("no number at all")));
        assertFalse(isResources(new SQLiteDatabaseLockedException("error (code 5)")));
    }

    @Test
    public void messageWordsAreNotASource() {
        assertFalse(isResources(new SQLiteException("database or disk is full, out of memory")));
    }
}
