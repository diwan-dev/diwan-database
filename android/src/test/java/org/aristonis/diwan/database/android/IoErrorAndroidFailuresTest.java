// --- about start ---
// desc: Tests that Android disk I/O failures map to the I/O error kind.
// --- about end ---
package org.aristonis.diwan.database.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.database.sqlite.SQLiteDatabaseLockedException;
import android.database.sqlite.SQLiteDiskIOException;
import android.database.sqlite.SQLiteException;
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
 * <p>There is no live test: a failing disk cannot be triggered cheaply, so synthetic exceptions stand
 * in for the driver.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class IoErrorAndroidFailuresTest {

    private static boolean isIoError(RuntimeException failure) {
        return AndroidSqliteFailures.translate(failure).kinds().contains(DriverFailureKind.IO_ERROR);
    }

    @Test
    public void diskIoClassIsAnIoErrorWithoutACode() {
        DriverException failure = AndroidSqliteFailures.translate(new SQLiteDiskIOException("no number"));

        assertTrue(failure.kinds().contains(DriverFailureKind.IO_ERROR));
        assertEquals("DWN-STO-0001", DiwanErrorCodes.codeOf(failure.kinds()));
    }

    @Test
    public void aPlainExceptionFallsBackToTheParsedCode() {
        assertTrue(isIoError(new SQLiteException("error (code 10 SQLITE_IOERR)")));
        assertTrue(isIoError(new SQLiteException("error (code 266)")));
        assertTrue(isIoError(new SQLiteException("error (code 778)")));
        assertTrue(isIoError(new SQLiteException("error (code 3082 SQLITE_IOERR_NOMEM)")));
        assertTrue(isIoError(new SQLiteException("error (code 8202)")));
        assertTrue(isIoError(new SQLiteException("error (code 8458)")));
    }

    @Test
    public void otherCodesAndMissingNumbersGiveNoKind() {
        assertFalse(isIoError(new SQLiteException("error (code 11)")));
        assertFalse(isIoError(new SQLiteException("error (code 13)")));
        assertFalse(isIoError(new SQLiteException("no number at all")));
        assertFalse(isIoError(new SQLiteDatabaseLockedException("error (code 5)")));
    }

    @Test
    public void messageWordsAreNotASource() {
        assertFalse(isIoError(new SQLiteException("disk I/O error")));
    }
}
