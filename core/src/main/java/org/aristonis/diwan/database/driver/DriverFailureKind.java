// --- about start ---
// desc: Classifies a driver failure so the core can react without knowing the database.
// outline: UNIQUE_VIOLATION, CONCURRENCY, FOREIGN_KEY_VIOLATION, CANCELLED, CONNECTION_LOST,
//   COMMIT_OUTCOME_UNKNOWN, CHECK_VIOLATION, NOT_NULL_VIOLATION, DATA_EXCEPTION, READ_ONLY,
//   INSUFFICIENT_RESOURCES, LOCK_WAIT_TIMEOUT, ACCESS_DENIED, IO_ERROR, CORRUPTION,
//   CONNECTION_UNAVAILABLE
// --- about end ---
package org.aristonis.diwan.database.driver;

import org.aristonis.diwan.database.exception.DriverException;

/**
 * Classifies a {@link DriverException} so the core can react without knowing the database.
 *
 * <p>Only the driver can decide the kind, because only it knows its database's SQL states and
 * vendor codes.
 *
 * <p>Constants may be added in later versions. A driver reports only the constants it knows, and
 * callers must tolerate constants they do not know.
 */
public enum DriverFailureKind {

    /** Marks a failure caused by a unique or primary key constraint violation. */
    UNIQUE_VIOLATION,

    /**
     * Marks a deadlock, a serialization failure, a busy or locked database, or a lock that was not
     * available in time (PostgreSQL {@code lock_timeout} or {@code NOWAIT}), so each retry may wait
     * that timeout again.
     *
     * <p>A failure of this kind raised by a statement or savepoint command on the transaction's own
     * session is retryable at the outermost transaction. A failure raised by
     * {@link DriverSession#commit()} is not retried, whatever its kind, because the commit may
     * have landed, except a serialization failure with SQLSTATE 40001, after which the server has
     * already rolled back; a driver must not report a connection lost during a commit as this kind.
     */
    CONCURRENCY,

    /** Marks a failure caused by a foreign key constraint violation. */
    FOREIGN_KEY_VIOLATION,

    /** Marks a statement the database cancelled, such as one that ran past a statement timeout. */
    CANCELLED,

    /**
     * Marks a failure that ended the connection: a network failure, or the server shutting down.
     *
     * <p>Outside a transaction, a read whose SQL starts with {@code SELECT}, a cursor open of such a
     * read, and the {@code BEGIN} that starts a transaction run once more on a fresh connection. A
     * write is never run again, and nothing inside a transaction is. The session that saw the
     * failure is dropped rather than handed back. It says nothing about whether a commit in flight
     * landed: after a lost connection during a commit, check the data before repeating the work.
     */
    CONNECTION_LOST,

    /**
     * Marks a commit whose connection was lost before the database answered, so the work may or may
     * not have been committed.
     *
     * <p>Never retried by the library. Check the data before repeating the work; repeating it blindly
     * can apply it twice.
     */
    COMMIT_OUTCOME_UNKNOWN,

    /** Marks a failure caused by a check constraint violation. */
    CHECK_VIOLATION,

    /** Marks a failure caused by a {@code NOT NULL} constraint violation. */
    NOT_NULL_VIOLATION,

    /**
     * Marks a failure caused by a value the database refuses by its shape or size: too long, out of
     * range, divided by zero or of the wrong form.
     *
     * <p>Retrying the same data fails again, so the data has to change. Only a server-raised
     * PostgreSQL class 22 failure and the SQLite codes for a too-long or mismatched value report it.
     */
    DATA_EXCEPTION,

    /**
     * Marks a write the database refused because the connection or the database is read-only.
     *
     * <p>A retry does not help: the setting that makes the database read-only is outside the call.
     */
    READ_ONLY,

    /**
     * Marks a failure because the database ran out of a resource it needs, such as memory, disk space
     * or connection slots.
     *
     * <p>A retry does not help until the resource is freed. A server with no free connection slot also
     * carries {@link #CONNECTION_UNAVAILABLE}, and a later try may work then.
     */
    INSUFFICIENT_RESOURCES,

    /**
     * Marks a lock that was not available within the time the database allows, such as a busy
     * SQLite database after its busy timeout or a PostgreSQL {@code lock_timeout} or
     * {@code NOWAIT} refusal.
     *
     * <p>A failure of this kind also carries {@link #CONCURRENCY}, so the retry rules of that kind
     * apply to it unchanged. It stands apart so that a caller can tell a lock wait from a deadlock or
     * a serialization failure.
     */
    LOCK_WAIT_TIMEOUT,

    /**
     * Marks a statement refused because the role or the connection lacks the permission for it.
     *
     * <p>A retry does not help: the grants or the file permissions have to change.
     */
    ACCESS_DENIED,

    /**
     * Marks a failure of the storage under the database while it read or wrote, such as a disk
     * error.
     *
     * <p>A retry may fail again until the disk is checked; a damaged file is reported as
     * {@link #CORRUPTION}.
     */
    IO_ERROR,

    /**
     * Marks a database file or page that is damaged or is not a database file.
     *
     * <p>A retry does not help: restore the database from a backup.
     */
    CORRUPTION,

    /**
     * Marks a failure to get a connection because none could be handed out in time, so no statement
     * ran.
     *
     * <p>Usually the server or the pool is full, though a slow or unreachable server can look the
     * same at first. A later try may work. Diwan does not retry it by itself.
     */
    CONNECTION_UNAVAILABLE
}
