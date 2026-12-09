// --- about start ---
// desc: Tests the factory errors: code, kind, context and message of each error.
// --- about end ---
package org.aristonis.diwan.database.eloquent.factory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.contracts.error.ErrorKind;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.Test;

class FactoryErrorsTest {

    private static void assertError(DiwanDatabaseException e, DiwanDatabaseErrorCode code, ErrorKind kind,
            Map<String, Object> context, String text) {
        assertEquals(code, e.errorCode());
        assertEquals(kind, e.errorCode().kind());
        assertEquals(context, e.context());
        assertEquals("diwan.database." + code.name() + ": " + text, e.getMessage());
    }

    private static Map<String, Object> context(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((String) pairs[i], pairs[i + 1]);
        }
        return map;
    }

    @Test
    void factorySaveFailedCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = FactoryErrors.factorySaveFailed("text", "modelValue");

        assertError(e, DiwanDatabaseErrorCode.FACTORY_SAVE_FAILED, ErrorKind.DATA,
                context("model", "modelValue"), "text");
        assertNull(e.getCause());
    }

    @Test
    void relationTypeMismatchCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = FactoryErrors.relationTypeMismatch("text", "modelValue", "relationValue");

        assertError(e, DiwanDatabaseErrorCode.RELATION_TYPE_MISMATCH, ErrorKind.USAGE,
                context("model", "modelValue", "relation", "relationValue"), "text");
        assertNull(e.getCause());
    }

    @Test
    void rawCannotCreateRelatedCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = FactoryErrors.rawCannotCreateRelated("text");

        assertError(e, DiwanDatabaseErrorCode.RAW_CANNOT_CREATE_RELATED, ErrorKind.USAGE, context(), "text");
        assertNull(e.getCause());
    }

    @Test
    void invalidFactoryAttributeCarriesCodeKindContextAndMessage() {
        IllegalStateException cause = new IllegalStateException("root");
        DiwanDatabaseException e = FactoryErrors.invalidFactoryAttribute("text", "modelValue", "attributeValue", cause);

        assertError(e, DiwanDatabaseErrorCode.INVALID_FACTORY_ATTRIBUTE, ErrorKind.USAGE,
                context("model", "modelValue", "attribute", "attributeValue"), "text");
        assertEquals(cause, e.getCause());
    }

    @Test
    void factoryRecursionLimitCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = FactoryErrors.factoryRecursionLimit("text", 3);

        assertError(e, DiwanDatabaseErrorCode.FACTORY_RECURSION_LIMIT, ErrorKind.USAGE, context("limit", 3), "text");
        assertNull(e.getCause());
    }

    @Test
    void emptyFactoryInputCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = FactoryErrors.emptyFactoryInput("text");

        assertError(e, DiwanDatabaseErrorCode.EMPTY_FACTORY_INPUT, ErrorKind.USAGE, context(), "text");
        assertNull(e.getCause());
    }

    @Test
    void sequenceTooLargeCarriesCodeKindContextAndMessage() {
        IllegalStateException cause = new IllegalStateException("root");
        DiwanDatabaseException e = FactoryErrors.sequenceTooLarge("text", cause);

        assertError(e, DiwanDatabaseErrorCode.SEQUENCE_TOO_LARGE, ErrorKind.USAGE, context(), "text");
        assertEquals(cause, e.getCause());
    }
}
