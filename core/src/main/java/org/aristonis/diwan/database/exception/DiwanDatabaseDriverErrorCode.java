// --- about start ---
// desc: The error codes of failures a database driver reports, in the diwan.database namespace.
// outline: namespace, caseName, kind, contextKeys, dwnCode, forDwnCode, driverCodeOf
// --- about end ---
package org.aristonis.diwan.database.exception;

import java.util.Collections;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.aristonis.diwan.contracts.error.DiwanCoreErrorCode;
import org.aristonis.diwan.contracts.error.ErrorCode;
import org.aristonis.diwan.contracts.error.ErrorKind;

/**
 * The error codes of failures reported by a database driver, in the {@code diwan.database}
 * namespace.
 *
 * <p>Each constant stands for one {@code DWN-} code of {@link DiwanError} and returns it from
 * {@link #dwnCode()}. A driver failure that has no such code reports {@code diwan.core.UNKNOWN}
 * instead. These codes are thrown as {@link DiwanDatabaseDriverException}; the codes of Diwan's own
 * checks are in {@link DiwanDatabaseErrorCode}.
 *
 * <p>A shipped code (its name, kind and context keys) changes or goes away only on purpose, as a
 * breaking change, and a removed code is never reused. New codes are added at the end. The list
 * grows with each release, so a {@code switch} over it needs a default branch.
 */
public enum DiwanDatabaseDriverErrorCode implements ErrorCode {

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
    QUERY_CANCELLED(ErrorKind.USAGE, "DWN-QRY-0001"),
    /**
     * The database refused a value by its shape or size; kind DATA, no context keys, driver code
     * {@code DWN-DAT-0001}.
     */
    DATA_EXCEPTION(ErrorKind.DATA, "DWN-DAT-0001"),
    /**
     * The database or connection is read-only and refused a write; kind ENVIRONMENT, no context
     * keys, driver code {@code DWN-ACC-0001}.
     */
    READ_ONLY(ErrorKind.ENVIRONMENT, "DWN-ACC-0001"),
    /**
     * The database ran out of memory, disk space or another resource; kind ENVIRONMENT, no context
     * keys, driver code {@code DWN-RES-0001}.
     */
    INSUFFICIENT_RESOURCES(ErrorKind.ENVIRONMENT, "DWN-RES-0001"),
    /**
     * A lock was not available in time; kind TRANSIENT, no context keys, driver code
     * {@code DWN-TXN-0002}.
     */
    LOCK_WAIT_TIMEOUT(ErrorKind.TRANSIENT, "DWN-TXN-0002"),
    /**
     * The role or connection lacks the permission for the statement; kind CONFIG, no context keys,
     * driver code {@code DWN-ACC-0002}.
     */
    ACCESS_DENIED(ErrorKind.CONFIG, "DWN-ACC-0002"),
    /**
     * The storage under the database failed while reading or writing; kind ENVIRONMENT, no context
     * keys, driver code {@code DWN-STO-0001}.
     */
    IO_ERROR(ErrorKind.ENVIRONMENT, "DWN-STO-0001"),
    /**
     * The database file is damaged or is not a database file; kind ENVIRONMENT, no context keys,
     * driver code {@code DWN-STO-0002}.
     */
    CORRUPTION(ErrorKind.ENVIRONMENT, "DWN-STO-0002"),
    /**
     * No connection could be handed out in time, so no statement ran; usually the server or the pool
     * is full, and a slow or unreachable server can look the same at first; kind TRANSIENT, no context
     * keys, driver code {@code DWN-CNX-0002}.
     */
    CONNECTION_UNAVAILABLE(ErrorKind.TRANSIENT, "DWN-CNX-0002");

    private static final String NAMESPACE = "diwan.database";

    private final ErrorKind kind;
    private final String dwnCode;

    DiwanDatabaseDriverErrorCode(ErrorKind kind, String dwnCode) {
        this.kind = kind;
        this.dwnCode = dwnCode;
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
        return Collections.emptySet();
    }

    /**
     * Returns the {@link DiwanError} code this constant stands for.
     *
     * @return the code such as {@code DWN-CST-0001}; never null
     */
    public String dwnCode() {
        return dwnCode;
    }

    /**
     * Finds the constant for a {@code DWN-} code.
     *
     * @param dwnCode the code of a {@link DiwanError}
     * @return the constant, or an empty optional for {@code DWN-UNK-0000} or any other text
     */
    static Optional<DiwanDatabaseDriverErrorCode> forDwnCode(String dwnCode) {
        for (DiwanDatabaseDriverErrorCode candidate : values()) {
            if (candidate.dwnCode.equals(dwnCode)) {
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
        return forDwnCode(error.code()).map(ErrorCode.class::cast).orElse(DiwanCoreErrorCode.UNKNOWN);
    }
}
