// --- about start ---
// desc: Tests that connection errors build the matching code, kind and context.
// --- about end ---
package org.aristonis.diwan.database.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.contracts.error.ErrorKind;
import org.aristonis.diwan.database.exception.internal.ConnectionErrors;
import org.junit.jupiter.api.Test;

class ConnectionErrorsTest {

    private static void assertError(DiwanDatabaseException error, DiwanDatabaseErrorCode code, ErrorKind kind,
            Map<String, Object> context) {
        assertEquals(code, error.errorCode());
        assertEquals(kind, error.errorCode().kind());
        assertEquals(context, error.context());
        assertEquals("diwan.database." + code.name() + ": boom", error.getMessage());
    }

    @Test
    void unsupportedByDriverBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.unsupportedByDriver("boom");

        assertError(error, DiwanDatabaseErrorCode.UNSUPPORTED_BY_DRIVER, ErrorKind.USAGE, context);
    }

    @Test
    void unsupportedServerVersionBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.unsupportedServerVersion("boom");

        assertError(error, DiwanDatabaseErrorCode.UNSUPPORTED_SERVER_VERSION, ErrorKind.USAGE, context);
    }

    @Test
    void joinedTransactionUnsupportedBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.joinedTransactionUnsupported("boom");

        assertError(error, DiwanDatabaseErrorCode.JOINED_TRANSACTION_UNSUPPORTED, ErrorKind.USAGE, context);
    }

    @Test
    void unsupportedInPretendModeBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.unsupportedInPretendMode("boom");

        assertError(error, DiwanDatabaseErrorCode.UNSUPPORTED_IN_PRETEND_MODE, ErrorKind.USAGE, context);
    }

    @Test
    void transactionApiNotAvailableInSessionBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.transactionApiNotAvailableInSession("boom");

        assertError(error, DiwanDatabaseErrorCode.TRANSACTION_API_NOT_AVAILABLE_IN_SESSION, ErrorKind.USAGE, context);
    }

    @Test
    void transactionRequiredBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.transactionRequired("boom");

        assertError(error, DiwanDatabaseErrorCode.TRANSACTION_REQUIRED, ErrorKind.USAGE, context);
    }

    @Test
    void cursorAlreadyIteratedBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.cursorAlreadyIterated("boom");

        assertError(error, DiwanDatabaseErrorCode.CURSOR_ALREADY_ITERATED, ErrorKind.USAGE, context);
    }

    @Test
    void cursorClosedBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.cursorClosed("boom");

        assertError(error, DiwanDatabaseErrorCode.CURSOR_CLOSED, ErrorKind.USAGE, context);
    }

    @Test
    void cursorAlreadyOpenBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.cursorAlreadyOpen("boom");

        assertError(error, DiwanDatabaseErrorCode.CURSOR_ALREADY_OPEN, ErrorKind.USAGE, context);
    }

    @Test
    void callbackConnectionEndedBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.callbackConnectionEnded("boom");

        assertError(error, DiwanDatabaseErrorCode.CALLBACK_CONNECTION_ENDED, ErrorKind.USAGE, context);
    }

    @Test
    void nullBindingsBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.nullBindings("boom");

        assertError(error, DiwanDatabaseErrorCode.NULL_BINDINGS, ErrorKind.USAGE, context);
    }

    @Test
    void unsupportedBindingTypeBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("bindingType", "bindingType-value");
        DiwanDatabaseException error = ConnectionErrors.unsupportedBindingType("boom", "bindingType-value");

        assertError(error, DiwanDatabaseErrorCode.UNSUPPORTED_BINDING_TYPE, ErrorKind.USAGE, context);
    }

    @Test
    void transactionSettingsNotOutermostBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.transactionSettingsNotOutermost("boom");

        assertError(error, DiwanDatabaseErrorCode.TRANSACTION_SETTINGS_NOT_OUTERMOST, ErrorKind.USAGE, context);
    }

    @Test
    void externalTransactionSettingsBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.externalTransactionSettings("boom");

        assertError(error, DiwanDatabaseErrorCode.EXTERNAL_TRANSACTION_SETTINGS, ErrorKind.USAGE, context);
    }

    @Test
    void columnNotInRowBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("column", "column-value");
        DiwanDatabaseException error = ConnectionErrors.columnNotInRow("boom", "column-value");

        assertError(error, DiwanDatabaseErrorCode.COLUMN_NOT_IN_ROW, ErrorKind.USAGE, context);
    }

    @Test
    void rowValueTypeMismatchBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("column", "column-value");
        context.put("actualType", "actualType-value");
        context.put("expectedType", "expectedType-value");
        DiwanDatabaseException error = ConnectionErrors.rowValueTypeMismatch("boom", "column-value", "actualType-value", "expectedType-value");

        assertError(error, DiwanDatabaseErrorCode.ROW_VALUE_TYPE_MISMATCH, ErrorKind.USAGE, context);
    }

    @Test
    void rowValueOutOfRangeBuildsTheMatchingErrorKeepingTheCause() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("column", "column-value");
        context.put("expectedType", "Long");
        ArithmeticException cause = new ArithmeticException("overflow");
        DiwanDatabaseException error = ConnectionErrors.rowValueOutOfRange("boom", "column-value", "Long", cause);

        assertError(error, DiwanDatabaseErrorCode.ROW_VALUE_OUT_OF_RANGE, ErrorKind.DATA, context);
        assertSame(cause, error.getCause());
    }

    @Test
    void duplicateColumnLabelBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("column", "column-value");
        DiwanDatabaseException error =
                ConnectionErrors.duplicateColumnLabel("boom", "column-value");

        assertError(error, DiwanDatabaseErrorCode.DUPLICATE_COLUMN_LABEL, ErrorKind.USAGE,
                context);
    }

    @Test
    void bindingCountMismatchBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("expected", 2);
        context.put("actual", 1);
        DiwanDatabaseException error = ConnectionErrors.bindingCountMismatch("boom", 2, 1);

        assertError(error, DiwanDatabaseErrorCode.BINDING_COUNT_MISMATCH, ErrorKind.USAGE,
                context);
    }

    @Test
    void concurrencyCauseMissingBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.concurrencyCauseMissing("boom");

        assertError(error, DiwanDatabaseErrorCode.CONCURRENCY_CAUSE_MISSING, ErrorKind.INTERNAL, context);
    }

    @Test
    void transactionAbortedBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.transactionAborted("boom", null);

        assertError(error, DiwanDatabaseErrorCode.TRANSACTION_ABORTED, ErrorKind.USAGE, context);
    }

    @Test
    void transactionAbortedWithCauseBuildsTheMatchingError() {
        Throwable cause = new RuntimeException("root");
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.transactionAborted("boom", cause);

        assertError(error, DiwanDatabaseErrorCode.TRANSACTION_ABORTED, ErrorKind.USAGE, context);
        assertSame(cause, error.getCause());
    }

    @Test
    void transactionRollbackOnlyBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.transactionRollbackOnly("boom", null);

        assertError(error, DiwanDatabaseErrorCode.TRANSACTION_ROLLBACK_ONLY, ErrorKind.USAGE, context);
    }

    @Test
    void transactionRollbackOnlyWithCauseBuildsTheMatchingError() {
        Throwable cause = new RuntimeException("root");
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.transactionRollbackOnly("boom", cause);

        assertError(error, DiwanDatabaseErrorCode.TRANSACTION_ROLLBACK_ONLY, ErrorKind.USAGE, context);
        assertSame(cause, error.getCause());
    }

    @Test
    void afterCommitInExternalTransactionBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.afterCommitInExternalTransaction("boom");

        assertError(error, DiwanDatabaseErrorCode.AFTER_COMMIT_IN_EXTERNAL_TRANSACTION, ErrorKind.USAGE, context);
    }

    @Test
    void innerScopeStillOpenBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.innerScopeStillOpen("boom");

        assertError(error, DiwanDatabaseErrorCode.INNER_SCOPE_STILL_OPEN, ErrorKind.USAGE, context);
    }

    @Test
    void rootConnectionInTransactionBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("connection", "connection-value");
        DiwanDatabaseException error = ConnectionErrors.rootConnectionInTransaction("boom", "connection-value");

        assertError(error, DiwanDatabaseErrorCode.ROOT_CONNECTION_IN_TRANSACTION, ErrorKind.USAGE, context);
    }

    @Test
    void callbackOnWrongConnectionBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("connection", "connection-value");
        DiwanDatabaseException error = ConnectionErrors.callbackOnWrongConnection("boom", "connection-value");

        assertError(error, DiwanDatabaseErrorCode.CALLBACK_ON_WRONG_CONNECTION, ErrorKind.USAGE, context);
    }

    @Test
    void transactionAlreadyBoundBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("connection", "connection-value");
        DiwanDatabaseException error = ConnectionErrors.transactionAlreadyBound("boom", "connection-value");

        assertError(error, DiwanDatabaseErrorCode.TRANSACTION_ALREADY_BOUND, ErrorKind.USAGE, context);
    }

    @Test
    void externalTransactionActiveBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.externalTransactionActive("boom");

        assertError(error, DiwanDatabaseErrorCode.EXTERNAL_TRANSACTION_ACTIVE, ErrorKind.USAGE, context);
    }

    @Test
    void sessionClosedBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.sessionClosed("boom");

        assertError(error, DiwanDatabaseErrorCode.SESSION_CLOSED, ErrorKind.USAGE, context);
    }

    @Test
    void invalidSavepointNameBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.invalidSavepointName("boom");

        assertError(error, DiwanDatabaseErrorCode.INVALID_SAVEPOINT_NAME, ErrorKind.USAGE, context);
    }

    @Test
    void savepointAlreadyExistsBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("savepoint", "savepoint-value");
        DiwanDatabaseException error = ConnectionErrors.savepointAlreadyExists("boom", "savepoint-value");

        assertError(error, DiwanDatabaseErrorCode.SAVEPOINT_ALREADY_EXISTS, ErrorKind.USAGE, context);
    }

    @Test
    void savepointNotFoundBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("savepoint", "savepoint-value");
        DiwanDatabaseException error = ConnectionErrors.savepointNotFound("boom", "savepoint-value");

        assertError(error, DiwanDatabaseErrorCode.SAVEPOINT_NOT_FOUND, ErrorKind.USAGE, context);
    }

    @Test
    void unhandledIsolationLevelBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.unhandledIsolationLevel("boom");

        assertError(error, DiwanDatabaseErrorCode.UNHANDLED_ISOLATION_LEVEL, ErrorKind.INTERNAL, context);
    }

    @Test
    void unexpectedCheckedFailureWithCauseBuildsTheMatchingError() {
        Throwable cause = new RuntimeException("root");
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.unexpectedCheckedFailure("boom", cause);

        assertError(error, DiwanDatabaseErrorCode.UNEXPECTED_CHECKED_FAILURE, ErrorKind.INTERNAL, context);
        assertSame(cause, error.getCause());
    }

    @Test
    void unknownConnectionBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("connection", "connection-value");
        DiwanDatabaseException error = ConnectionErrors.unknownConnection("boom", "connection-value");

        assertError(error, DiwanDatabaseErrorCode.UNKNOWN_CONNECTION, ErrorKind.USAGE, context);
    }

    @Test
    void invalidConnectionNameBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.invalidConnectionName("boom");

        assertError(error, DiwanDatabaseErrorCode.INVALID_CONNECTION_NAME, ErrorKind.USAGE, context);
    }

    @Test
    void invalidTransactionLevelBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.invalidTransactionLevel("boom");

        assertError(error, DiwanDatabaseErrorCode.INVALID_TRANSACTION_LEVEL, ErrorKind.USAGE, context);
    }

    @Test
    void invalidDurationBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.invalidDuration("boom");

        assertError(error, DiwanDatabaseErrorCode.INVALID_DURATION, ErrorKind.USAGE, context);
    }

    @Test
    void invalidQueryLogLimitBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.invalidQueryLogLimit("boom");

        assertError(error, DiwanDatabaseErrorCode.INVALID_QUERY_LOG_LIMIT, ErrorKind.USAGE, context);
    }

    @Test
    void unhandledTransactionPhaseBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.unhandledTransactionPhase("boom");

        assertError(error, DiwanDatabaseErrorCode.UNHANDLED_TRANSACTION_PHASE, ErrorKind.INTERNAL, context);
    }

    @Test
    void driverSourceAlreadySetBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.driverSourceAlreadySet("boom");

        assertError(error, DiwanDatabaseErrorCode.DRIVER_SOURCE_ALREADY_SET, ErrorKind.USAGE, context);
    }

    @Test
    void invalidTablePrefixBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.invalidTablePrefix("boom");

        assertError(error, DiwanDatabaseErrorCode.INVALID_TABLE_PREFIX, ErrorKind.USAGE, context);
    }

    @Test
    void connectionNameRequiredBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.connectionNameRequired("boom");

        assertError(error, DiwanDatabaseErrorCode.CONNECTION_NAME_REQUIRED, ErrorKind.USAGE, context);
    }

    @Test
    void driverSourceRequiredBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.driverSourceRequired("boom");

        assertError(error, DiwanDatabaseErrorCode.DRIVER_SOURCE_REQUIRED, ErrorKind.USAGE, context);
    }

    @Test
    void invalidAttemptsBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.invalidAttempts("boom");

        assertError(error, DiwanDatabaseErrorCode.INVALID_ATTEMPTS, ErrorKind.USAGE, context);
    }

    @Test
    void unexpectedDriverResultBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.unexpectedDriverResult("boom");

        assertError(error, DiwanDatabaseErrorCode.UNEXPECTED_DRIVER_RESULT, ErrorKind.INTERNAL, context);
    }

    @Test
    void unexpectedDriverResultWithCauseBuildsTheMatchingError() {
        Throwable cause = new RuntimeException("root");
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.unexpectedDriverResult("boom", cause);

        assertError(error, DiwanDatabaseErrorCode.UNEXPECTED_DRIVER_RESULT, ErrorKind.INTERNAL, context);
        assertSame(cause, error.getCause());
    }

    @Test
    void dialectModuleMissingBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("database", "PostgreSQL");
        context.put("artifact", "diwan-database-pgsql");
        DiwanDatabaseException error =
                ConnectionErrors.dialectModuleMissing("boom", "PostgreSQL", "diwan-database-pgsql");

        assertError(error, DiwanDatabaseErrorCode.DIALECT_MODULE_MISSING, ErrorKind.CONFIG, context);
    }

    @Test
    void dialectProviderFailedBuildsTheMatchingError() {
        Throwable cause = new RuntimeException("root");
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("provider", "com.example.Provider");
        DiwanDatabaseException error = ConnectionErrors.dialectProviderFailed("boom", "com.example.Provider", cause);

        assertError(error, DiwanDatabaseErrorCode.DIALECT_PROVIDER_FAILED, ErrorKind.CONFIG, context);
        assertSame(cause, error.getCause());
    }

    @Test
    void dialectWithoutJdbcDriverBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.dialectWithoutJdbcDriver("boom");

        assertError(error, DiwanDatabaseErrorCode.DIALECT_WITHOUT_JDBC_DRIVER, ErrorKind.USAGE, context);
    }

    @Test
    void transactionAlreadyActiveBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ConnectionErrors.transactionAlreadyActive("boom");

        assertError(
                error,
                DiwanDatabaseErrorCode.TRANSACTION_ALREADY_ACTIVE,
                ErrorKind.USAGE,
                context);
    }
}
