// --- about start ---
// desc: Tests the names Diwan gives SQLite result codes, exact and with the primary fallback.
// --- about end ---
package org.aristonis.diwan.database.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class SqliteCodeNamesTest {

    @Test
    void extendedCodeFallsBackToPrimaryName() {
        assertEquals(Optional.of("SQLITE_BUSY"), SqliteCodeNames.codeName(517));
        assertEquals(Optional.of("SQLITE_CONSTRAINT_UNIQUE"), SqliteCodeNames.codeName(2067));
        assertFalse(SqliteCodeNames.codeName(999999).isPresent());
        assertTrue(SqliteCodeNames.codeName(19).isPresent());
    }

    @Test
    void theNewlyClassifiedCodesHaveNames() {
        assertEquals(Optional.of("SQLITE_NOMEM"), SqliteCodeNames.codeName(SqliteResultCodes.NOMEM));
        assertEquals(Optional.of("SQLITE_READONLY"), SqliteCodeNames.codeName(SqliteResultCodes.READONLY));
        assertEquals(Optional.of("SQLITE_FULL"), SqliteCodeNames.codeName(SqliteResultCodes.FULL));
        assertEquals(Optional.of("SQLITE_TOOBIG"), SqliteCodeNames.codeName(SqliteResultCodes.TOOBIG));
        assertEquals(Optional.of("SQLITE_MISMATCH"), SqliteCodeNames.codeName(SqliteResultCodes.MISMATCH));
    }

    @Test
    void extendedReadOnlyCodesFallBackToThePrimaryName() {
        assertEquals(Optional.of("SQLITE_READONLY"), SqliteCodeNames.codeName(1032));
        assertEquals(Optional.of("SQLITE_READONLY"), SqliteCodeNames.codeName(264));
    }

    @Test
    void checkAndNotNullCodesHaveNames() {
        assertEquals(Optional.of("SQLITE_CONSTRAINT_CHECK"), SqliteCodeNames.codeName(275));
        assertEquals(Optional.of("SQLITE_CONSTRAINT_NOTNULL"), SqliteCodeNames.codeName(1299));
    }

    @Test
    void exactNameDoesNotFallBackToThePrimaryCode() {
        assertEquals("SQLITE_BUSY", SqliteCodeNames.exactName(SqliteResultCodes.BUSY));
        assertEquals("SQLITE_CONSTRAINT_UNIQUE", SqliteCodeNames.exactName(2067));
        assertNull(SqliteCodeNames.exactName(517));
        assertNull(SqliteCodeNames.exactName(999999));
    }
}
