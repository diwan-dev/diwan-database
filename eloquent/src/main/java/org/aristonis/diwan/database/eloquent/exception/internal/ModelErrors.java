// --- about start ---
// desc: Builds the model-layer errors for keys, soft deletes, scopes, persistence state and
//   connections.
// outline: invalidCompositeKey, singleKeyRequired, softDeletesNotEnabled, invalidGlobalScope,
//   modelNotPersisted, noConnectionForModel, relationNotLoaded, emptyInsert,
//   dateValueNotStorable
// --- about end ---
package org.aristonis.diwan.database.eloquent.exception.internal;

import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Builds the errors of the model layer: keys, soft deletes, scopes, persistence state and
 * connection binding.
 *
 * <p>Internal: not API. Every method returns the exception, and the caller throws it.
 */
@Internal
public final class ModelErrors {

    private ModelErrors() {
    }

    /**
     * Builds the error for a composite key built with no value or a null value.
     *
     * @param message the description, without row values or user data
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidCompositeKey(String message) {
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.INVALID_COMPOSITE_KEY, message, new LinkedHashMap<>());
    }

    /**
     * Builds the error for a single-key API used on a composite-key model.
     *
     * @param message the description, without row values or user data
     * @param model the model class name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException modelHasCompositeKey(String message, String model) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("model", model);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.MODEL_HAS_COMPOSITE_KEY, message, context);
    }

    /**
     * Builds the error for a feature needing one key column used on a multi-column relation.
     *
     * @param message the description, without row values or user data
     * @param model the model class name
     * @param relation the relation name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException relationUsesCompositeKey(String message, String model, String relation) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("model", model);
        context.put("relation", relation);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.RELATION_USES_COMPOSITE_KEY, message, context);
    }

    /**
     * Builds the error for a key column with no value on insert or key read.
     *
     * @param message the description, without row values or user data
     * @param model the model class name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException compositeKeyValueMissing(String message, String model) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("model", model);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.COMPOSITE_KEY_VALUE_MISSING, message, context);
    }

    /**
     * Builds the error for a key of the wrong shape for the model.
     *
     * @param message the description, without row values or user data
     * @param model the model class name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException keyShapeMismatch(String message, String model) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("model", model);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.KEY_SHAPE_MISMATCH, message, context);
    }

    /**
     * Builds the error for key columns declared wrongly on a model.
     *
     * @param message the description, without row values or user data
     * @param model the model class name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidKeyDeclaration(String message, String model) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("model", model);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.INVALID_KEY_DECLARATION, message, context);
    }

    /**
     * Builds the error for a key or constraint query over the per-query binding limit.
     *
     * @param message the description, without row values or user data
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException queryBindingLimitExceeded(String message) {
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.QUERY_BINDING_LIMIT_EXCEEDED, message, new LinkedHashMap<>());
    }

    /**
     * Builds the error for a limit or offset that cannot apply because the keys need several queries.
     *
     * @param message the description, without row values or user data
     * @param count the number of queries the keys need
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException limitSpansQueries(String message, Integer count) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("count", count);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.LIMIT_SPANS_QUERIES, message, context);
    }

    /**
     * Builds the error for a find call given more than one key.
     *
     * @param message the description, without row values or user data
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException singleKeyRequired(String message) {
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.SINGLE_KEY_REQUIRED, message, new LinkedHashMap<>());
    }

    /**
     * Builds the error for a model constructor that returned null or a wrong type.
     *
     * @param message the description, without row values or user data
     * @param model the model class name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException modelFactoryMismatch(String message, String model) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("model", model);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.MODEL_FACTORY_MISMATCH, message, context);
    }

    /**
     * Builds the error for a soft-delete operation on a model that does not soft-delete.
     *
     * @param message the description, without row values or user data
     * @param model the model class name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException softDeletesNotEnabled(String message, String model) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("model", model);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.SOFT_DELETES_NOT_ENABLED, message, context);
    }

    /**
     * Builds the error for a null or blank deleted-at column.
     *
     * @param message the description, without row values or user data
     * @param model the model class name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidSoftDeleteColumn(String message, String model) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("model", model);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.INVALID_SOFT_DELETE_COLUMN, message, context);
    }

    /**
     * Builds the error for a global scope with a bad name or a change beyond clauses.
     *
     * @param message the description, without row values or user data
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidGlobalScope(String message) {
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.INVALID_GLOBAL_SCOPE, message, new LinkedHashMap<>());
    }

    /**
     * Builds the error for an internal state Diwan did not expect.
     *
     * @param message the description, without row values or user data
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invariantBroken(String message) {
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.INVARIANT_BROKEN, message, new LinkedHashMap<>());
    }

    /**
     * Builds the error for a unique id asked from a model that generates none.
     *
     * @param message the description, without row values or user data
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException uniqueIdNotEnabled(String message) {
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.UNIQUE_ID_NOT_ENABLED, message, new LinkedHashMap<>());
    }

    /**
     * Builds the error for an operation that needs a primary key the model lacks.
     *
     * @param message the description, without row values or user data
     * @param model the model class name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException noPrimaryKey(String message, String model) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("model", model);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.NO_PRIMARY_KEY, message, context);
    }

    /**
     * Builds the error for an insert of a model with no attributes and no key.
     *
     * @param message the description, without row values or user data
     * @param model the model class name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException emptyInsert(String message, String model) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("model", model);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.EMPTY_INSERT, message, context);
    }

    /**
     * Builds the error for an operation that needs a saved model.
     *
     * @param message the description, without row values or user data
     * @param model the model class name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException modelNotPersisted(String message, String model) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("model", model);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.MODEL_NOT_PERSISTED, message, context);
    }

    /**
     * Builds the error for a model with no bound or installed connection.
     *
     * @param message the description, without row values or user data
     * @param model the model class name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException noConnectionForModel(String message, String model) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("model", model);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.NO_CONNECTION_FOR_MODEL, message, context);
    }

    /**
     * Builds the error for a write operation on a read-through resolver.
     *
     * @param message the description, without row values or user data
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException resolverReadOnly(String message) {
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.RESOLVER_READ_ONLY, message, new LinkedHashMap<>());
    }

    /**
     * Builds the error for a stored number outside the int range.
     *
     * @param message the description, without row values or user data
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException attributeOutOfRange(String message) {
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.ATTRIBUTE_OUT_OF_RANGE, message, new LinkedHashMap<>());
    }

    /**
     * Builds the error for after-commit listeners on an externally owned transaction.
     *
     * @param message the description, without row values or user data
     * @param model the model class name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException afterCommitUnavailable(String message, String model) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("model", model);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.AFTER_COMMIT_UNAVAILABLE, message, context);
    }

    /**
     * Builds the error for an event that cannot wait for commit.
     *
     * @param message the description, without row values or user data
     * @param event the event name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException afterCommitEventUnsupported(String message, String event) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("event", event);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.AFTER_COMMIT_EVENT_UNSUPPORTED, message, context);
    }

    /**
     * Builds the error for a relation read before it was loaded.
     *
     * @param message the description, without row values or user data
     * @param model the model class name
     * @param relation the relation name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException relationNotLoaded(String message, String model, String relation) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("model", model);
        context.put("relation", relation);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.RELATION_NOT_LOADED, message, context);
    }

    /**
     * Builds the error for a relation value that is not a model, a model collection or null.
     *
     * @param message the description, without row values or user data
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidRelationValue(String message) {
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.INVALID_RELATION_VALUE, message, new LinkedHashMap<>());
    }

    /**
     * Builds the error for an appended attribute with no accessor.
     *
     * @param message the description, without row values or user data
     * @param model the model class name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException appendAccessorMissing(String message, String model) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("model", model);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.APPEND_ACCESSOR_MISSING, message, context);
    }

    /**
     * Builds the error for a key type that foreignIdFor does not support.
     *
     * @param message the description, without row values or user data
     * @param model the model class name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException unsupportedKeyType(String message, String model) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("model", model);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.UNSUPPORTED_KEY_TYPE, message, context);
    }

    /**
     * Builds the error for eager loading combined with cursor().
     *
     * @param message the description, without row values or user data
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException cursorEagerLoadUnsupported(String message) {
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.CURSOR_EAGER_LOAD_UNSUPPORTED, message, new LinkedHashMap<>());
    }

    /**
     * Builds the error for an eager-load path that lists an empty column.
     *
     * @param message the description, without row values or user data
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidEagerLoadPath(String message) {
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.INVALID_EAGER_LOAD_PATH, message, new LinkedHashMap<>());
    }

    /**
     * Builds the error for a value that cannot be put in the stored form of a model date column.
     *
     * @param message the description, without row values or user data
     * @param model the model class name
     * @param column the column or attribute name as given
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException dateValueNotStorable(String message, String model, String column) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("model", model);
        context.put("column", column);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.DATE_VALUE_NOT_STORABLE, message, context);
    }
}
