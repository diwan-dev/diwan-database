// --- about start ---
// desc: Tests the model error factories: code, kind, context and message of each error.
// --- about end ---
package org.aristonis.diwan.database.eloquent.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.contracts.error.ErrorKind;
import org.aristonis.diwan.database.eloquent.exception.internal.ModelErrors;
import org.aristonis.diwan.contracts.error.ErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.Test;

class ModelErrorsFactoryTest {

    private static void assertError(DiwanDatabaseException e, ErrorCode code, ErrorKind kind,
            Map<String, Object> context, String text) {
        assertEquals(code, e.errorCode());
        assertEquals(kind, e.errorCode().kind());
        assertEquals(context, e.context());
        assertEquals(code.code() + ": " + text, e.getMessage());
    }

    private static Map<String, Object> context(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((String) pairs[i], pairs[i + 1]);
        }
        return map;
    }

    @Test
    void invalidCompositeKeyCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = ModelErrors.invalidCompositeKey("text");

        assertError(e, EloquentErrorCode.INVALID_COMPOSITE_KEY, ErrorKind.USAGE, context(), "text");
        assertNull(e.getCause());
    }

    @Test
    void modelHasCompositeKeyCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = ModelErrors.modelHasCompositeKey("text", "modelValue");

        assertError(e, EloquentErrorCode.MODEL_HAS_COMPOSITE_KEY, ErrorKind.USAGE,
                context("model", "modelValue"), "text");
        assertNull(e.getCause());
    }

    @Test
    void relationUsesCompositeKeyCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = ModelErrors.relationUsesCompositeKey("text", "modelValue", "relationValue");

        assertError(e, EloquentErrorCode.RELATION_USES_COMPOSITE_KEY, ErrorKind.USAGE,
                context("model", "modelValue", "relation", "relationValue"), "text");
        assertNull(e.getCause());
    }

    @Test
    void compositeKeyValueMissingCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = ModelErrors.compositeKeyValueMissing("text", "modelValue");

        assertError(e, EloquentErrorCode.COMPOSITE_KEY_VALUE_MISSING, ErrorKind.USAGE,
                context("model", "modelValue"), "text");
        assertNull(e.getCause());
    }

    @Test
    void keyShapeMismatchCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = ModelErrors.keyShapeMismatch("text", "modelValue");

        assertError(e, EloquentErrorCode.KEY_SHAPE_MISMATCH, ErrorKind.USAGE,
                context("model", "modelValue"), "text");
        assertNull(e.getCause());
    }

    @Test
    void invalidKeyDeclarationCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = ModelErrors.invalidKeyDeclaration("text", "modelValue");

        assertError(e, EloquentErrorCode.INVALID_KEY_DECLARATION, ErrorKind.USAGE,
                context("model", "modelValue"), "text");
        assertNull(e.getCause());
    }

    @Test
    void queryBindingLimitExceededCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = ModelErrors.queryBindingLimitExceeded("text");

        assertError(e, EloquentErrorCode.QUERY_BINDING_LIMIT_EXCEEDED, ErrorKind.DATA, context(), "text");
        assertNull(e.getCause());
    }

    @Test
    void limitSpansQueriesCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = ModelErrors.limitSpansQueries("text", 3);

        assertError(e, EloquentErrorCode.LIMIT_SPANS_QUERIES, ErrorKind.USAGE, context("count", 3), "text");
        assertNull(e.getCause());
    }

    @Test
    void singleKeyRequiredCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = ModelErrors.singleKeyRequired("text");

        assertError(e, EloquentErrorCode.SINGLE_KEY_REQUIRED, ErrorKind.USAGE, context(), "text");
        assertNull(e.getCause());
    }

    @Test
    void modelFactoryMismatchCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = ModelErrors.modelFactoryMismatch("text", "modelValue");

        assertError(e, EloquentErrorCode.MODEL_FACTORY_MISMATCH, ErrorKind.USAGE,
                context("model", "modelValue"), "text");
        assertNull(e.getCause());
    }

    @Test
    void softDeletesNotEnabledCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = ModelErrors.softDeletesNotEnabled("text", "modelValue");

        assertError(e, EloquentErrorCode.SOFT_DELETES_NOT_ENABLED, ErrorKind.USAGE,
                context("model", "modelValue"), "text");
        assertNull(e.getCause());
    }

    @Test
    void invalidSoftDeleteColumnCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = ModelErrors.invalidSoftDeleteColumn("text", "modelValue");

        assertError(e, EloquentErrorCode.INVALID_SOFT_DELETE_COLUMN, ErrorKind.USAGE,
                context("model", "modelValue"), "text");
        assertNull(e.getCause());
    }

    @Test
    void invalidGlobalScopeCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = ModelErrors.invalidGlobalScope("text");

        assertError(e, EloquentErrorCode.INVALID_GLOBAL_SCOPE, ErrorKind.USAGE, context(), "text");
        assertNull(e.getCause());
    }

    @Test
    void invariantBrokenCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = ModelErrors.invariantBroken("text");

        assertError(e, EloquentErrorCode.INVARIANT_BROKEN, ErrorKind.INTERNAL, context(), "text");
        assertNull(e.getCause());
    }

    @Test
    void uniqueIdNotEnabledCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = ModelErrors.uniqueIdNotEnabled("text");

        assertError(e, EloquentErrorCode.UNIQUE_ID_NOT_ENABLED, ErrorKind.USAGE, context(), "text");
        assertNull(e.getCause());
    }

    @Test
    void noPrimaryKeyCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = ModelErrors.noPrimaryKey("text", "modelValue");

        assertError(e, EloquentErrorCode.NO_PRIMARY_KEY, ErrorKind.USAGE, context("model", "modelValue"), "text");
        assertNull(e.getCause());
    }

    @Test
    void emptyInsertCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = ModelErrors.emptyInsert("text", "modelValue");

        assertError(e, EloquentErrorCode.EMPTY_INSERT, ErrorKind.USAGE, context("model", "modelValue"), "text");
        assertNull(e.getCause());
    }

    @Test
    void modelNotPersistedCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = ModelErrors.modelNotPersisted("text", "modelValue");

        assertError(e, EloquentErrorCode.MODEL_NOT_PERSISTED, ErrorKind.USAGE,
                context("model", "modelValue"), "text");
        assertNull(e.getCause());
    }

    @Test
    void noConnectionForModelCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = ModelErrors.noConnectionForModel("text", "modelValue");

        assertError(e, EloquentErrorCode.NO_CONNECTION_FOR_MODEL, ErrorKind.CONFIG,
                context("model", "modelValue"), "text");
        assertNull(e.getCause());
    }

    @Test
    void resolverReadOnlyCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = ModelErrors.resolverReadOnly("text");

        assertError(e, EloquentErrorCode.RESOLVER_READ_ONLY, ErrorKind.USAGE, context(), "text");
        assertNull(e.getCause());
    }

    @Test
    void attributeOutOfRangeCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = ModelErrors.attributeOutOfRange("text");

        assertError(e, EloquentErrorCode.ATTRIBUTE_OUT_OF_RANGE, ErrorKind.DATA, context(), "text");
        assertNull(e.getCause());
    }

    @Test
    void afterCommitUnavailableCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = ModelErrors.afterCommitUnavailable("text", "modelValue");

        assertError(e, EloquentErrorCode.AFTER_COMMIT_UNAVAILABLE, ErrorKind.USAGE,
                context("model", "modelValue"), "text");
        assertNull(e.getCause());
    }

    @Test
    void afterCommitEventUnsupportedCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = ModelErrors.afterCommitEventUnsupported("text", "eventValue");

        assertError(e, EloquentErrorCode.AFTER_COMMIT_EVENT_UNSUPPORTED, ErrorKind.USAGE,
                context("event", "eventValue"), "text");
        assertNull(e.getCause());
    }

    @Test
    void relationNotLoadedCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = ModelErrors.relationNotLoaded("text", "modelValue", "relationValue");

        assertError(e, EloquentErrorCode.RELATION_NOT_LOADED, ErrorKind.USAGE,
                context("model", "modelValue", "relation", "relationValue"), "text");
        assertNull(e.getCause());
    }

    @Test
    void invalidRelationValueCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = ModelErrors.invalidRelationValue("text");

        assertError(e, EloquentErrorCode.INVALID_RELATION_VALUE, ErrorKind.USAGE, context(), "text");
        assertNull(e.getCause());
    }

    @Test
    void appendAccessorMissingCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = ModelErrors.appendAccessorMissing("text", "modelValue");

        assertError(e, EloquentErrorCode.APPEND_ACCESSOR_MISSING, ErrorKind.USAGE,
                context("model", "modelValue"), "text");
        assertNull(e.getCause());
    }

    @Test
    void unsupportedKeyTypeCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = ModelErrors.unsupportedKeyType("text", "modelValue");

        assertError(e, EloquentErrorCode.UNSUPPORTED_KEY_TYPE, ErrorKind.USAGE,
                context("model", "modelValue"), "text");
        assertNull(e.getCause());
    }

    @Test
    void cursorEagerLoadUnsupportedCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = ModelErrors.cursorEagerLoadUnsupported("text");

        assertError(e, EloquentErrorCode.CURSOR_EAGER_LOAD_UNSUPPORTED, ErrorKind.USAGE, context(), "text");
        assertNull(e.getCause());
    }

    @Test
    void invalidEagerLoadPathCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = ModelErrors.invalidEagerLoadPath("text");

        assertError(e, EloquentErrorCode.INVALID_EAGER_LOAD_PATH, ErrorKind.USAGE, context(), "text");
        assertNull(e.getCause());
    }

    @Test
    void dateValueNotStorableCarriesCodeKindContextAndMessage() {
        DiwanDatabaseException e = ModelErrors.dateValueNotStorable("text", "java.lang.String", "createdAt");

        assertError(e, EloquentErrorCode.DATE_VALUE_NOT_STORABLE, ErrorKind.USAGE,
                context("model", "java.lang.String", "column", "createdAt"), "text");
        assertNull(e.getCause());
    }
}
