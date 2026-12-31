// --- about start ---
// desc: Android's corruption exception class and result codes give the corruption kind.
// --- about end ---
package org.aristonis.diwan.database.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.database.sqlite.SQLiteConstraintException;
import android.database.sqlite.SQLiteDatabaseCorruptException;
import android.database.sqlite.SQLiteException;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** A corruption failure is recognised by its exception class first and its result code second, never by text. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class CorruptionAndroidFailuresTest {

    private static boolean isCorruption(DriverException failure) {
        return failure.kinds().contains(DriverFailureKind.CORRUPTION);
    }

    @Test
    public void theCorruptExceptionClassGivesTheKindAndTheCode() {
        DriverException failure = AndroidSqliteFailures.translate(
                new SQLiteDatabaseCorruptException("database disk image is malformed (code 11)"));

        assertTrue(isCorruption(failure));
        assertEquals("DWN-STO-0002", failure.error().code());
    }

    @Test
    public void theClassWinsEvenWithoutAParsedCode() {
        assertTrue(isCorruption(AndroidSqliteFailures.translate(new SQLiteDatabaseCorruptException("no code"))));
        assertTrue(isCorruption(AndroidSqliteFailures.translate(
                new SQLiteDatabaseCorruptException("file is not a database (code 26)"))));
    }

    @Test
    public void aPlainExceptionWithACorruptionCodeGivesTheKind() {
        for (String text : new String[] {"failed (code 11)", "failed (code 26)", "failed (code 267)",
                "failed (code 523 SQLITE_CORRUPT_SEQUENCE)", "failed (code 779)"}) {
            DriverException failure = AndroidSqliteFailures.translate(new SQLiteException(text));

            assertTrue(text, isCorruption(failure));
            assertEquals("DWN-STO-0002", failure.error().code());
        }
    }

    @Test
    public void otherCodesGiveNoCorruptionKind() {
        for (String text : new String[] {"failed (code 10)", "failed (code 12)", "failed (code 8202)",
                "failed (code 8458)", "failed (code 5)", "failed"}) {
            assertFalse(text, isCorruption(AndroidSqliteFailures.translate(new SQLiteException(text))));
        }
        assertFalse(isCorruption(AndroidSqliteFailures.translate(
                new SQLiteConstraintException("UNIQUE constraint failed (code 2067)"))));
    }

    @Test
    public void messageTextAloneGivesNoKind() {
        assertFalse(isCorruption(AndroidSqliteFailures.translate(
                new SQLiteException("database disk image is malformed"))));
        assertFalse(isCorruption(AndroidSqliteFailures.translate(new SQLiteException("file is not a database"))));
    }
}
