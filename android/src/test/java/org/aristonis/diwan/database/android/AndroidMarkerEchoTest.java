// --- about start ---
// desc: Android message text echoing a marker or a code does not override the result code.
// --- about end ---
package org.aristonis.diwan.database.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.database.sqlite.SQLiteConstraintException;
import android.database.sqlite.SQLiteException;
import java.util.Arrays;
import java.util.EnumSet;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class AndroidMarkerEchoTest {

    private static DriverException constraint(String text) {
        return AndroidSqliteFailures.translate(new SQLiteConstraintException(text));
    }

    @Test
    public void aCheckNamedLikeAUniqueFailureGivesCheckOnly() {
        DriverException error = constraint(
                "CHECK constraint failed: UNIQUE constraint failed: t.a (code 275 SQLITE_CONSTRAINT_CHECK)");

        assertEquals(EnumSet.of(DriverFailureKind.CHECK_VIOLATION), error.kinds());
        assertEquals("UNIQUE constraint failed: t.a", error.error().key().orElseThrow());
        assertEquals(275, error.vendorCode());
    }

    @Test
    public void aColumnNamedLikeACodeIsNotReadAsTheCode() {
        DriverException error = constraint(
                "UNIQUE constraint failed: t.(code 5 (code 2067 SQLITE_CONSTRAINT_UNIQUE)");

        assertEquals(EnumSet.of(DriverFailureKind.UNIQUE_VIOLATION), error.kinds());
        assertEquals(2067, error.vendorCode());
    }

    @Test
    public void aCodeInTheMiddleOfTheTextIsNotParsed() {
        DriverException error = AndroidSqliteFailures.translate(new SQLiteException("busy (code 5) then more text"));

        assertEquals(0, error.vendorCode());
        assertFalse(error.kinds().contains(DriverFailureKind.LOCK_WAIT_TIMEOUT));
        assertEquals(5, AndroidSqliteFailures.translate(new SQLiteException("busy (code 5): x (code 6) more")).vendorCode());
    }

    @Test
    public void aCodeFollowedByNativeDetailIsParsed() {
        DriverException busy = AndroidSqliteFailures.translate(new SQLiteException(
                "database is locked (code 5 SQLITE_BUSY): , while compiling: UPDATE t SET a = 1"));
        DriverException readOnly = AndroidSqliteFailures.translate(new SQLiteException(
                "attempt to write a readonly database (code 8 SQLITE_READONLY): , while compiling: INSERT INTO t VALUES (1)"));
        DriverException unique = constraint("UNIQUE constraint failed: t.a (code 2067 SQLITE_CONSTRAINT_UNIQUE): "
                + ", while compiling: INSERT INTO t VALUES ('(code 5)')");

        assertEquals(EnumSet.of(DriverFailureKind.LOCK_WAIT_TIMEOUT, DriverFailureKind.CONCURRENCY), busy.kinds());
        assertEquals(EnumSet.of(DriverFailureKind.READ_ONLY), readOnly.kinds());
        assertEquals(EnumSet.of(DriverFailureKind.UNIQUE_VIOLATION), unique.kinds());
        assertEquals(2067, unique.vendorCode());
    }

    @Test
    public void aNoCodeCheckEchoingUniqueGivesCheckOnly() {
        DriverException error = constraint("CHECK constraint failed: UNIQUE constraint failed");

        assertEquals(EnumSet.of(DriverFailureKind.CHECK_VIOLATION), error.kinds());
    }

    @Test
    public void aParsedCodeDecidesTheConstraintKindAlone() {
        DriverException notNull = constraint(
                "NOT NULL constraint failed: UNIQUE constraint failed (code 1299 SQLITE_CONSTRAINT_NOTNULL)");
        DriverException foreign = constraint(
                "FOREIGN KEY constraint failed CHECK constraint failed: x (code 787 SQLITE_CONSTRAINT_FOREIGNKEY)");
        DriverException other = constraint("UNIQUE constraint failed: t.a (code 1 SQLITE_ERROR)");

        assertEquals(EnumSet.of(DriverFailureKind.NOT_NULL_VIOLATION), notNull.kinds());
        assertEquals(EnumSet.of(DriverFailureKind.FOREIGN_KEY_VIOLATION), foreign.kinds());
        assertFalse(foreign.error().key().isPresent());
        assertTrue(other.kinds().isEmpty());
        assertTrue(other.error().columns().isEmpty());
    }

    @Test
    public void normalMessagesKeepTheirKindsAndDetails() {
        DriverException unique = constraint("UNIQUE constraint failed: u.email (code 2067 SQLITE_CONSTRAINT_UNIQUE)");
        DriverException primaryOnly = constraint("UNIQUE constraint failed: u.email (code 19)");
        DriverException noCode = constraint("NOT NULL constraint failed: t.a");
        DriverException oldCheck = constraint("CHECK constraint failed: positive (code 275)");

        assertEquals(EnumSet.of(DriverFailureKind.UNIQUE_VIOLATION), unique.kinds());
        assertEquals(Arrays.asList("email"), unique.error().columns());
        assertEquals(EnumSet.of(DriverFailureKind.UNIQUE_VIOLATION), primaryOnly.kinds());
        assertEquals(EnumSet.of(DriverFailureKind.NOT_NULL_VIOLATION), noCode.kinds());
        assertEquals(Arrays.asList("a"), noCode.error().columns());
        assertEquals("positive", oldCheck.error().key().orElseThrow());
    }
}
