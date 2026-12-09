// --- about start ---
// desc: Tests which context fields and causes the cast exceptions carry.
// --- about end ---
package org.aristonis.diwan.database.eloquent.casts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.contracts.error.ErrorKind;
import org.aristonis.diwan.database.eloquent.exception.internal.CastErrors;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.Test;

class CastErrorsTest {

    private static final Map<String, Object> NO_CONTEXT = Collections.emptyMap();

    private static void assertError(DiwanDatabaseException e, DiwanDatabaseErrorCode code, ErrorKind kind,
            Map<String, Object> context, String message) {
        assertEquals(code, e.errorCode());
        assertEquals(kind, e.errorCode().kind());
        assertEquals(context, e.context());
        assertEquals("diwan.database." + code.name() + ": " + message, e.getMessage());
    }

    @Test
    void invalidCastDefinitionHasNoContext() {
        assertError(CastErrors.invalidCastDefinition("bad spec"),
                DiwanDatabaseErrorCode.INVALID_CAST_DEFINITION, ErrorKind.USAGE, NO_CONTEXT, "bad spec");
    }

    @Test
    void invalidCastDefinitionKeepsItsCause() {
        IllegalArgumentException cause = new IllegalArgumentException("pattern");

        DiwanDatabaseException e = CastErrors.invalidCastDefinition("bad format", cause);

        assertError(e, DiwanDatabaseErrorCode.INVALID_CAST_DEFINITION, ErrorKind.USAGE, NO_CONTEXT, "bad format");
        assertSame(cause, e.getCause());
    }

    @Test
    void castHookMissingCarriesKeyAndCast() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("key", "secret");
        context.put("cast", "encrypted");

        assertError(CastErrors.castHookMissing("no encrypter", "secret", "encrypted"),
                DiwanDatabaseErrorCode.CAST_HOOK_MISSING, ErrorKind.CONFIG, context, "no encrypter");
    }

    @Test
    void castNotResolvedHasNoContext() {
        assertError(CastErrors.castNotResolved("unresolved"),
                DiwanDatabaseErrorCode.CAST_NOT_RESOLVED, ErrorKind.USAGE, NO_CONTEXT, "unresolved");
    }

    @Test
    void invalidBinaryIdHasNoContext() {
        assertError(CastErrors.invalidBinaryId("bad id"),
                DiwanDatabaseErrorCode.INVALID_BINARY_ID, ErrorKind.USAGE, NO_CONTEXT, "bad id");
    }

    @Test
    void valueNotConvertibleHasNoContext() {
        assertError(CastErrors.valueNotConvertible("Not a boolean: a Object"),
                DiwanDatabaseErrorCode.VALUE_NOT_CONVERTIBLE, ErrorKind.DATA, NO_CONTEXT,
                "Not a boolean: a Object");
    }

    @Test
    void valueNotConvertibleKeepsItsCause() {
        ArithmeticException cause = new ArithmeticException("overflow");

        DiwanDatabaseException e = CastErrors.valueNotConvertible("out of range", cause);

        assertError(e, DiwanDatabaseErrorCode.VALUE_NOT_CONVERTIBLE, ErrorKind.DATA, NO_CONTEXT, "out of range");
        assertSame(cause, e.getCause());
    }

    @Test
    void invalidCastColumnsHasNoContext() {
        DiwanDatabaseException e = CastErrors.invalidCastColumns("needs a column");

        assertError(e, DiwanDatabaseErrorCode.INVALID_CAST_COLUMNS, ErrorKind.USAGE, NO_CONTEXT, "needs a column");
        assertNull(e.getCause());
    }
}
