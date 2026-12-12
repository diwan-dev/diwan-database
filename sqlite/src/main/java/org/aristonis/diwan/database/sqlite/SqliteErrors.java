// --- about start ---
// desc: Builds the errors of the SQLite module for database files, table rebuilds and schema
//   changes.
// outline: inMemoryDatabaseHasNoFile, templateFileNotFound, invalidFilePath,
//   databaseFileFailed, foreignKeysRestoreFailed, autoIncrementPrimaryKeyConflict,
//   rawColumnWithoutDefinition, unsupportedSchemaChange
// --- about end ---
package org.aristonis.diwan.database.sqlite;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.contracts.error.ErrorCode;
import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;

/**
 * Builds the errors of the SQLite module: database files, table rebuilds and schema changes on an
 * existing table.
 *
 * <p>Each method returns the error so the caller writes {@code throw SqliteErrors.x(...)}.
 *
 * @apiNote Internal: for drivers in this library.
 */
@Internal
public final class SqliteErrors {

    private SqliteErrors() {
    }

    private static DiwanDatabaseException plain(ErrorCode code, String message) {
        return DiwanDatabaseException.of(code, message, Collections.<String, Object>emptyMap());
    }

    private static DiwanDatabaseException forTable(ErrorCode code, String message, String table) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("table", table);
        return DiwanDatabaseException.of(code, message, context);
    }

    private static DiwanDatabaseException forColumn(
            ErrorCode code, String message, String table, String column) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("table", table);
        context.put("column", column);
        return DiwanDatabaseException.of(code, message, context);
    }

    /**
     * Builds the error for a file operation asked of an in-memory database.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    static DiwanDatabaseException inMemoryDatabaseHasNoFile(String message) {
        return plain(SqliteErrorCode.IN_MEMORY_DATABASE_HAS_NO_FILE, message);
    }

    /**
     * Builds the error for a template database file that does not exist.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    static DiwanDatabaseException templateFileNotFound(String message) {
        return plain(SqliteErrorCode.TEMPLATE_FILE_NOT_FOUND, message);
    }

    /**
     * Builds the error for text that is not a valid file path.
     *
     * @param message the description of the problem
     * @param cause the path failure that led to this error
     * @return the error, ready to throw
     */
    static DiwanDatabaseException invalidFilePath(String message, Throwable cause) {
        return DiwanDatabaseException.of(
                SqliteErrorCode.INVALID_FILE_PATH, message, Collections.<String, Object>emptyMap(), cause);
    }

    /**
     * Builds the error for a database file that could not be created or deleted.
     *
     * @param message the description of the problem
     * @param cause the file failure that led to this error
     * @return the error, ready to throw
     */
    static DiwanDatabaseException databaseFileFailed(String message, Throwable cause) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.DATABASE_FILE_FAILED, message, Collections.<String, Object>emptyMap(), cause);
    }

    /**
     * Builds the error for foreign key enforcement that could not be switched back on.
     *
     * @param message the description of the problem
     * @param cause the failure that led to this error
     * @return the error, ready to throw
     */
    static DiwanDatabaseException foreignKeysRestoreFailed(String message, Throwable cause) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.FOREIGN_KEYS_RESTORE_FAILED,
                message,
                Collections.<String, Object>emptyMap(),
                cause);
    }

    /**
     * Builds the error for an auto-increment column that already is the primary key.
     *
     * @param message the description of the problem
     * @param table the name of the table
     * @return the error, ready to throw
     */
    static DiwanDatabaseException autoIncrementPrimaryKeyConflict(String message, String table) {
        return forTable(DiwanDatabaseErrorCode.AUTO_INCREMENT_PRIMARY_KEY_CONFLICT, message, table);
    }

    /**
     * Builds the error for a raw column that has no SQL.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    static DiwanDatabaseException rawColumnWithoutDefinition(String message) {
        return plain(DiwanDatabaseErrorCode.RAW_COLUMN_WITHOUT_DEFINITION, message);
    }

    /**
     * Builds the error for a table part that a rebuild cannot carry or rewrite.
     *
     * @param message the description of the problem
     * @param table the name of the table
     * @return the error, ready to throw
     */
    static DiwanDatabaseException unsupportedSchemaChange(String message, String table) {
        return forTable(DiwanDatabaseErrorCode.UNSUPPORTED_SCHEMA_CHANGE, message, table);
    }

    /**
     * Builds the error for a table to change that does not exist.
     *
     * @param message the description of the problem
     * @param table the name of the table
     * @return the error, ready to throw
     */
    static DiwanDatabaseException tableNotFound(String message, String table) {
        return forTable(DiwanDatabaseErrorCode.TABLE_NOT_FOUND, message, table);
    }

    /**
     * Builds the error for a column name that is taken.
     *
     * @param message the description of the problem
     * @param table the name of the table
     * @param column the name of the column
     * @return the error, ready to throw
     */
    static DiwanDatabaseException columnAlreadyExists(String message, String table, String column) {
        return forColumn(DiwanDatabaseErrorCode.COLUMN_ALREADY_EXISTS, message, table, column);
    }

    /**
     * Builds the error for a column that does not exist.
     *
     * @param message the description of the problem
     * @param table the name of the table
     * @param column the name of the column
     * @return the error, ready to throw
     */
    static DiwanDatabaseException columnNotFound(String message, String table, String column) {
        return forColumn(DiwanDatabaseErrorCode.COLUMN_NOT_FOUND, message, table, column);
    }

    /**
     * Builds the error for an auto-increment column that cannot be changed.
     *
     * @param message the description of the problem
     * @param table the name of the table
     * @param column the name of the column
     * @return the error, ready to throw
     */
    static DiwanDatabaseException autoIncrementColumnLocked(String message, String table, String column) {
        return forColumn(DiwanDatabaseErrorCode.AUTO_INCREMENT_COLUMN_LOCKED, message, table, column);
    }

    /**
     * Builds the error for a check name that is already used.
     *
     * @param message the description of the problem
     * @param table the name of the table
     * @return the error, ready to throw
     */
    static DiwanDatabaseException checkAlreadyExists(String message, String table) {
        return forTable(DiwanDatabaseErrorCode.CHECK_ALREADY_EXISTS, message, table);
    }

    /**
     * Builds the error for a check that does not exist.
     *
     * @param message the description of the problem
     * @param table the name of the table
     * @return the error, ready to throw
     */
    static DiwanDatabaseException checkNotFound(String message, String table) {
        return forTable(DiwanDatabaseErrorCode.CHECK_NOT_FOUND, message, table);
    }

    /**
     * Builds the error for a table that already has a primary key.
     *
     * @param message the description of the problem
     * @param table the name of the table
     * @return the error, ready to throw
     */
    static DiwanDatabaseException primaryKeyAlreadyExists(String message, String table) {
        return forTable(DiwanDatabaseErrorCode.PRIMARY_KEY_ALREADY_EXISTS, message, table);
    }

    /**
     * Builds the error for a table that has no primary key.
     *
     * @param message the description of the problem
     * @param table the name of the table
     * @return the error, ready to throw
     */
    static DiwanDatabaseException primaryKeyNotFound(String message, String table) {
        return forTable(DiwanDatabaseErrorCode.PRIMARY_KEY_NOT_FOUND, message, table);
    }

    /**
     * Builds the error for a foreign key that is not on the given columns.
     *
     * @param message the description of the problem
     * @param table the name of the table
     * @return the error, ready to throw
     */
    static DiwanDatabaseException foreignKeyNotFound(String message, String table) {
        return forTable(DiwanDatabaseErrorCode.FOREIGN_KEY_NOT_FOUND, message, table);
    }

    /**
     * Builds the error for an index that does not exist.
     *
     * @param message the description of the problem
     * @param table the name of the table
     * @return the error, ready to throw
     */
    static DiwanDatabaseException indexNotFound(String message, String table) {
        return forTable(DiwanDatabaseErrorCode.INDEX_NOT_FOUND, message, table);
    }

    /**
     * Builds the error for stored table SQL that the parser cannot read.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    static DiwanDatabaseException malformedTableDefinition(String message) {
        return plain(SqliteErrorCode.MALFORMED_TABLE_DEFINITION, message);
    }

    /**
     * Builds the error for a negative timeout.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidTimeout(String message) {
        return plain(DiwanDatabaseErrorCode.INVALID_TIMEOUT, message);
    }
}
