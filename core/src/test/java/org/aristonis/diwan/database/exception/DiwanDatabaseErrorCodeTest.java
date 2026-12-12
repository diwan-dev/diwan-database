// --- about start ---
// desc: Tests the error code enum's naming, uniqueness, kinds and context keys.
// --- about end ---
package org.aristonis.diwan.database.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.aristonis.diwan.database.migrations.MigrationErrorCode;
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

    private static final int CODE_COUNT = 137;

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
        assertEquals(ErrorKind.ENVIRONMENT, MigrationErrorCode.MIGRATION_FAILED.kind());
        assertEquals(ErrorKind.DATA, DiwanDatabaseErrorCode.FOREIGN_KEY_CHECK_FAILED.kind());
        assertEquals(ErrorKind.USAGE, DiwanDatabaseErrorCode.LISTENER_FAILED.kind());
        assertEquals(ErrorKind.DATA, DiwanDatabaseErrorCode.ROW_VALUE_OUT_OF_RANGE.kind());
    }

    @Test
    void contextKeysKeepTheDeclaredOrder() {
        assertEquals(
                Arrays.asList("migration", "direction", "phase"),
                new ArrayList<>(MigrationErrorCode.MIGRATION_FAILED.contextKeys()));
        assertEquals(
                Arrays.asList("table", "referencedTable", "rowCount"),
                new ArrayList<>(DiwanDatabaseErrorCode.FOREIGN_KEY_CHECK_FAILED.contextKeys()));
        assertEquals(
                Collections.singletonList("table"),
                new ArrayList<>(DiwanDatabaseErrorCode.FOREIGN_KEYS_OFF_REQUIRED.contextKeys()));
        assertTrue(DiwanDatabaseErrorCode.ROW_VALUE_OUT_OF_RANGE.contextKeys().contains("expectedType"));
    }

    @Test
    void contextKeysCannotBeModified() {
        Set<String> keys = DiwanDatabaseErrorCode.FOREIGN_KEY_CHECK_FAILED.contextKeys();

        assertThrows(UnsupportedOperationException.class, () -> keys.add("extra"));
    }
}
