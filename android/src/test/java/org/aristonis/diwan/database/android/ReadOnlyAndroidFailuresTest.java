// --- about start ---
// desc: Android's read-only exception class and result code give the read-only kind.
// --- about end ---
package org.aristonis.diwan.database.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.database.sqlite.SQLiteConstraintException;
import android.database.sqlite.SQLiteException;
import android.database.sqlite.SQLiteReadOnlyDatabaseException;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** A read-only failure is recognised by its exception class first and its result code second, never by text. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class ReadOnlyAndroidFailuresTest {

    private static boolean isReadOnly(DriverException failure) {
        return failure.kinds().contains(DriverFailureKind.READ_ONLY);
    }

    @Test
    public void theReadOnlyExceptionClassGivesTheKindAndTheCode() {
        DriverException failure = AndroidSqliteFailures.translate(
                new SQLiteReadOnlyDatabaseException("attempt to write a readonly database (code 8)"));

        assertTrue(isReadOnly(failure));
        assertEquals("DWN-ACC-0001", failure.error().code());
    }

    @Test
    public void theClassWinsEvenWithoutAParsedCode() {
        assertTrue(isReadOnly(AndroidSqliteFailures.translate(new SQLiteReadOnlyDatabaseException("no code"))));
    }

    @Test
    public void aPlainExceptionWithTheReadOnlyCodeGivesTheKind() {
        assertTrue(isReadOnly(AndroidSqliteFailures.translate(new SQLiteException("failed (code 8)"))));
        assertTrue(isReadOnly(AndroidSqliteFailures.translate(
                new SQLiteException("failed (code 1032 SQLITE_READONLY_DBMOVED)"))));
        assertTrue(isReadOnly(AndroidSqliteFailures.translate(new SQLiteException("failed (code 264)"))));
    }

    @Test
    public void otherCodesGiveNoReadOnlyKind() {
        assertFalse(isReadOnly(AndroidSqliteFailures.translate(new SQLiteException("failed (code 5)"))));
        assertFalse(isReadOnly(AndroidSqliteFailures.translate(new SQLiteException("failed (code 1033)"))));
        assertFalse(isReadOnly(AndroidSqliteFailures.translate(
                new SQLiteConstraintException("UNIQUE constraint failed (code 2067)"))));
    }

    @Test
    public void messageTextAloneGivesNoKind() {
        assertFalse(isReadOnly(AndroidSqliteFailures.translate(
                new SQLiteException("attempt to write a readonly database"))));
    }
}
