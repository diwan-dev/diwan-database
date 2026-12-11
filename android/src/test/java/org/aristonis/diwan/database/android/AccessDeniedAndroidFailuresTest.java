// --- about start ---
// desc: Android's access permission exception class and result codes give the access denied kind.
// --- about end ---
package org.aristonis.diwan.database.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.database.sqlite.SQLiteAccessPermException;
import android.database.sqlite.SQLiteConstraintException;
import android.database.sqlite.SQLiteException;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** An access denied failure is recognised by its exception class first and its result code second, never by text. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class AccessDeniedAndroidFailuresTest {

    private static boolean isDenied(DriverException failure) {
        return failure.kinds().contains(DriverFailureKind.ACCESS_DENIED);
    }

    @Test
    public void theAccessPermExceptionClassGivesTheKindAndTheCode() {
        DriverException failure = AndroidSqliteFailures.translate(
                new SQLiteAccessPermException("unable to open database file (code 3 SQLITE_PERM)"));

        assertTrue(isDenied(failure));
        assertEquals("DWN-ACC-0002", failure.error().code());
    }

    @Test
    public void theClassWinsEvenWithoutAParsedCode() {
        assertTrue(isDenied(AndroidSqliteFailures.translate(new SQLiteAccessPermException("no code"))));
    }

    @Test
    public void aPlainExceptionWithTheAuthCodeGivesTheKindAndTheCode() {
        DriverException failure = AndroidSqliteFailures.translate(
                new SQLiteException("not authorized (code 23 SQLITE_AUTH)"));

        assertTrue(isDenied(failure));
        assertEquals("DWN-ACC-0002", failure.error().code());
    }

    @Test
    public void aPlainExceptionWithThePermCodeGivesTheKind() {
        assertTrue(isDenied(AndroidSqliteFailures.translate(new SQLiteException("failed (code 3)"))));
        assertTrue(isDenied(AndroidSqliteFailures.translate(new SQLiteException("failed (code 279)"))));
    }

    @Test
    public void otherCodesGiveNoKind() {
        assertFalse(isDenied(AndroidSqliteFailures.translate(new SQLiteException("failed (code 5)"))));
        assertFalse(isDenied(AndroidSqliteFailures.translate(new SQLiteException("failed (code 22)"))));
        assertFalse(isDenied(AndroidSqliteFailures.translate(
                new SQLiteConstraintException("UNIQUE constraint failed (code 2067)"))));
    }

    @Test
    public void messageTextAloneGivesNoKind() {
        assertFalse(isDenied(AndroidSqliteFailures.translate(new SQLiteException("not authorized"))));
        assertFalse(isDenied(AndroidSqliteFailures.translate(new SQLiteException("access permission denied"))));
    }
}
