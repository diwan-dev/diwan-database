package org.aristonis.diwan.database.exception;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.aristonis.diwan.contracts.error.DiwanCoreErrorCode;
import org.aristonis.diwan.contracts.error.ErrorCode;
import org.aristonis.diwan.contracts.error.ErrorKind;

/**
 * The error codes of diwan-database, in the {@code diwan.database} namespace.
 *
 * <p>A code that has shipped never changes or goes away, and new codes are added at the end. The
 * eight driver codes at the end each stand for one {@code DWN-} code of {@link DiwanError}; a driver
 * failure that has no such code reports {@code diwan.core.UNKNOWN} instead.
 */
public enum DiwanDatabaseErrorCode implements ErrorCode {

    /** The configuration is not valid; kind CONFIG, no context keys. */
    INVALID_CONFIG(ErrorKind.CONFIG, null),

    /** A query that must select one column selected several; kind USAGE, no context keys. */
    MULTIPLE_COLUMNS_SELECTED(ErrorKind.USAGE, null),

    /** A listener threw while an event was dispatched; kind USAGE, key {@code causeType}. */
    LISTENER_FAILED(ErrorKind.USAGE, null, "causeType"),

    /**
     * A migration failed to run; kind ENVIRONMENT (the cause holds the failure, often a database
     * one), keys {@code migration}, {@code direction} and
     * {@code phase}.
     */
    MIGRATION_FAILED(ErrorKind.ENVIRONMENT, null, "migration", "direction", "phase"),

    /**
     * A foreign key check found rows that break a constraint; kind DATA, keys {@code table},
     * {@code referencedTable} and {@code rowCount}.
     */
    FOREIGN_KEY_CHECK_FAILED(ErrorKind.DATA, null, "table", "referencedTable", "rowCount"),

    /** A table rebuild needs foreign keys switched off; kind USAGE, key {@code table}. */
    FOREIGN_KEYS_OFF_REQUIRED(ErrorKind.USAGE, null, "table"),

    /** Applied migrations differ from the migration files; kind USAGE, key {@code count}. */
    MIGRATION_CHECKSUM_MISMATCH(ErrorKind.USAGE, null, "count"),

    /** Applied migrations have no matching file; kind CONFIG, key {@code count}. */
    MIGRATIONS_MISSING(ErrorKind.CONFIG, null, "count"),

    /** A model was not found; kind DATA, keys {@code model} and {@code count}. */
    MODEL_NOT_FOUND(ErrorKind.DATA, null, "model", "count"),

    /** A query that expects one record found several; kind DATA, key {@code count}. */
    MULTIPLE_RECORDS_FOUND(ErrorKind.DATA, null, "count"),

    /** A relation name is not defined on the model; kind USAGE, keys {@code model} and {@code relation}. */
    RELATION_NOT_FOUND(ErrorKind.USAGE, null, "model", "relation"),

    /** A relation is defined in a way that cannot work; kind USAGE, key {@code model}. */
    INVALID_RELATION(ErrorKind.USAGE, null, "model"),

    /** A model class is not registered; kind USAGE, key {@code model}. */
    MODEL_NOT_REGISTERED(ErrorKind.USAGE, null, "model"),

    /** A relation was loaded lazily where that is forbidden; kind USAGE, keys {@code model} and {@code relation}. */
    LAZY_LOADING_VIOLATION(ErrorKind.USAGE, null, "model", "relation"),

    /**
     * Attributes were mass assigned that the model does not allow; kind USAGE, keys {@code model}
     * and {@code attributes}.
     */
    MASS_ASSIGNMENT(ErrorKind.USAGE, null, "model", "attributes"),

    /** A polymorphic relation names a model class that has no morph mapping; kind CONFIG, key {@code model}. */
    MORPH_NOT_MAPPED(ErrorKind.CONFIG, null, "model"),

    /** A value could not be written as JSON; kind USAGE, no context keys. */
    JSON_ENCODE_FAILED(ErrorKind.USAGE, null),

    /** A JSON text could not be read; kind DATA, no context keys. */
    JSON_DECODE_FAILED(ErrorKind.DATA, null),

    /** A cast could not be applied because of the caller's input; kind USAGE, keys {@code key} and {@code cast}. */
    CAST_FAILED(ErrorKind.USAGE, null, "key", "cast"),

    /** Stored data could not be read by its cast; kind DATA, keys {@code key} and {@code cast}. */
    CAST_DATA_UNREADABLE(ErrorKind.DATA, null, "key", "cast"),

    /** A unique constraint was violated; kind DATA, no context keys, driver code {@code DWN-CST-0001}. */
    UNIQUE_VIOLATION(ErrorKind.DATA, "DWN-CST-0001"),

    /** A foreign key constraint was violated; kind DATA, no context keys, driver code {@code DWN-CST-0002}. */
    FOREIGN_KEY_VIOLATION(ErrorKind.DATA, "DWN-CST-0002"),

    /** A check constraint was violated; kind DATA, no context keys, driver code {@code DWN-CST-0003}. */
    CHECK_VIOLATION(ErrorKind.DATA, "DWN-CST-0003"),

    /** A not-null constraint was violated; kind DATA, no context keys, driver code {@code DWN-CST-0004}. */
    NOT_NULL_VIOLATION(ErrorKind.DATA, "DWN-CST-0004"),

    /**
     * A deadlock or serialization failure; kind TRANSIENT, no context keys, driver code
     * {@code DWN-TXN-0001}.
     */
    CONCURRENCY_FAILURE(ErrorKind.TRANSIENT, "DWN-TXN-0001"),

    /**
     * A commit was sent and its outcome is unknown; kind ENVIRONMENT, no context keys, driver code
     * {@code DWN-TXN-0003}.
     */
    COMMIT_OUTCOME_UNKNOWN(ErrorKind.ENVIRONMENT, "DWN-TXN-0003"),

    /** The connection to the database was lost; kind TRANSIENT, no context keys, driver code {@code DWN-CNX-0001}. */
    CONNECTION_LOST(ErrorKind.TRANSIENT, "DWN-CNX-0001"),

    /**
     * The database cancelled a query, after a timeout or a cancel request; kind USAGE (not retried
     * on its own), no context keys, driver code {@code DWN-QRY-0001}.
     */
    QUERY_CANCELLED(ErrorKind.USAGE, "DWN-QRY-0001");

    private static final String NAMESPACE = "diwan.database";

    private final ErrorKind kind;
    private final String driverCode;
    private final Set<String> contextKeys;

    DiwanDatabaseErrorCode(ErrorKind kind, String dwnCode, String... keys) {
        this.kind = kind;
        this.driverCode = dwnCode;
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

    /**
     * Returns the {@link DiwanError} code this constant stands for.
     *
     * @return the code such as {@code DWN-CST-0001} for a driver code, or an empty optional for a
     *     package code
     */
    public Optional<String> driverCode() {
        return Optional.ofNullable(driverCode);
    }

    /**
     * Finds the constant for a {@code DWN-} code.
     *
     * @param dwnCode the code of a {@link DiwanError}
     * @return the constant, or an empty optional for {@code DWN-UNK-0000}, the reserved code or any
     *     other text
     */
    static Optional<DiwanDatabaseErrorCode> forDriverCode(String dwnCode) {
        for (DiwanDatabaseErrorCode candidate : values()) {
            if (candidate.driverCode != null && candidate.driverCode.equals(dwnCode)) {
                return Optional.of(candidate);
            }
        }
        return Optional.empty();
    }

    /**
     * Picks the error code of a driver failure.
     *
     * @param error the error of the failure
     * @return the matching driver constant, or {@link DiwanCoreErrorCode#UNKNOWN} when the failure has
     *     no code of its own
     * @throws NullPointerException if {@code error} is {@code null}
     */
    static ErrorCode driverCodeOf(DiwanError error) {
        Objects.requireNonNull(error, "error");
        return forDriverCode(error.code()).map(ErrorCode.class::cast).orElse(DiwanCoreErrorCode.UNKNOWN);
    }
}
