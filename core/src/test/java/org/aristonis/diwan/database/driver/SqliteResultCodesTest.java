// --- about start ---
// desc: Tests the SQLite result code constants and the reduction of an extended code to its
//   primary code.
// --- about end ---
package org.aristonis.diwan.database.driver;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SqliteResultCodesTest {

    @Test
    void theConstantsAreTheSqlitePrimaryCodes() {
        assertEquals(3, SqliteResultCodes.PERM);
        assertEquals(5, SqliteResultCodes.BUSY);
        assertEquals(6, SqliteResultCodes.LOCKED);
        assertEquals(7, SqliteResultCodes.NOMEM);
        assertEquals(8, SqliteResultCodes.READONLY);
        assertEquals(10, SqliteResultCodes.IOERR);
        assertEquals(11, SqliteResultCodes.CORRUPT);
        assertEquals(13, SqliteResultCodes.FULL);
        assertEquals(18, SqliteResultCodes.TOOBIG);
        assertEquals(19, SqliteResultCodes.CONSTRAINT);
        assertEquals(20, SqliteResultCodes.MISMATCH);
        assertEquals(23, SqliteResultCodes.AUTH);
        assertEquals(26, SqliteResultCodes.NOTADB);
    }

    @Test
    void busyTimeoutIsTheExtendedBusyCode() {
        assertEquals(773, SqliteResultCodes.BUSY_TIMEOUT);
        assertEquals(SqliteResultCodes.BUSY, SqliteResultCodes.primary(SqliteResultCodes.BUSY_TIMEOUT));
    }

    @Test
    void primaryKeepsTheLowByteOnly() {
        assertEquals(SqliteResultCodes.READONLY, SqliteResultCodes.primary(1032));
        assertEquals(SqliteResultCodes.IOERR, SqliteResultCodes.primary(3082));
        assertEquals(SqliteResultCodes.READONLY, SqliteResultCodes.primary(SqliteResultCodes.READONLY));
        assertEquals(0, SqliteResultCodes.primary(0));
    }
}
