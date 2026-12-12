// --- about start ---
// desc: Builds the migration errors: name and batch rules, checksum rules and table fit.
// outline: missingDigestAlgorithm, checksumsUnsupported, freshRefusedWithGroup,
//   duplicateMigrationName, migrationAlreadyRecorded, seederCycle
// --- about end ---
package org.aristonis.diwan.database.migrations.internal;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.contracts.error.ErrorCode;
import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.migrations.MigrationErrorCode;

/**
 * Builds the migration errors: name and batch rules, checksum rules and a migrations table
 * that does not fit.
 *
 * <p>Each method returns the error so the caller writes {@code throw MigrationErrors.x(...)}.
 */
@Internal
public final class MigrationErrors {

    private MigrationErrors() {
    }

    private static DiwanDatabaseException build(ErrorCode code, String message,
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
        return build(MigrationErrorCode.MISSING_DIGEST_ALGORITHM, message, none(), cause);
    }

    /**
     * Builds the error for a repository that keeps no checksums.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException checksumsUnsupported(String message) {
        return build(MigrationErrorCode.CHECKSUMS_UNSUPPORTED, message, none(), null);
    }

    /**
     * Builds the error for fresh() called on a grouped migrator.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException freshRefusedWithGroup(String message) {
        return build(MigrationErrorCode.FRESH_REFUSED_WITH_GROUP, message, none(), null);
    }

    /**
     * Builds the error for rollback steps below 1.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidSteps(String message) {
        return build(MigrationErrorCode.INVALID_STEPS, message, none(), null);
    }

    /**
     * Builds the error for migrations started inside an open transaction.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException migrationInTransaction(String message) {
        return build(MigrationErrorCode.MIGRATION_IN_TRANSACTION, message, none(), null);
    }

    /**
     * Builds the error for a connection added twice to the migrator.
     *
     * @param message the description of the problem
     * @param connection the connection name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException duplicateConnectionName(String message, String connection) {
        return build(MigrationErrorCode.DUPLICATE_CONNECTION_NAME, message, of("connection", connection), null);
    }

    /**
     * Builds the error for two migrations that share a name.
     *
     * @param message the description of the problem
     * @param migration the migration name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException duplicateMigrationName(String message, String migration) {
        return build(MigrationErrorCode.DUPLICATE_MIGRATION_NAME, message, of("migration", migration), null);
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
        return build(MigrationErrorCode.UNKNOWN_MIGRATION_CONNECTION, message, of("migration", migration, "connection", connection), null);
    }

    /**
     * Builds the error for a batch number below 1.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidBatch(String message) {
        return build(MigrationErrorCode.INVALID_BATCH, message, none(), null);
    }

    /**
     * Builds the error for a migration name already recorded in another group.
     *
     * @param message the description of the problem
     * @param migration the migration name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException migrationAlreadyRecorded(String message, String migration) {
        return build(MigrationErrorCode.MIGRATION_ALREADY_RECORDED, message, of("migration", migration), null);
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
        return build(MigrationErrorCode.MIGRATION_ALREADY_RECORDED, message, of("migration", migration), cause);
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
        return build(MigrationErrorCode.MIGRATIONS_TABLE_OUTDATED, message, of("table", table, "column", column), null);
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
        return build(MigrationErrorCode.MIGRATIONS_TABLE_OUTDATED, message, of("table", table, "column", column), cause);
    }

    /**
     * Builds the error for a migrations table that holds unusable content.
     *
     * @param message the description of the problem
     * @param table the migrations table name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException migrationsTableUnreadable(String message, String table) {
        return build(MigrationErrorCode.MIGRATIONS_TABLE_UNREADABLE, message, of("table", table), null);
    }

    /**
     * Builds the error for a migration name that is blank, too long or has control characters.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidMigrationName(String message) {
        return build(MigrationErrorCode.INVALID_MIGRATION_NAME, message, none(), null);
    }

    /**
     * Builds the error for a migrations table name that breaks the pattern.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidMigrationsTableName(String message) {
        return build(MigrationErrorCode.INVALID_MIGRATIONS_TABLE_NAME, message, none(), null);
    }

    /**
     * Builds the error for a group name that breaks the pattern.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidMigrationGroupName(String message) {
        return build(MigrationErrorCode.INVALID_MIGRATION_GROUP_NAME, message, none(), null);
    }

    /**
     * Builds the error for a migration that declared a bad checksum.
     *
     * @param message the description of the problem
     * @param migration the migration name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidMigrationChecksum(String message, String migration) {
        return build(MigrationErrorCode.INVALID_MIGRATION_CHECKSUM, message, of("migration", migration), null);
    }

    /**
     * Builds the error for seeders that call each other in a cycle.
     *
     * @param message the description of the problem
     * @param seeder the seeder class name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException seederCycle(String message, String seeder) {
        return build(MigrationErrorCode.SEEDER_CYCLE, message, of("seeder", seeder), null);
    }
}
