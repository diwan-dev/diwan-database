// --- about start ---
// desc: Tests the Eloquent error code enum's naming, uniqueness, kinds and context keys.
// --- about end ---
package org.aristonis.diwan.database.eloquent.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import org.aristonis.diwan.contracts.error.ErrorKind;
import org.junit.jupiter.api.Test;

class EloquentErrorCodeTest {

    private static final int CODE_COUNT = 87;

    @Test
    void codeIsNamespaceDotName() {
        for (EloquentErrorCode code : EloquentErrorCode.values()) {
            assertEquals("diwan.database", code.namespace());
            assertEquals(code.name(), code.caseName());
            assertEquals("diwan.database." + code.name(), code.code());
            assertTrue(code.code().startsWith("diwan.database."));
        }
        assertEquals(CODE_COUNT, EloquentErrorCode.values().length);
    }

    @Test
    void noTwoConstantsShareACode() {
        Set<String> codes = new HashSet<>();
        for (EloquentErrorCode code : EloquentErrorCode.values()) {
            assertTrue(codes.add(code.code()), code.code());
        }
    }

    @Test
    void kindsMatchTheTable() {
        assertEquals(ErrorKind.DATA, EloquentErrorCode.MODEL_NOT_FOUND.kind());
        assertEquals(ErrorKind.USAGE, EloquentErrorCode.CAST_FAILED.kind());
        assertEquals(ErrorKind.DATA, EloquentErrorCode.CAST_DATA_UNREADABLE.kind());
    }

    @Test
    void contextKeysKeepTheDeclaredOrder() {
        assertEquals(
                Collections.singletonList("model"),
                new ArrayList<>(EloquentErrorCode.INVALID_RELATION.contextKeys()));
        assertTrue(EloquentErrorCode.CAST_DATA_UNREADABLE.contextKeys().contains("cast"));
    }

    @Test
    void contextKeysCannotBeModified() {
        Set<String> keys = EloquentErrorCode.MODEL_NOT_FOUND.contextKeys();

        assertThrows(UnsupportedOperationException.class, () -> keys.add("extra"));
    }
}
