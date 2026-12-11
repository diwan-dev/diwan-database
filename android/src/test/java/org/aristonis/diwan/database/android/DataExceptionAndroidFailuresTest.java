// --- about start ---
// desc: Android SQLite data failures map to DATA_EXCEPTION by exception class and result code.
// --- about end ---
package org.aristonis.diwan.database.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.database.sqlite.SQLiteBlobTooBigException;
import android.database.sqlite.SQLiteDatatypeMismatchException;
import android.database.sqlite.SQLiteException;
import java.util.Optional;
import org.aristonis.diwan.database.driver.DataReason;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class DataExceptionAndroidFailuresTest {

    private static void assertData(DriverException failure, DataReason reason) {
        assertTrue(failure.kinds().contains(DriverFailureKind.DATA_EXCEPTION));
        assertEquals("DWN-DAT-0001", failure.error().code());
        assertEquals(Optional.of(reason), failure.dataReason());
    }

    private static void assertNotData(DriverException failure) {
        assertFalse(failure.kinds().contains(DriverFailureKind.DATA_EXCEPTION));
        assertTrue(failure.dataReason().isEmpty());
    }

    @Test
    public void theBlobTooBigClassIsAValueTooLongWithoutACode() {
        assertData(AndroidSqliteFailures.translate(new SQLiteBlobTooBigException("row too big")),
                DataReason.VALUE_TOO_LONG);
    }

    @Test
    public void theDatatypeMismatchClassIsAnInvalidValueWithoutACode() {
        assertData(AndroidSqliteFailures.translate(new SQLiteDatatypeMismatchException("mismatch")),
                DataReason.INVALID_VALUE);
    }

    @Test
    public void aPlainExceptionIsClassifiedByItsParsedCode() {
        assertData(AndroidSqliteFailures.translate(new SQLiteException("too big (code 18 SQLITE_TOOBIG)")),
                DataReason.VALUE_TOO_LONG);
        assertData(AndroidSqliteFailures.translate(new SQLiteException("mismatch (code 20 SQLITE_MISMATCH)")),
                DataReason.INVALID_VALUE);
    }

    @Test
    public void aMessageWithoutACodeGivesNoKind() {
        assertNotData(AndroidSqliteFailures.translate(new SQLiteException("string or blob too big")));
        assertNotData(AndroidSqliteFailures.translate(new SQLiteException("datatype mismatch")));
        assertNotData(AndroidSqliteFailures.translate(new SQLiteException()));
    }

    @Test
    public void otherCodesGiveNoKind() {
        assertNotData(AndroidSqliteFailures.translate(new SQLiteException("x (code 19)")));
        assertNotData(AndroidSqliteFailures.translate(new SQLiteException("x (code 2067)")));
        assertNotData(AndroidSqliteFailures.translate(new SQLiteException("x (code 0)")));
    }
}
