// --- about start ---
// desc: Builds the errors of the connection, transaction, cursor and session layers.
// outline: unsupportedByDriver, transactionRequired, cursorClosed, cursorAlreadyOpen,
//   cursorAlreadyIterated, dialectModuleMissing, dialectProviderFailed,
//   dialectWithoutJdbcDriver, invalidConfig, transactionAlreadyActive
// --- about end ---
package org.aristonis.diwan.database.exception.internal;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.exception.DatabaseConfigException;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;

/**
 * Builds the errors of the connection, transaction, cursor and session layers.
 *
 * <p>Every method returns the exception for the caller to throw, so a throw site reads
 * {@code throw ConnectionErrors.sessionClosed(message)}. The message stays with the call site; the
 * code and the context keys come from {@link DiwanDatabaseErrorCode}. Not part of the public API.
 */
@Internal
public final class ConnectionErrors {

    private ConnectionErrors() {
    }

    /**
     * Builds the error for an operation the driver, grammar or connection cannot perform.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException unsupportedByDriver(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.UNSUPPORTED_BY_DRIVER, message, Collections.emptyMap());
    }

    /**
     * Builds the error for a feature the server version is too old, or unreadable, to support.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException unsupportedServerVersion(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.UNSUPPORTED_SERVER_VERSION, message, Collections.emptyMap());
    }

    /**
     * Builds the error for a joined transaction asked from a connection that is not the root.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException joinedTransactionUnsupported(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.JOINED_TRANSACTION_UNSUPPORTED, message, Collections.emptyMap());
    }

    /**
     * Builds the error for a cursor asked while the connection only pretends.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException unsupportedInPretendMode(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.UNSUPPORTED_IN_PRETEND_MODE, message, Collections.emptyMap());
    }

    /**
     * Builds the error for a transaction begun by hand on a session connection.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException transactionApiNotAvailableInSession(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.TRANSACTION_API_NOT_AVAILABLE_IN_SESSION, message, Collections.emptyMap());
    }

    /**
     * Builds the error for a transaction begun while one is open.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException transactionAlreadyActive(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.TRANSACTION_ALREADY_ACTIVE,
                message,
                Collections.emptyMap());
    }

    /**
     * Builds the error for a call that needs an open transaction when none is open.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException transactionRequired(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.TRANSACTION_REQUIRED, message, Collections.emptyMap());
    }

    /**
     * Builds the error for a one-pass cursor iterated a second time.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException cursorAlreadyIterated(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.CURSOR_ALREADY_ITERATED, message, Collections.emptyMap());
    }

    /**
     * Builds the error for a cursor used after it was closed.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException cursorClosed(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.CURSOR_CLOSED, message, Collections.emptyMap());
    }

    /**
     * Builds the error for a statement run while a cursor is open on the connection.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException cursorAlreadyOpen(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.CURSOR_ALREADY_OPEN, message, Collections.emptyMap());
    }

    /**
     * Builds the error for a connection, scope, session or recorder used after its callback ended.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException callbackConnectionEnded(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.CALLBACK_CONNECTION_ENDED, message, Collections.emptyMap());
    }

    /**
     * Builds the error for a bindings list or array that is null.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException nullBindings(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.NULL_BINDINGS, message, Collections.emptyMap());
    }

    /**
     * Builds the error for a binding value of a type the driver cannot bind.
     *
     * @param message the message, without row values or user data
     * @param bindingType the class name of the value
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException unsupportedBindingType(String message, String bindingType) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("bindingType", bindingType);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.UNSUPPORTED_BINDING_TYPE, message, context);
    }

    /**
     * Builds the error for lock wait, isolation or read-only set on a nested transaction.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException transactionSettingsNotOutermost(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.TRANSACTION_SETTINGS_NOT_OUTERMOST, message, Collections.emptyMap());
    }

    /**
     * Builds the error for settings changed in a transaction Diwan did not begin.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException externalTransactionSettings(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.EXTERNAL_TRANSACTION_SETTINGS, message, Collections.emptyMap());
    }

    /**
     * Builds the error for a column that is absent from the row.
     *
     * @param message the message, without row values or user data
     * @param column the column name that was asked
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException columnNotInRow(String message, String column) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("column", column);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.COLUMN_NOT_IN_ROW, message, context);
    }

    /**
     * Builds the error for a row value that does not fit the asked number type.
     *
     * @param message the message, without row values or user data
     * @param column the column name that was asked
     * @param expectedType the simple name of the type that was asked
     * @param cause the failure that led to this one
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException rowValueOutOfRange(
            String message,
            String column,
            String expectedType,
            Throwable cause) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("column", column);
        context.put("expectedType", expectedType);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.ROW_VALUE_OUT_OF_RANGE, message, context, cause);
    }

    /**
     * Builds the error for a row value that is not of the asked type.
     *
     * @param message the message, without row values or user data
     * @param column the column name that was asked
     * @param actualType the class name the value holds
     * @param expectedType the class name that was asked
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException rowValueTypeMismatch(
            String message,
            String column,
            String actualType,
            String expectedType) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("column", column);
        context.put("actualType", actualType);
        context.put("expectedType", expectedType);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.ROW_VALUE_TYPE_MISMATCH, message, context);
    }

    /**
     * Builds the error for a concurrency failure that carried no driver cause.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException concurrencyCauseMissing(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.CONCURRENCY_CAUSE_MISSING, message, Collections.emptyMap());
    }

    /**
     * Builds the error for a statement run after a failed statement aborted the transaction.
     *
     * @param message the message, without row values or user data
     * @param cause the failed statement's error, or {@code null} for none
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException transactionAborted(String message, Throwable cause) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.TRANSACTION_ABORTED, message, Collections.emptyMap(), cause);
    }

    /**
     * Builds the error for a transaction that can only roll back.
     *
     * @param message the message, without row values or user data
     * @param cause the failure that marked it, or {@code null} for none
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException transactionRollbackOnly(String message, Throwable cause) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.TRANSACTION_ROLLBACK_ONLY, message, Collections.emptyMap(), cause);
    }

    /**
     * Builds the error for an after-commit callback registered in a transaction Diwan does not own.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException afterCommitInExternalTransaction(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.AFTER_COMMIT_IN_EXTERNAL_TRANSACTION, message, Collections.emptyMap());
    }

    /**
     * Builds the error for a scope begun while an inner scope is still open.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException innerScopeStillOpen(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.INNER_SCOPE_STILL_OPEN, message, Collections.emptyMap());
    }

    /**
     * Builds the error for the root connection used inside its own transaction.
     *
     * @param message the message, without row values or user data
     * @param connection the connection name
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException rootConnectionInTransaction(String message, String connection) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("connection", connection);
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.ROOT_CONNECTION_IN_TRANSACTION, message, context);
    }

    /**
     * Builds the error for a commit or rollback callback registered on a session connection while
     * its own transaction runs.
     *
     * @param message the message, without row values or user data
     * @param connection the connection name
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException callbackOnWrongConnection(String message, String connection) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("connection", connection);
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.CALLBACK_ON_WRONG_CONNECTION, message, context);
    }

    /**
     * Builds the error for a thread that already has a bound transaction.
     *
     * @param message the message, without row values or user data
     * @param connection the connection name
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException transactionAlreadyBound(String message, String connection) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("connection", connection);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.TRANSACTION_ALREADY_BOUND, message, context);
    }

    /**
     * Builds the error for a session that sits inside a transaction Diwan does not own.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException externalTransactionActive(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.EXTERNAL_TRANSACTION_ACTIVE, message, Collections.emptyMap());
    }

    /**
     * Builds the error for a session used after it was closed.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException sessionClosed(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.SESSION_CLOSED, message, Collections.emptyMap());
    }

    /**
     * Builds the error for a savepoint name that fails the format.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException invalidSavepointName(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.INVALID_SAVEPOINT_NAME, message, Collections.emptyMap());
    }

    /**
     * Builds the error for a savepoint name that is already used.
     *
     * @param message the message, without row values or user data
     * @param savepoint the savepoint name
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException savepointAlreadyExists(String message, String savepoint) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("savepoint", savepoint);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.SAVEPOINT_ALREADY_EXISTS, message, context);
    }

    /**
     * Builds the error for a savepoint name that does not exist.
     *
     * @param message the message, without row values or user data
     * @param savepoint the savepoint name
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException savepointNotFound(String message, String savepoint) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("savepoint", savepoint);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.SAVEPOINT_NOT_FOUND, message, context);
    }

    /**
     * Builds the error for an isolation level that has no mapping.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException unhandledIsolationLevel(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.UNHANDLED_ISOLATION_LEVEL, message, Collections.emptyMap());
    }

    /**
     * Builds the error for a checked throwable that reached the end of a transaction.
     *
     * @param message the message, without row values or user data
     * @param cause the failure that led to this one, the checked throwable
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException unexpectedCheckedFailure(String message, Throwable cause) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.UNEXPECTED_CHECKED_FAILURE, message, Collections.emptyMap(), cause);
    }

    /**
     * Builds the error for a connection name that is not configured or registered.
     *
     * @param message the message, without row values or user data
     * @param connection the connection name
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException unknownConnection(String message, String connection) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("connection", connection);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.UNKNOWN_CONNECTION, message, context);
    }

    /**
     * Builds the error for a blank connection name.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException invalidConnectionName(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.INVALID_CONNECTION_NAME, message, Collections.emptyMap());
    }

    /**
     * Builds the error for an event transaction level that is out of range.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException invalidTransactionLevel(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.INVALID_TRANSACTION_LEVEL, message, Collections.emptyMap());
    }

    /**
     * Builds the error for a negative event duration.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException invalidDuration(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.INVALID_DURATION, message, Collections.emptyMap());
    }

    /**
     * Builds the error for a query log limit below 1.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException invalidQueryLogLimit(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.INVALID_QUERY_LOG_LIMIT, message, Collections.emptyMap());
    }

    /**
     * Builds the error for a transaction phase a switch has no case for.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException unhandledTransactionPhase(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.UNHANDLED_TRANSACTION_PHASE, message, Collections.emptyMap());
    }

    /**
     * Builds the error for a builder whose driver source was set twice.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException driverSourceAlreadySet(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.DRIVER_SOURCE_ALREADY_SET, message, Collections.emptyMap());
    }

    /**
     * Builds the error for a table prefix with illegal characters.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException invalidTablePrefix(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.INVALID_TABLE_PREFIX, message, Collections.emptyMap());
    }

    /**
     * Builds the error for a builder that has no connection name.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException connectionNameRequired(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.CONNECTION_NAME_REQUIRED, message, Collections.emptyMap());
    }

    /**
     * Builds the error for a builder that has no driver source.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException driverSourceRequired(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.DRIVER_SOURCE_REQUIRED, message, Collections.emptyMap());
    }

    /**
     * Builds the error for an attempt count that is out of range.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException invalidAttempts(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.INVALID_ATTEMPTS, message, Collections.emptyMap());
    }

    /**
     * Builds the error for a result the driver returned that Diwan cannot use, such as a value of the wrong shape or type.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException unexpectedDriverResult(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.UNEXPECTED_DRIVER_RESULT, message, Collections.emptyMap());
    }

    /**
     * Builds the error for a result the driver returned that Diwan cannot use, such as a value of the wrong shape or type.
     *
     * @param message the message, without row values or user data
     * @param cause the failure that led to this one, for example a number parsing error
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException unexpectedDriverResult(String message, Throwable cause) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.UNEXPECTED_DRIVER_RESULT, message, Collections.emptyMap(), cause);
    }

    /**
     * Builds the error for a statement that got more or fewer values than it has placeholders.
     *
     * @param message the message, without row values or user data
     * @param expected the number of placeholders in the statement
     * @param actual the number of values given
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException bindingCountMismatch(String message, int expected,
            int actual) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("expected", expected);
        context.put("actual", actual);
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.BINDING_COUNT_MISMATCH, message, context);
    }

    /**
     * Builds the error for two columns of one result that share a label.
     *
     * @param message the message, without row values or user data
     * @param column the repeated label
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException duplicateColumnLabel(String message, String column) {
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.DUPLICATE_COLUMN_LABEL, message,
                Collections.singletonMap("column", column));
    }

    /**
     * Builds the error for a supported database whose dialect module is not on the class path.
     *
     * @param message the message, naming the artifact to add
     * @param database the database product name
     * @param artifact the artifact to add to the class path
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException dialectModuleMissing(String message, String database, String artifact) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("database", database);
        context.put("artifact", artifact);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.DIALECT_MODULE_MISSING, message, context);
    }

    /**
     * Builds the error for a dialect provider that failed to load.
     *
     * @param message the message, without user data
     * @param provider the class name of the provider
     * @param cause the failure that led to this one
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException dialectProviderFailed(String message, String provider, Throwable cause) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("provider", provider);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.DIALECT_PROVIDER_FAILED, message, context, cause);
    }

    /**
     * Builds the error for a dialect set on a connection that uses a non-JDBC driver.
     *
     * @param message the message, without user data
     * @return the error, ready to throw
     */
    @Internal
    public static DiwanDatabaseException dialectWithoutJdbcDriver(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.DIALECT_WITHOUT_JDBC_DRIVER, message, Collections.emptyMap());
    }

    /**
     * Builds the error for a wrong setting of a connection, as {@code Config key [<key>] <reason>}.
     *
     * @param connection the connection name
     * @param key the full config key
     * @param reason what is wrong, never containing a config value
     * @return the error, ready to throw
     */
    @Internal
    public static DatabaseConfigException invalidConfig(
            String connection, String key, String reason) {
        return new DatabaseConfigException("Config key [" + key + "] " + reason, connection, key);
    }
}
