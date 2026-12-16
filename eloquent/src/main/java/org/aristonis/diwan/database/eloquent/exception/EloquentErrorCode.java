// --- about start ---
// desc: The error codes only the Eloquent model layer raises, in the diwan.database namespace.
// outline: namespace, caseName, kind, contextKeys
// --- about end ---
package org.aristonis.diwan.database.eloquent.exception;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import org.aristonis.diwan.contracts.error.ErrorCode;
import org.aristonis.diwan.contracts.error.ErrorKind;

/**
 * The error codes only the model layer raises, in the {@code diwan.database} namespace.
 *
 * <p>The strings are the same as when these codes lived in {@code DiwanDatabaseErrorCode}. A
 * shipped code (its name, kind and context keys) changes or goes away only on purpose, as a
 * breaking change, and a removed code is never reused. New codes are added at the end.
 *
 * <p>The list grows with each release, so a {@code switch} over it needs a default branch.
 */
public enum EloquentErrorCode implements ErrorCode {

    /** A model was not found; kind DATA, keys {@code model} and {@code count}. */
    MODEL_NOT_FOUND(ErrorKind.DATA, "model", "count"),
    /** A query that expects one record found several; kind DATA, key {@code count}. */
    MULTIPLE_RECORDS_FOUND(ErrorKind.DATA, "count"),
    /** A relation name is not defined on the model; kind USAGE, keys {@code model} and {@code relation}. */
    RELATION_NOT_FOUND(ErrorKind.USAGE, "model", "relation"),
    /** A relation is defined in a way that cannot work; kind USAGE, key {@code model}. */
    INVALID_RELATION(ErrorKind.USAGE, "model"),
    /** A model class is not registered; kind USAGE, key {@code model}. */
    MODEL_NOT_REGISTERED(ErrorKind.USAGE, "model"),
    /** A relation was loaded lazily where that is forbidden; kind USAGE, keys {@code model} and {@code relation}. */
    LAZY_LOADING_VIOLATION(ErrorKind.USAGE, "model", "relation"),
    /**
     * Attributes were mass assigned that the model does not allow; kind USAGE, keys {@code model}
     * and {@code attributes}.
     */
    MASS_ASSIGNMENT(ErrorKind.USAGE, "model", "attributes"),
    /** A polymorphic relation names a model class that has no morph mapping; kind CONFIG, key {@code model}. */
    MORPH_NOT_MAPPED(ErrorKind.CONFIG, "model"),
    /** A value could not be written as JSON; kind USAGE, no context keys. */
    JSON_ENCODE_FAILED(ErrorKind.USAGE),
    /** A JSON text could not be read; kind DATA, no context keys. */
    JSON_DECODE_FAILED(ErrorKind.DATA),
    /** A cast could not be applied because of the caller's input; kind USAGE, keys {@code key} and {@code cast}. */
    CAST_FAILED(ErrorKind.USAGE, "key", "cast"),
    /** Stored data could not be read by its cast; kind DATA, keys {@code key} and {@code cast}. */
    CAST_DATA_UNREADABLE(ErrorKind.DATA, "key", "cast"),
    /** A CompositeKey has no value or a null value; kind USAGE, no context keys. */
    INVALID_COMPOSITE_KEY(ErrorKind.USAGE),
    /** A single-key API was used on a composite-key model; kind USAGE, keys {@code model}. */
    MODEL_HAS_COMPOSITE_KEY(ErrorKind.USAGE, "model"),
    /**
     * A feature needing one key column was used on a multi-column relation; kind USAGE, keys {@code
     * model}, {@code relation}.
     */
    RELATION_USES_COMPOSITE_KEY(ErrorKind.USAGE, "model", "relation"),
    /** A key column has no value on insert or key read; kind USAGE, keys {@code model}. */
    COMPOSITE_KEY_VALUE_MISSING(ErrorKind.USAGE, "model"),
    /** The key passed has the wrong shape for the model; kind USAGE, keys {@code model}. */
    KEY_SHAPE_MISMATCH(ErrorKind.USAGE, "model"),
    /** The model's key columns are declared wrongly; kind USAGE, keys {@code model}. */
    INVALID_KEY_DECLARATION(ErrorKind.USAGE, "model"),
    /** A key or constraint query would exceed the per-query binding limit; kind DATA, no context keys. */
    QUERY_BINDING_LIMIT_EXCEEDED(ErrorKind.DATA),
    /** A limit/offset cannot apply because the keys need several queries; kind USAGE, keys {@code count}. */
    LIMIT_SPANS_QUERIES(ErrorKind.USAGE, "count"),
    /** find or findSole got more than one key; kind USAGE, no context keys. */
    SINGLE_KEY_REQUIRED(ErrorKind.USAGE),
    /**
     * The constructor given to ModelQuery.of returned null or a wrong type; kind USAGE, keys {@code
     * model}.
     */
    MODEL_FACTORY_MISMATCH(ErrorKind.USAGE, "model"),
    /**
     * A soft-delete operation was used on a model that does not soft-delete; kind USAGE, keys {@code
     * model}.
     */
    SOFT_DELETES_NOT_ENABLED(ErrorKind.USAGE, "model"),
    /** The deleted-at column is null or blank; kind USAGE, keys {@code model}. */
    INVALID_SOFT_DELETE_COLUMN(ErrorKind.USAGE, "model"),
    /**
     * A global scope has a blank or unstable name or changed more than clauses; kind USAGE, no context
     * keys.
     */
    INVALID_GLOBAL_SCOPE(ErrorKind.USAGE),
    /** An internal access or event state Diwan did not expect; kind INTERNAL, no context keys. */
    INVARIANT_BROKEN(ErrorKind.INTERNAL),
    /** A unique id was asked from a model that generates none; kind USAGE, no context keys. */
    UNIQUE_ID_NOT_ENABLED(ErrorKind.USAGE),
    /** An operation needs a primary key the model lacks; kind USAGE, keys {@code model}. */
    NO_PRIMARY_KEY(ErrorKind.USAGE, "model"),
    /** A model with no attributes and no key was inserted; kind USAGE, keys {@code model}. */
    EMPTY_INSERT(ErrorKind.USAGE, "model"),
    /** The operation needs a saved model; kind USAGE, keys {@code model}. */
    MODEL_NOT_PERSISTED(ErrorKind.USAGE, "model"),
    /** No connection is bound or installed for the model; kind CONFIG, keys {@code model}. */
    NO_CONNECTION_FOR_MODEL(ErrorKind.CONFIG, "model"),
    /** A write operation was called on a read-through resolver; kind USAGE, no context keys. */
    RESOLVER_READ_ONLY(ErrorKind.USAGE),
    /** A stored number is outside int range; kind DATA, no context keys. */
    ATTRIBUTE_OUT_OF_RANGE(ErrorKind.DATA),
    /**
     * After-commit listeners cannot run on an externally owned transaction; kind USAGE, keys {@code
     * model}.
     */
    AFTER_COMMIT_UNAVAILABLE(ErrorKind.USAGE, "model"),
    /** The event cannot wait for commit; kind USAGE, keys {@code event}. */
    AFTER_COMMIT_EVENT_UNSUPPORTED(ErrorKind.USAGE, "event"),
    /** A relation was read before it was loaded; kind USAGE, keys {@code model}, {@code relation}. */
    RELATION_NOT_LOADED(ErrorKind.USAGE, "model", "relation"),
    /** A relation value is not a model, a model collection or null; kind USAGE, no context keys. */
    INVALID_RELATION_VALUE(ErrorKind.USAGE),
    /** An appended attribute has no accessor; kind USAGE, keys {@code model}. */
    APPEND_ACCESSOR_MISSING(ErrorKind.USAGE, "model"),
    /** foreignIdFor got a key type it does not support; kind USAGE, keys {@code model}. */
    UNSUPPORTED_KEY_TYPE(ErrorKind.USAGE, "model"),
    /** Eager loading was combined with cursor(); kind USAGE, no context keys. */
    CURSOR_EAGER_LOAD_UNSUPPORTED(ErrorKind.USAGE),
    /** An eager-load path lists an empty column; kind USAGE, no context keys. */
    INVALID_EAGER_LOAD_PATH(ErrorKind.USAGE),
    /** A factory save was stopped by a hook or stored no row; kind DATA, keys {@code model}. */
    FACTORY_SAVE_FAILED(ErrorKind.DATA, "model"),
    /** A factory call used a relation of the wrong kind; kind USAGE, keys {@code model}, {@code relation}. */
    RELATION_TYPE_MISMATCH(ErrorKind.USAGE, "model", "relation"),
    /** raw() was used where a related model must be created; kind USAGE, no context keys. */
    RAW_CANNOT_CREATE_RELATED(ErrorKind.USAGE),
    /**
     * An attribute value function did not accept the attribute map; kind USAGE, keys {@code model}, {@code
     * attribute}.
     */
    INVALID_FACTORY_ATTRIBUTE(ErrorKind.USAGE, "model", "attribute"),
    /** Factories create each other beyond the depth limit; kind USAGE, keys {@code limit}. */
    FACTORY_RECURSION_LIMIT(ErrorKind.USAGE, "limit"),
    /** A factory helper got an empty list or sequence; kind USAGE, no context keys. */
    EMPTY_FACTORY_INPUT(ErrorKind.USAGE),
    /** A crossJoin result exceeds the largest sequence; kind USAGE, no context keys. */
    SEQUENCE_TOO_LARGE(ErrorKind.USAGE),
    /** A model needed as a key source has no key value; kind USAGE, keys {@code model}. */
    MODEL_KEY_MISSING(ErrorKind.USAGE, "model"),
    /**
     * Models of the wrong class were given to a relation or loader; kind USAGE, keys {@code
     * expectedModel}, {@code actualModel}.
     */
    MODEL_CLASS_MISMATCH(ErrorKind.USAGE, "expectedModel", "actualModel"),
    /** A relation option was set after its query was built; kind USAGE, keys {@code model}. */
    RELATION_QUERY_ALREADY_BUILT(ErrorKind.USAGE, "model"),
    /** The ofMany alias is blank; kind USAGE, no context keys. */
    INVALID_OFMANY_ALIAS(ErrorKind.USAGE),
    /** ofMany has no column or a non-plain column; kind USAGE, no context keys. */
    INVALID_OFMANY_COLUMNS(ErrorKind.USAGE),
    /** The ofMany aggregate is not MIN or MAX; kind USAGE, no context keys. */
    INVALID_OFMANY_AGGREGATE(ErrorKind.USAGE),
    /** A key-list relation has fewer than 2 pairs; kind USAGE, no context keys. */
    RELATION_KEY_LIST_TOO_SHORT(ErrorKind.USAGE),
    /** associate(Object) got a model instead of a key; kind USAGE, no context keys. */
    ASSOCIATE_KEY_EXPECTED(ErrorKind.USAGE),
    /** An existence constraint uses groupBy/having/distinct/union; kind USAGE, no context keys. */
    UNSUPPORTED_RELATION_CONSTRAINT(ErrorKind.USAGE),
    /** The aggregate function name is not known; kind USAGE, keys {@code model}. */
    UNKNOWN_AGGREGATE_FUNCTION(ErrorKind.USAGE, "model"),
    /** The aggregate column is not a String or Expression; kind USAGE, no context keys. */
    INVALID_AGGREGATE_COLUMN(ErrorKind.USAGE),
    /**
     * A whereMorphedTo target is not a model, class, alias or collection of models; kind USAGE, no context
     * keys.
     */
    INVALID_MORPH_TARGET(ErrorKind.USAGE),
    /** A collection of models given to a filter is empty; kind USAGE, no context keys. */
    EMPTY_MODEL_COLLECTION(ErrorKind.USAGE),
    /** A morph query got a relation path, not one name; kind USAGE, no context keys. */
    INVALID_RELATION_NAME(ErrorKind.USAGE),
    /** A morph type is not a model class or alias; kind USAGE, no context keys. */
    INVALID_MORPH_TYPE(ErrorKind.USAGE),
    /** A morph alias or name is null or empty; kind USAGE, no context keys. */
    INVALID_MORPH_ALIAS(ErrorKind.USAGE),
    /** An alias or class is already bound in the morph map; kind USAGE, no context keys. */
    MORPH_ALIAS_CONFLICT(ErrorKind.USAGE),
    /**
     * A model key is not an integer where one is required; kind USAGE, keys {@code model}, {@code
     * relation}.
     */
    INVALID_RELATION_KEY_TYPE(ErrorKind.USAGE, "model", "relation"),
    /** A pivot column name holds a dot; kind USAGE, no context keys. */
    INVALID_PIVOT_COLUMN(ErrorKind.USAGE),
    /** A pivot column value is null; kind USAGE, no context keys. */
    INVALID_PIVOT_VALUE(ErrorKind.USAGE),
    /**
     * A pivot row sets the morph-type column to another value than the relation's; kind USAGE, no context
     * keys.
     */
    PIVOT_MORPH_TYPE_CONFLICT(ErrorKind.USAGE),
    /** The pivot accessor name is empty; kind USAGE, no context keys. */
    INVALID_PIVOT_ACCESSOR(ErrorKind.USAGE),
    /** The pivot class does not extend MorphPivot; kind USAGE, keys {@code pivotClass}. */
    INVALID_PIVOT_CLASS(ErrorKind.USAGE, "pivotClass"),
    /**
     * Pivot attributes are not maps, differ between rows or do not match the record count; kind USAGE, no
     * context keys.
     */
    INVALID_PIVOT_ATTRIBUTES(ErrorKind.USAGE),
    /** A pivot id is null; kind USAGE, no context keys. */
    INVALID_PIVOT_ID(ErrorKind.USAGE),
    /** A pivot clause kind has no handler; kind INTERNAL, no context keys. */
    UNHANDLED_PIVOT_CLAUSE(ErrorKind.INTERNAL),
    /** morphTo has no single owner table for existence queries; kind USAGE, no context keys. */
    UNSUPPORTED_MORPH_TO_EXISTENCE(ErrorKind.USAGE),
    /** A through result has no recorded key; kind USAGE, no context keys. */
    THROUGH_KEY_NOT_RECORDED(ErrorKind.USAGE),
    /** Related and through table are the same; kind USAGE, keys {@code model}. */
    INVALID_THROUGH_MODEL(ErrorKind.USAGE, "model"),
    /** An eager constraint sets limit/offset, which cuts across parents; kind USAGE, keys {@code model}. */
    LIMIT_IN_EAGER_CONSTRAINT(ErrorKind.USAGE, "model"),
    /** cursorPaginate ordered by a column the cursor cannot read; kind USAGE, keys {@code model}. */
    UNSUPPORTED_CURSOR_ORDER(ErrorKind.USAGE, "model"),
    /** The relation name is already in the relation map; kind USAGE, keys {@code model}, {@code relation}. */
    DUPLICATE_RELATION(ErrorKind.USAGE, "model", "relation"),
    /** A cast spec, factory argument or enum is not valid; kind USAGE, no context keys. */
    INVALID_CAST_DEFINITION(ErrorKind.USAGE),
    /**
     * The model supplies no encrypter or hasher the cast needs; kind CONFIG, keys {@code key}, {@code
     * cast}.
     */
    CAST_HOOK_MISSING(ErrorKind.CONFIG, "key", "cast"),
    /** An unresolved cast spec was used before Casts.resolve; kind USAGE, no context keys. */
    CAST_NOT_RESOLVED(ErrorKind.USAGE),
    /**
     * A UUID or ULID given to the byte helper is null, malformed or the wrong size; kind USAGE, no context
     * keys.
     */
    INVALID_BINARY_ID(ErrorKind.USAGE),
    /** A raw value cannot be read as a number, boolean or moment; kind DATA, no context keys. */
    VALUE_NOT_CONVERTIBLE(ErrorKind.DATA),
    /** A CastColumns map is empty or has an empty column name; kind USAGE, no context keys. */
    INVALID_CAST_COLUMNS(ErrorKind.USAGE),
    /**
     * A value bound against a model date column cannot be put in the column's stored form for that
     * use: a value finer than the stored form compared with {@code =}, {@code <>}, {@code in} or
     * {@code not in}, a range on a date pattern that does not sort as text, or a number the column
     * does not store; kind USAGE, keys model, column.
     */
    DATE_VALUE_NOT_STORABLE(ErrorKind.USAGE, "model", "column");

    private static final String NAMESPACE = "diwan.database";

    private final ErrorKind kind;
    private final Set<String> contextKeys;

    EloquentErrorCode(ErrorKind kind, String... keys) {
        this.kind = kind;
        this.contextKeys = Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(keys)));
    }

    @Override
    public String namespace() {
        return NAMESPACE;
    }

    /**
     * Returns the constant name of this code.
     *
     * @return the constant name; never null
     */
    @Override
    public String caseName() {
        return name();
    }

    @Override
    public ErrorKind kind() {
        return kind;
    }

    @Override
    public Set<String> contextKeys() {
        return contextKeys;
    }
}
