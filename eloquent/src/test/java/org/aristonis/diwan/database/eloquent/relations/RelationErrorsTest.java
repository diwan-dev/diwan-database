// --- about start ---
// desc: Tests that relation failures carry their error codes and context, including invalid ofMany
//   and key errors.
// --- about end ---
package org.aristonis.diwan.database.eloquent.relations;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.contracts.error.ErrorKind;
import org.aristonis.diwan.database.eloquent.exception.internal.RelationErrors;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.Test;

class RelationErrorsTest {

    private static void assertError(
            DiwanDatabaseErrorCode code, ErrorKind kind, Map<String, Object> context, DiwanDatabaseException error) {
        assertEquals(code, error.errorCode());
        assertEquals(kind, error.errorCode().kind());
        assertEquals(context, error.context());
        assertEquals(code.namespace() + "." + code.caseName() + ": the message", error.getMessage());
    }

    private static Map<String, Object> context(String... keysAndValues) {
        Map<String, Object> context = new LinkedHashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            context.put(keysAndValues[i], keysAndValues[i + 1]);
        }
        return context;
    }

    @Test
    void modelKeyMissingCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.modelKeyMissing("the message", "model-value");

        assertError(DiwanDatabaseErrorCode.MODEL_KEY_MISSING, ErrorKind.USAGE, context("model", "model-value"), error);
    }

    @Test
    void modelClassMismatchCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.modelClassMismatch(
                "the message", "expectedModel-value", "actualModel-value");

        assertError(
                DiwanDatabaseErrorCode.MODEL_CLASS_MISMATCH, ErrorKind.USAGE, context("expectedModel", "expectedModel-value", "actualModel", "actualModel-value"), error);
    }

    @Test
    void relationQueryAlreadyBuiltCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.relationQueryAlreadyBuilt("the message", "model-value");

        assertError(
                DiwanDatabaseErrorCode.RELATION_QUERY_ALREADY_BUILT, ErrorKind.USAGE, context("model", "model-value"), error);
    }

    @Test
    void invalidOfmanyAliasCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.invalidOfmanyAlias("the message");

        assertError(
                DiwanDatabaseErrorCode.INVALID_OFMANY_ALIAS, ErrorKind.USAGE, Collections.<String, Object>emptyMap(), error);
    }

    @Test
    void invalidOfmanyColumnsCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.invalidOfmanyColumns("the message");

        assertError(
                DiwanDatabaseErrorCode.INVALID_OFMANY_COLUMNS, ErrorKind.USAGE, Collections.<String, Object>emptyMap(), error);
    }

    @Test
    void invalidOfmanyAggregateCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.invalidOfmanyAggregate("the message");

        assertError(
                DiwanDatabaseErrorCode.INVALID_OFMANY_AGGREGATE, ErrorKind.USAGE, Collections.<String, Object>emptyMap(), error);
    }

    @Test
    void relationKeyListTooShortCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.relationKeyListTooShort("the message");

        assertError(
                DiwanDatabaseErrorCode.RELATION_KEY_LIST_TOO_SHORT, ErrorKind.USAGE, Collections.<String, Object>emptyMap(), error);
    }

    @Test
    void associateKeyExpectedCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.associateKeyExpected("the message");

        assertError(
                DiwanDatabaseErrorCode.ASSOCIATE_KEY_EXPECTED, ErrorKind.USAGE, Collections.<String, Object>emptyMap(), error);
    }

    @Test
    void unsupportedRelationConstraintCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.unsupportedRelationConstraint("the message");

        assertError(
                DiwanDatabaseErrorCode.UNSUPPORTED_RELATION_CONSTRAINT, ErrorKind.USAGE, Collections.<String, Object>emptyMap(), error);
    }

    @Test
    void unknownAggregateFunctionCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.unknownAggregateFunction("the message", "model-value");

        assertError(
                DiwanDatabaseErrorCode.UNKNOWN_AGGREGATE_FUNCTION, ErrorKind.USAGE, context("model", "model-value"), error);
    }

    @Test
    void invalidAggregateColumnCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.invalidAggregateColumn("the message");

        assertError(
                DiwanDatabaseErrorCode.INVALID_AGGREGATE_COLUMN, ErrorKind.USAGE, Collections.<String, Object>emptyMap(), error);
    }

    @Test
    void invalidMorphTargetCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.invalidMorphTarget("the message");

        assertError(
                DiwanDatabaseErrorCode.INVALID_MORPH_TARGET, ErrorKind.USAGE, Collections.<String, Object>emptyMap(), error);
    }

    @Test
    void emptyModelCollectionCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.emptyModelCollection("the message");

        assertError(
                DiwanDatabaseErrorCode.EMPTY_MODEL_COLLECTION, ErrorKind.USAGE, Collections.<String, Object>emptyMap(), error);
    }

    @Test
    void invalidRelationNameCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.invalidRelationName("the message");

        assertError(
                DiwanDatabaseErrorCode.INVALID_RELATION_NAME, ErrorKind.USAGE, Collections.<String, Object>emptyMap(), error);
    }

    @Test
    void invalidMorphTypeCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.invalidMorphType("the message");

        assertError(
                DiwanDatabaseErrorCode.INVALID_MORPH_TYPE, ErrorKind.USAGE, Collections.<String, Object>emptyMap(), error);
    }

    @Test
    void invalidMorphAliasCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.invalidMorphAlias("the message");

        assertError(
                DiwanDatabaseErrorCode.INVALID_MORPH_ALIAS, ErrorKind.USAGE, Collections.<String, Object>emptyMap(), error);
    }

    @Test
    void morphAliasConflictCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.morphAliasConflict("the message");

        assertError(
                DiwanDatabaseErrorCode.MORPH_ALIAS_CONFLICT, ErrorKind.USAGE, Collections.<String, Object>emptyMap(), error);
    }

    @Test
    void invalidRelationKeyTypeCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.invalidRelationKeyType(
                "the message", "model-value", "relation-value");

        assertError(
                DiwanDatabaseErrorCode.INVALID_RELATION_KEY_TYPE, ErrorKind.USAGE, context("model", "model-value", "relation", "relation-value"), error);
    }

    @Test
    void invalidPivotColumnCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.invalidPivotColumn("the message");

        assertError(
                DiwanDatabaseErrorCode.INVALID_PIVOT_COLUMN, ErrorKind.USAGE, Collections.<String, Object>emptyMap(), error);
    }

    @Test
    void invalidPivotValueCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.invalidPivotValue("the message");

        assertError(
                DiwanDatabaseErrorCode.INVALID_PIVOT_VALUE, ErrorKind.USAGE, Collections.<String, Object>emptyMap(), error);
    }

    @Test
    void pivotMorphTypeConflictCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.pivotMorphTypeConflict("the message");

        assertError(
                DiwanDatabaseErrorCode.PIVOT_MORPH_TYPE_CONFLICT, ErrorKind.USAGE, Collections.<String, Object>emptyMap(), error);
    }

    @Test
    void invalidPivotAccessorCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.invalidPivotAccessor("the message");

        assertError(
                DiwanDatabaseErrorCode.INVALID_PIVOT_ACCESSOR, ErrorKind.USAGE, Collections.<String, Object>emptyMap(), error);
    }

    @Test
    void invalidPivotClassCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.invalidPivotClass("the message", "pivotClass-value");

        assertError(
                DiwanDatabaseErrorCode.INVALID_PIVOT_CLASS, ErrorKind.USAGE, context("pivotClass", "pivotClass-value"), error);
    }

    @Test
    void invalidPivotAttributesCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.invalidPivotAttributes("the message");

        assertError(
                DiwanDatabaseErrorCode.INVALID_PIVOT_ATTRIBUTES, ErrorKind.USAGE, Collections.<String, Object>emptyMap(), error);
    }

    @Test
    void invalidPivotIdCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.invalidPivotId("the message");

        assertError(
                DiwanDatabaseErrorCode.INVALID_PIVOT_ID, ErrorKind.USAGE, Collections.<String, Object>emptyMap(), error);
    }

    @Test
    void unhandledPivotClauseCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.unhandledPivotClause("the message");

        assertError(
                DiwanDatabaseErrorCode.UNHANDLED_PIVOT_CLAUSE, ErrorKind.INTERNAL, Collections.<String, Object>emptyMap(), error);
    }

    @Test
    void unsupportedMorphToExistenceCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.unsupportedMorphToExistence("the message");

        assertError(
                DiwanDatabaseErrorCode.UNSUPPORTED_MORPH_TO_EXISTENCE, ErrorKind.USAGE, Collections.<String, Object>emptyMap(), error);
    }

    @Test
    void throughKeyNotRecordedCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.throughKeyNotRecorded("the message");

        assertError(
                DiwanDatabaseErrorCode.THROUGH_KEY_NOT_RECORDED, ErrorKind.USAGE, Collections.<String, Object>emptyMap(), error);
    }

    @Test
    void invalidThroughModelCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.invalidThroughModel("the message", "model-value");

        assertError(
                DiwanDatabaseErrorCode.INVALID_THROUGH_MODEL, ErrorKind.USAGE, context("model", "model-value"), error);
    }

    @Test
    void limitInEagerConstraintCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.limitInEagerConstraint("the message", "model-value");

        assertError(
                DiwanDatabaseErrorCode.LIMIT_IN_EAGER_CONSTRAINT, ErrorKind.USAGE, context("model", "model-value"), error);
    }

    @Test
    void unsupportedCursorOrderCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.unsupportedCursorOrder("the message", "model-value");

        assertError(
                DiwanDatabaseErrorCode.UNSUPPORTED_CURSOR_ORDER, ErrorKind.USAGE, context("model", "model-value"), error);
    }

    @Test
    void duplicateRelationCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.duplicateRelation("the message", "model-value", "relation-value");

        assertError(
                DiwanDatabaseErrorCode.DUPLICATE_RELATION, ErrorKind.USAGE, context("model", "model-value", "relation", "relation-value"), error);
    }

    @Test
    void invalidRelationCarriesItsCode() {
        DiwanDatabaseException error = RelationErrors.invalidRelation("the message", "model-value");

        assertError(DiwanDatabaseErrorCode.INVALID_RELATION, ErrorKind.USAGE, context("model", "model-value"), error);
    }

}
