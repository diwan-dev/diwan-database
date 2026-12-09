// --- about start ---
// desc: Tests the error codes that cast failures carry for bad stored and input values.
// --- about end ---
package org.aristonis.diwan.database.eloquent.casts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.database.eloquent.exception.InvalidCastException;
import org.aristonis.diwan.database.eloquent.exception.JsonException;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.junit.jupiter.api.Test;

class CastErrorCodesTest {

    private static final Map<String, Object> NO_ATTRIBUTES = Collections.emptyMap();
    private static final String KEY = "field";
    private static final Object NOT_A_VALUE = new Object();

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static InvalidCastException readFails(Cast<?> cast, Object stored) {
        return assertThrows(InvalidCastException.class,
                () -> ((Cast) cast).get(null, KEY, stored, NO_ATTRIBUTES));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static InvalidCastException writeFails(Cast<?> cast, Object value) {
        return assertThrows(InvalidCastException.class,
                () -> ((Cast) cast).set(null, KEY, value, NO_ATTRIBUTES));
    }

    private static void assertUnreadable(InvalidCastException e, String castName) {
        assertEquals(DiwanDatabaseErrorCode.CAST_DATA_UNREADABLE, e.errorCode());
        assertContext(e, castName);
    }

    private static void assertFailed(InvalidCastException e, String castName) {
        assertEquals(DiwanDatabaseErrorCode.CAST_FAILED, e.errorCode());
        assertContext(e, castName);
    }

    private static void assertContext(InvalidCastException e, String castName) {
        Map<String, Object> expected = new LinkedHashMap<>();
        expected.put("key", KEY);
        expected.put("cast", castName);
        assertEquals(expected, e.context());
    }

    @Test
    void binaryBadStoredValueIsUnreadableAndBadInputFails() {
        Cast<?> cast = Casts.binaryUuid();

        assertUnreadable(readFails(cast, new byte[3]), "binary");
        assertFailed(writeFails(cast, "not a uuid"), "binary");
    }

    @Test
    void jsonShapeBadStoredValueIsUnreadableAndBadInputFails() {
        assertUnreadable(readFails(Casts.collection(), "{\"a\":1}"), "collection");
        assertFailed(writeFails(Casts.collection(), "text"), "collection");
    }

    @Test
    void decimalBadStoredValueIsUnreadableAndBadInputFails() {
        Cast<?> cast = Casts.decimal(2);

        assertUnreadable(readFails(cast, NOT_A_VALUE), "decimal:2");
        assertFailed(writeFails(cast, NOT_A_VALUE), "decimal:2");
    }

    @Test
    void strictDecimalBadStoredValueIsUnreadableAndBadInputFails() {
        Cast<?> cast = Casts.decimal(12, 2);

        assertUnreadable(readFails(cast, "10.555"), "decimal:12,2");
        assertFailed(writeFails(cast, "10.555"), "decimal:12,2");
    }

    @Test
    void integerBadStoredValueIsUnreadableAndBadInputFails() {
        Cast<?> cast = Casts.integer();

        assertUnreadable(readFails(cast, NOT_A_VALUE), "int");
        assertFailed(writeFails(cast, NOT_A_VALUE), "int");
    }

    @Test
    void booleanBadStoredValueIsUnreadableAndBadInputFails() {
        Cast<?> cast = Casts.bool();

        assertUnreadable(readFails(cast, NOT_A_VALUE), "bool");
        assertFailed(writeFails(cast, NOT_A_VALUE), "bool");
    }

    @Test
    void invalidCastExceptionRejectsForeignCode() {
        assertThrows(IllegalArgumentException.class, () -> new InvalidCastException(
                DiwanDatabaseErrorCode.JSON_DECODE_FAILED, null, KEY, "int"));
        assertThrows(IllegalArgumentException.class, () -> new InvalidCastException(
                DiwanDatabaseErrorCode.JSON_DECODE_FAILED, null, KEY, "int", "reason", null));
    }

    @Test
    void jsonExceptionRejectsForeignCode() {
        assertThrows(IllegalArgumentException.class, () -> new JsonException(
                DiwanDatabaseErrorCode.CAST_FAILED, "message"));
    }
}
