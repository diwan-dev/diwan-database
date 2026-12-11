// --- about start ---
// desc: Tests the error code enum's naming, uniqueness, kinds and context keys.
// --- about end ---
package org.aristonis.diwan.database.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import org.aristonis.diwan.contracts.error.ErrorKind;
import org.junit.jupiter.api.Test;

class DiwanDatabaseErrorCodeTest {

    private static final int CODE_COUNT = 269;

    @Test
    void codeIsNamespaceDotName() {
        for (DiwanDatabaseErrorCode code : DiwanDatabaseErrorCode.values()) {
            assertEquals("diwan.database", code.namespace());
            assertEquals(code.name(), code.caseName());
            assertEquals("diwan.database." + code.name(), code.code());
        }
        assertEquals(CODE_COUNT, DiwanDatabaseErrorCode.values().length);
    }

    @Test
    void noTwoConstantsShareACode() {
        Set<String> codes = new HashSet<>();
        for (DiwanDatabaseErrorCode code : DiwanDatabaseErrorCode.values()) {
            assertTrue(codes.add(code.code()), code.code());
        }
    }

    @Test
    void kindsMatchTheTable() {
        assertEquals(ErrorKind.CONFIG, DiwanDatabaseErrorCode.INVALID_CONFIG.kind());
        assertEquals(ErrorKind.ENVIRONMENT, DiwanDatabaseErrorCode.MIGRATION_FAILED.kind());
        assertEquals(ErrorKind.DATA, DiwanDatabaseErrorCode.MODEL_NOT_FOUND.kind());
        assertEquals(ErrorKind.USAGE, DiwanDatabaseErrorCode.CAST_FAILED.kind());
        assertEquals(ErrorKind.DATA, DiwanDatabaseErrorCode.CAST_DATA_UNREADABLE.kind());
    }

    @Test
    void contextKeysKeepTheDeclaredOrder() {
        assertEquals(
                Arrays.asList("migration", "direction", "phase"),
                new ArrayList<>(DiwanDatabaseErrorCode.MIGRATION_FAILED.contextKeys()));
        assertEquals(
                Arrays.asList("table", "referencedTable", "rowCount"),
                new ArrayList<>(DiwanDatabaseErrorCode.FOREIGN_KEY_CHECK_FAILED.contextKeys()));
        assertEquals(
                Collections.singletonList("model"),
                new ArrayList<>(DiwanDatabaseErrorCode.INVALID_RELATION.contextKeys()));
        assertTrue(DiwanDatabaseErrorCode.CAST_DATA_UNREADABLE.contextKeys().contains("cast"));
    }

    @Test
    void contextKeysCannotBeModified() {
        Set<String> keys = DiwanDatabaseErrorCode.MODEL_NOT_FOUND.contextKeys();

        assertThrows(UnsupportedOperationException.class, () -> keys.add("extra"));
    }
}
