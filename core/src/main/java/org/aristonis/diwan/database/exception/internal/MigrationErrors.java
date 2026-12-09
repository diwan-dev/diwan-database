// --- about start ---
// desc: Builds the migration errors: lock failures, name and batch rules, checksum rules and
//   table fit.
// outline: missingDigestAlgorithm, checksumsUnsupported, invalidLockWait,
//   migrationLockAlreadyHeld, migrationLockFailed, migrationLockTimeout
// --- about end ---
package org.aristonis.diwan.database.exception.internal;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;

/**
 * Builds the migration errors: lock failures, name and batch rules, checksum rules and a
 * migrations table that does not fit.
 *
 * <p>Each method returns the error so the caller writes {@code throw MigrationErrors.x(...)}.
 */
@Internal
public final class MigrationErrors {

    private MigrationErrors() {
    }

    private static DiwanDatabaseException build(DiwanDatabaseErrorCode code, String message,
            Map<String, Object> context, Throwable cause) {
        return DiwanDatabaseException.of(code, message, context, cause);
    }

    private static Map<String, Object> none() {
        return Collections.<String, Object>emptyMap();
    }

    private static Map<String, Object> of(String key, Object value) {
        Map<String, Object> context = new LinkedHashMap<String, Object>();
        context.put(key, value);
        return context;
    }

    private static Map<String, Object> of(String key1, Object value1, String key2, Object value2) {
        Map<String, Object> context = of(key1, value1);
        context.put(key2, value2);
        return context;
    }

    /**
     * Builds the error for the runtime having no SHA-256.
     *
     * @param message the description of the problem
     * @param cause the failure that led to this one
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException missingDigestAlgorithm(String message, Throwable cause) {
        return build(DiwanDatabaseErrorCode.MISSING_DIGEST_ALGORITHM, message, none(), cause);
    }

    /**
     * Builds the error for a repository that keeps no checksums.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException checksumsUnsupported(String message) {
        return build(DiwanDatabaseErrorCode.CHECKSUMS_UNSUPPORTED, message, none(), null);
    }

    /**
     * Builds the error for a lock wait that is out of range.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidLockWait(String message) {
        return build(DiwanDatabaseErrorCode.INVALID_LOCK_WAIT, message, none(), null);
    }

    /**
     * Builds the error for a lock object that is already held.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException migrationLockAlreadyHeld(String message) {
        return build(DiwanDatabaseErrorCode.MIGRATION_LOCK_ALREADY_HELD, message, none(), null);
    }

    /**
     * Builds the error for a lock file that could not be taken.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException migrationLockFailed(String message) {
        return build(DiwanDatabaseErrorCode.MIGRATION_LOCK_FAILED, message, none(), null);
    }

    /**
     * Builds the error for a lock file that could not be taken.
     *
     * @param message the description of the problem
     * @param cause the failure that led to this one
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException migrationLockFailed(String message, Throwable cause) {
        return build(DiwanDatabaseErrorCode.MIGRATION_LOCK_FAILED, message, none(), cause);
    }

    /**
     * Builds the error for a wait for the lock that was interrupted.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException migrationLockInterrupted(String message) {
        return build(DiwanDatabaseErrorCode.MIGRATION_LOCK_INTERRUPTED, message, none(), null);
    }

    /**
     * Builds the error for a wait for the lock that was interrupted.
     *
     * @param message the description of the problem
     * @param cause the failure that led to this one
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException migrationLockInterrupted(String message, Throwable cause) {
        return build(DiwanDatabaseErrorCode.MIGRATION_LOCK_INTERRUPTED, message, none(), cause);
    }

    /**
     * Builds the error for a lock file that could not be released.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException migrationLockReleaseFailed(String message) {
        return build(DiwanDatabaseErrorCode.MIGRATION_LOCK_RELEASE_FAILED, message, none(), null);
    }

    /**
     * Builds the error for a lock file that could not be released.
     *
     * @param message the description of the problem
     * @param cause the failure that led to this one
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException migrationLockReleaseFailed(String message, Throwable cause) {
        return build(DiwanDatabaseErrorCode.MIGRATION_LOCK_RELEASE_FAILED, message, none(), cause);
    }

    /**
     * Builds the error for another process holding the lock past the wait.
     *
     * @param message the description of the problem
     * @param waitMillis the wait that ran out, in milliseconds
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException migrationLockTimeout(String message, long waitMillis) {
        return build(DiwanDatabaseErrorCode.MIGRATION_LOCK_TIMEOUT, message, of("waitMillis", waitMillis), null);
    }

    /**
     * Builds the error for a session that no longer held the advisory lock at release.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException migrationLockLost(String message) {
        return build(DiwanDatabaseErrorCode.MIGRATION_LOCK_LOST, message, none(), null);
    }

    /**
     * Builds the error for the hint that a pool may drop the lock session.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException migrationLockPoolHint(String message) {
        return build(DiwanDatabaseErrorCode.MIGRATION_LOCK_POOL_HINT, message, none(), null);
    }

    /**
     * Builds the error for fresh() called on a grouped migrator.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException freshRefusedWithGroup(String message) {
        return build(DiwanDatabaseErrorCode.FRESH_REFUSED_WITH_GROUP, message, none(), null);
    }

    /**
     * Builds the error for rollback steps below 1.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidSteps(String message) {
        return build(DiwanDatabaseErrorCode.INVALID_STEPS, message, none(), null);
    }

    /**
     * Builds the error for migrations started inside an open transaction.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException migrationInTransaction(String message) {
        return build(DiwanDatabaseErrorCode.MIGRATION_IN_TRANSACTION, message, none(), null);
    }

    /**
     * Builds the error for a connection added twice to the migrator.
     *
     * @param message the description of the problem
     * @param connection the connection name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException duplicateConnectionName(String message, String connection) {
        return build(DiwanDatabaseErrorCode.DUPLICATE_CONNECTION_NAME, message, of("connection", connection), null);
    }

    /**
     * Builds the error for two migrations that share a name.
     *
     * @param message the description of the problem
     * @param migration the migration name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException duplicateMigrationName(String message, String migration) {
        return build(DiwanDatabaseErrorCode.DUPLICATE_MIGRATION_NAME, message, of("migration", migration), null);
    }

    /**
     * Builds the error for a migration that names a connection the migrator lacks.
     *
     * @param message the description of the problem
     * @param migration the migration name
     * @param connection the connection name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException unknownMigrationConnection(String message, String migration, String connection) {
        return build(DiwanDatabaseErrorCode.UNKNOWN_MIGRATION_CONNECTION, message, of("migration", migration, "connection", connection), null);
    }

    /**
     * Builds the error for a batch number below 1.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidBatch(String message) {
        return build(DiwanDatabaseErrorCode.INVALID_BATCH, message, none(), null);
    }

    /**
     * Builds the error for a migration name already recorded in another group.
     *
     * @param message the description of the problem
     * @param migration the migration name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException migrationAlreadyRecorded(String message, String migration) {
        return build(DiwanDatabaseErrorCode.MIGRATION_ALREADY_RECORDED, message, of("migration", migration), null);
    }

    /**
     * Builds the error for a migration name already recorded in another group.
     *
     * @param message the description of the problem
     * @param migration the migration name
     * @param cause the failure that led to this one
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException migrationAlreadyRecorded(String message, String migration, Throwable cause) {
        return build(DiwanDatabaseErrorCode.MIGRATION_ALREADY_RECORDED, message, of("migration", migration), cause);
    }

    /**
     * Builds the error for a migrations table that lacks a needed column.
     *
     * @param message the description of the problem
     * @param table the migrations table name
     * @param column the missing column
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException migrationsTableOutdated(String message, String table, String column) {
        return build(DiwanDatabaseErrorCode.MIGRATIONS_TABLE_OUTDATED, message, of("table", table, "column", column), null);
    }

    /**
     * Builds the error for a migrations table that lacks a needed column.
     *
     * @param message the description of the problem
     * @param table the migrations table name
     * @param column the missing column
     * @param cause the failure that led to this one
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException migrationsTableOutdated(String message, String table, String column, Throwable cause) {
        return build(DiwanDatabaseErrorCode.MIGRATIONS_TABLE_OUTDATED, message, of("table", table, "column", column), cause);
    }

    /**
     * Builds the error for a migrations table that holds unusable content.
     *
     * @param message the description of the problem
     * @param table the migrations table name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException migrationsTableUnreadable(String message, String table) {
        return build(DiwanDatabaseErrorCode.MIGRATIONS_TABLE_UNREADABLE, message, of("table", table), null);
    }

    /**
     * Builds the error for a migration name that is blank, too long or has control characters.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidMigrationName(String message) {
        return build(DiwanDatabaseErrorCode.INVALID_MIGRATION_NAME, message, none(), null);
    }

    /**
     * Builds the error for a migrations table name that breaks the pattern.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidMigrationsTableName(String message) {
        return build(DiwanDatabaseErrorCode.INVALID_MIGRATIONS_TABLE_NAME, message, none(), null);
    }

    /**
     * Builds the error for a group name that breaks the pattern.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidMigrationGroupName(String message) {
        return build(DiwanDatabaseErrorCode.INVALID_MIGRATION_GROUP_NAME, message, none(), null);
    }

    /**
     * Builds the error for a migration that declared a bad checksum.
     *
     * @param message the description of the problem
     * @param migration the migration name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidMigrationChecksum(String message, String migration) {
        return build(DiwanDatabaseErrorCode.INVALID_MIGRATION_CHECKSUM, message, of("migration", migration), null);
    }
}
