// --- about start ---
// desc: Builds the relation-layer errors for bad relation definitions and wrong relation call
//   arguments.
// outline: modelKeyMissing, invalidOfmanyAlias, unknownAggregateFunction, invalidMorphTarget,
//   invalidPivotColumn, invalidPivotClass, duplicateRelation, relationTypeMismatch
// --- about end ---
package org.aristonis.diwan.database.eloquent.exception.internal;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.eloquent.relations.MorphPivot;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;

/**
 * Builds the relation errors: bad relation definitions, wrong arguments to relation calls, and
 * relation options set too late.
 *
 * <p>Each method returns the error so the caller writes {@code throw RelationErrors.x(...)}. Model
 * and relation values in the context are class names and relation names, never row values.
 */
@Internal
public final class RelationErrors {

    private RelationErrors() {
    }

    private static DiwanDatabaseException build(
            DiwanDatabaseErrorCode code, String message, String... keysAndValues) {
        if (keysAndValues.length == 0) {
            return DiwanDatabaseException.of(code, message, Collections.<String, Object>emptyMap());
        }
        Map<String, Object> context = new LinkedHashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            context.put(keysAndValues[i], keysAndValues[i + 1]);
        }
        return DiwanDatabaseException.of(code, message, context);
    }

    /**
     * Builds the error for a model that is needed as a key source but has no key value.
     *
     * @param message the description of the problem
     * @param model the class name of the model involved
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException modelKeyMissing(String message, String model) {
        return build(DiwanDatabaseErrorCode.MODEL_KEY_MISSING, message, "model", model);
    }

    /**
     * Builds the error for models of the wrong class given to a relation or loader.
     *
     * @param message the description of the problem
     * @param expectedModel the class name the relation expects
     * @param actualModel the class name that was given
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException modelClassMismatch(
            String message, String expectedModel, String actualModel) {
        return build(
                DiwanDatabaseErrorCode.MODEL_CLASS_MISMATCH, message, "expectedModel", expectedModel, "actualModel",
                actualModel);
    }

    /**
     * Builds the error for a relation option set after the relation built its query.
     *
     * @param message the description of the problem
     * @param model the class name of the model involved
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException relationQueryAlreadyBuilt(String message, String model) {
        return build(DiwanDatabaseErrorCode.RELATION_QUERY_ALREADY_BUILT, message, "model", model);
    }

    /**
     * Builds the error for an ofMany alias that is blank.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidOfmanyAlias(String message) {
        return build(DiwanDatabaseErrorCode.INVALID_OFMANY_ALIAS, message);
    }

    /**
     * Builds the error for an ofMany call with no column or a column that is not plain.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidOfmanyColumns(String message) {
        return build(DiwanDatabaseErrorCode.INVALID_OFMANY_COLUMNS, message);
    }

    /**
     * Builds the error for an ofMany aggregate that is not MIN or MAX.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidOfmanyAggregate(String message) {
        return build(DiwanDatabaseErrorCode.INVALID_OFMANY_AGGREGATE, message);
    }

    /**
     * Builds the error for a key-list relation with fewer than two column pairs.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException relationKeyListTooShort(String message) {
        return build(DiwanDatabaseErrorCode.RELATION_KEY_LIST_TOO_SHORT, message);
    }

    /**
     * Builds the error for an associate call given a model where a key is needed.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException associateKeyExpected(String message) {
        return build(DiwanDatabaseErrorCode.ASSOCIATE_KEY_EXPECTED, message);
    }

    /**
     * Builds the error for an existence constraint that uses groupBy, having, distinct or union.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException unsupportedRelationConstraint(String message) {
        return build(DiwanDatabaseErrorCode.UNSUPPORTED_RELATION_CONSTRAINT, message);
    }

    /**
     * Builds the error for an aggregate function name that is not known.
     *
     * @param message the description of the problem
     * @param model the class name of the model involved
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException unknownAggregateFunction(String message, String model) {
        return build(DiwanDatabaseErrorCode.UNKNOWN_AGGREGATE_FUNCTION, message, "model", model);
    }

    /**
     * Builds the error for an aggregate column that is neither a String nor an Expression.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidAggregateColumn(String message) {
        return build(DiwanDatabaseErrorCode.INVALID_AGGREGATE_COLUMN, message);
    }

    /**
     * Builds the error for a whereMorphedTo target that is not a model, class, alias or collection of models.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidMorphTarget(String message) {
        return build(DiwanDatabaseErrorCode.INVALID_MORPH_TARGET, message);
    }

    /**
     * Builds the error for an empty collection of models given to a filter.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException emptyModelCollection(String message) {
        return build(DiwanDatabaseErrorCode.EMPTY_MODEL_COLLECTION, message);
    }

    /**
     * Builds the error for a morph query given a relation path instead of one name.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidRelationName(String message) {
        return build(DiwanDatabaseErrorCode.INVALID_RELATION_NAME, message);
    }

    /**
     * Builds the error for a morph type that is neither a model class nor an alias.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidMorphType(String message) {
        return build(DiwanDatabaseErrorCode.INVALID_MORPH_TYPE, message);
    }

    /**
     * Builds the error for a morph alias or name that is null or empty.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidMorphAlias(String message) {
        return build(DiwanDatabaseErrorCode.INVALID_MORPH_ALIAS, message);
    }

    /**
     * Builds the error for an alias or class that is already bound in the morph map.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException morphAliasConflict(String message) {
        return build(DiwanDatabaseErrorCode.MORPH_ALIAS_CONFLICT, message);
    }

    /**
     * Builds the error for a model key that is not an integer where one is required.
     *
     * @param message the description of the problem
     * @param model the class name of the model involved
     * @param relation the relation name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidRelationKeyType(String message, String model, String relation) {
        return build(DiwanDatabaseErrorCode.INVALID_RELATION_KEY_TYPE, message, "model", model, "relation", relation);
    }

    /**
     * Builds the error for a pivot column name that holds a dot.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidPivotColumn(String message) {
        return build(DiwanDatabaseErrorCode.INVALID_PIVOT_COLUMN, message);
    }

    /**
     * Builds the error for a pivot column value that is null.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidPivotValue(String message) {
        return build(DiwanDatabaseErrorCode.INVALID_PIVOT_VALUE, message);
    }

    /**
     * Builds the error for a pivot row that sets the morph-type column to a value other than the relation's.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException pivotMorphTypeConflict(String message) {
        return build(DiwanDatabaseErrorCode.PIVOT_MORPH_TYPE_CONFLICT, message);
    }

    /**
     * Builds the error for an empty pivot accessor name.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidPivotAccessor(String message) {
        return build(DiwanDatabaseErrorCode.INVALID_PIVOT_ACCESSOR, message);
    }

    /**
     * Builds the error for a pivot class that does not extend MorphPivot.
     *
     * @param message the description of the problem
     * @param pivotClass the class name of the pivot class
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidPivotClass(String message, String pivotClass) {
        return build(DiwanDatabaseErrorCode.INVALID_PIVOT_CLASS, message, "pivotClass", pivotClass);
    }

    /**
     * Builds the error for pivot attributes that are not maps, differ between rows or do not match the record count.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidPivotAttributes(String message) {
        return build(DiwanDatabaseErrorCode.INVALID_PIVOT_ATTRIBUTES, message);
    }

    /**
     * Builds the error for a pivot id that is null.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidPivotId(String message) {
        return build(DiwanDatabaseErrorCode.INVALID_PIVOT_ID, message);
    }

    /**
     * Builds the error for a pivot clause kind that has no handler.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException unhandledPivotClause(String message) {
        return build(DiwanDatabaseErrorCode.UNHANDLED_PIVOT_CLAUSE, message);
    }

    /**
     * Builds the error for an existence query on a morphTo relation, which has no single owner table.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException unsupportedMorphToExistence(String message) {
        return build(DiwanDatabaseErrorCode.UNSUPPORTED_MORPH_TO_EXISTENCE, message);
    }

    /**
     * Builds the error for a through result that has no recorded key.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException throughKeyNotRecorded(String message) {
        return build(DiwanDatabaseErrorCode.THROUGH_KEY_NOT_RECORDED, message);
    }

    /**
     * Builds the error for a through model whose table equals the related table.
     *
     * @param message the description of the problem
     * @param model the class name of the model involved
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidThroughModel(String message, String model) {
        return build(DiwanDatabaseErrorCode.INVALID_THROUGH_MODEL, message, "model", model);
    }

    /**
     * Builds the error for an eager constraint that sets a limit or an offset.
     *
     * @param message the description of the problem
     * @param model the class name of the model involved
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException limitInEagerConstraint(String message, String model) {
        return build(DiwanDatabaseErrorCode.LIMIT_IN_EAGER_CONSTRAINT, message, "model", model);
    }

    /**
     * Builds the error for a cursorPaginate order on a column the cursor cannot read.
     *
     * @param message the description of the problem
     * @param model the class name of the model involved
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException unsupportedCursorOrder(String message, String model) {
        return build(DiwanDatabaseErrorCode.UNSUPPORTED_CURSOR_ORDER, message, "model", model);
    }

    /**
     * Builds the error for a relation name that is already in the relation map.
     *
     * @param message the description of the problem
     * @param model the class name of the model involved
     * @param relation the relation name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException duplicateRelation(String message, String model, String relation) {
        return build(
                DiwanDatabaseErrorCode.DUPLICATE_RELATION, message, "model", model, "relation", relation);
    }

    /**
     * Builds the error for a relation that exists but cannot serve the call, such as a relation that
     * is not a morphTo, a relation map used for another class, or a relation without key pairs.
     *
     * @param message the description of the problem
     * @param model the class name of the model that declares the relation
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidRelation(String message, String model) {
        return build(DiwanDatabaseErrorCode.INVALID_RELATION, message, "model", model);
    }

    /**
     * Builds the error for a relation that holds a different shape than the call asked for.
     *
     * @param message the description of the problem
     * @param model the class name of the model involved
     * @param relation the relation name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException relationTypeMismatch(String message, String model, String relation) {
        return build(DiwanDatabaseErrorCode.RELATION_TYPE_MISMATCH, message, "model", model, "relation", relation);
    }
}
