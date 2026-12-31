// --- about start ---
// desc: Tests the context and kind attached to each SQLite error the package raises.
// --- about end ---
package org.aristonis.diwan.database.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.contracts.error.ErrorCode;
import org.aristonis.diwan.contracts.error.ErrorKind;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.Test;

class SqliteErrorsTest {

    private static final String MESSAGE = "the message";

    private static void assertError(
            ErrorCode code, Map<String, Object> context, DiwanDatabaseException error) {
        assertEquals(code, error.errorCode());
        assertEquals(context, error.context());
        assertEquals(code.namespace() + "." + code.caseName() + ": " + MESSAGE, error.getMessage());
    }

    private static Map<String, Object> context(String... pairs) {
        Map<String, Object> context = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            context.put(pairs[i], pairs[i + 1]);
        }
        return context;
    }

    @Test
    void inMemoryDatabaseHasNoFileIsUsageWithNoContext() {
        DiwanDatabaseException error = SqliteErrors.inMemoryDatabaseHasNoFile(MESSAGE);

        assertError(SqliteErrorCode.IN_MEMORY_DATABASE_HAS_NO_FILE, Collections.emptyMap(), error);
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
        assertNull(error.getCause());
    }

    @Test
    void templateFileNotFoundIsUsageWithNoContext() {
        DiwanDatabaseException error = SqliteErrors.templateFileNotFound(MESSAGE);

        assertError(SqliteErrorCode.TEMPLATE_FILE_NOT_FOUND, Collections.emptyMap(), error);
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
        assertNull(error.getCause());
    }

    @Test
    void databaseFileFailedIsEnvironmentWithNoContext() {
        Throwable cause = new RuntimeException("boom");

        DiwanDatabaseException error = SqliteErrors.databaseFileFailed(MESSAGE, cause);

        assertError(DiwanDatabaseErrorCode.DATABASE_FILE_FAILED, Collections.emptyMap(), error);
        assertEquals(ErrorKind.ENVIRONMENT, error.errorCode().kind());
        assertSame(cause, error.getCause());
    }

    @Test
    void invalidFilePathIsUsageWithNoContext() {
        Throwable cause = new RuntimeException("boom");

        DiwanDatabaseException error = SqliteErrors.invalidFilePath(MESSAGE, cause);

        assertError(SqliteErrorCode.INVALID_FILE_PATH, Collections.emptyMap(), error);
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
        assertSame(cause, error.getCause());
    }

    @Test
    void foreignKeysRestoreFailedIsEnvironmentWithNoContext() {
        Throwable cause = new RuntimeException("boom");

        DiwanDatabaseException error = SqliteErrors.foreignKeysRestoreFailed(MESSAGE, cause);

        assertError(DiwanDatabaseErrorCode.FOREIGN_KEYS_RESTORE_FAILED, Collections.emptyMap(), error);
        assertEquals(ErrorKind.ENVIRONMENT, error.errorCode().kind());
        assertSame(cause, error.getCause());
    }

    @Test
    void autoIncrementPrimaryKeyConflictIsUsageWithItsContext() {
        DiwanDatabaseException error = SqliteErrors.autoIncrementPrimaryKeyConflict(MESSAGE, "table-value");

        assertError(DiwanDatabaseErrorCode.AUTO_INCREMENT_PRIMARY_KEY_CONFLICT, context("table", "table-value"), error);
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
        assertNull(error.getCause());
    }

    @Test
    void rawColumnWithoutDefinitionIsInternalWithNoContext() {
        DiwanDatabaseException error = SqliteErrors.rawColumnWithoutDefinition(MESSAGE);

        assertError(DiwanDatabaseErrorCode.RAW_COLUMN_WITHOUT_DEFINITION, Collections.emptyMap(), error);
        assertEquals(ErrorKind.INTERNAL, error.errorCode().kind());
        assertNull(error.getCause());
    }

    @Test
    void unsupportedSchemaChangeIsUsageWithItsContext() {
        DiwanDatabaseException error = SqliteErrors.unsupportedSchemaChange(MESSAGE, "table-value");

        assertError(DiwanDatabaseErrorCode.UNSUPPORTED_SCHEMA_CHANGE, context("table", "table-value"), error);
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
        assertNull(error.getCause());
    }

    @Test
    void tableNotFoundIsUsageWithItsContext() {
        DiwanDatabaseException error = SqliteErrors.tableNotFound(MESSAGE, "table-value");

        assertError(DiwanDatabaseErrorCode.TABLE_NOT_FOUND, context("table", "table-value"), error);
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
        assertNull(error.getCause());
    }

    @Test
    void columnAlreadyExistsIsUsageWithItsContext() {
        DiwanDatabaseException error = SqliteErrors.columnAlreadyExists(MESSAGE, "table-value", "column-value");

        assertError(DiwanDatabaseErrorCode.COLUMN_ALREADY_EXISTS,
                context("table", "table-value", "column", "column-value"), error);
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
        assertNull(error.getCause());
    }

    @Test
    void columnNotFoundIsUsageWithItsContext() {
        DiwanDatabaseException error = SqliteErrors.columnNotFound(MESSAGE, "table-value", "column-value");

        assertError(DiwanDatabaseErrorCode.COLUMN_NOT_FOUND,
                context("table", "table-value", "column", "column-value"), error);
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
        assertNull(error.getCause());
    }

    @Test
    void autoIncrementColumnLockedIsUsageWithItsContext() {
        DiwanDatabaseException error = SqliteErrors.autoIncrementColumnLocked(MESSAGE, "table-value", "column-value");

        assertError(DiwanDatabaseErrorCode.AUTO_INCREMENT_COLUMN_LOCKED,
                context("table", "table-value", "column", "column-value"), error);
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
        assertNull(error.getCause());
    }

    @Test
    void checkAlreadyExistsIsUsageWithItsContext() {
        DiwanDatabaseException error = SqliteErrors.checkAlreadyExists(MESSAGE, "table-value");

        assertError(DiwanDatabaseErrorCode.CHECK_ALREADY_EXISTS, context("table", "table-value"), error);
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
        assertNull(error.getCause());
    }

    @Test
    void checkNotFoundIsUsageWithItsContext() {
        DiwanDatabaseException error = SqliteErrors.checkNotFound(MESSAGE, "table-value");

        assertError(DiwanDatabaseErrorCode.CHECK_NOT_FOUND, context("table", "table-value"), error);
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
        assertNull(error.getCause());
    }

    @Test
    void primaryKeyAlreadyExistsIsUsageWithItsContext() {
        DiwanDatabaseException error = SqliteErrors.primaryKeyAlreadyExists(MESSAGE, "table-value");

        assertError(DiwanDatabaseErrorCode.PRIMARY_KEY_ALREADY_EXISTS, context("table", "table-value"), error);
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
        assertNull(error.getCause());
    }

    @Test
    void primaryKeyNotFoundIsUsageWithItsContext() {
        DiwanDatabaseException error = SqliteErrors.primaryKeyNotFound(MESSAGE, "table-value");

        assertError(DiwanDatabaseErrorCode.PRIMARY_KEY_NOT_FOUND, context("table", "table-value"), error);
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
        assertNull(error.getCause());
    }

    @Test
    void foreignKeyNotFoundIsUsageWithItsContext() {
        DiwanDatabaseException error = SqliteErrors.foreignKeyNotFound(MESSAGE, "table-value");

        assertError(DiwanDatabaseErrorCode.FOREIGN_KEY_NOT_FOUND, context("table", "table-value"), error);
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
        assertNull(error.getCause());
    }

    @Test
    void indexNotFoundIsUsageWithItsContext() {
        DiwanDatabaseException error = SqliteErrors.indexNotFound(MESSAGE, "table-value");

        assertError(DiwanDatabaseErrorCode.INDEX_NOT_FOUND, context("table", "table-value"), error);
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
        assertNull(error.getCause());
    }

    @Test
    void malformedTableDefinitionIsInternalWithNoContext() {
        DiwanDatabaseException error = SqliteErrors.malformedTableDefinition(MESSAGE);

        assertError(SqliteErrorCode.MALFORMED_TABLE_DEFINITION, Collections.emptyMap(), error);
        assertEquals(ErrorKind.INTERNAL, error.errorCode().kind());
        assertNull(error.getCause());
    }

    @Test
    void invalidTimeoutIsUsageWithNoContext() {
        DiwanDatabaseException error = SqliteErrors.invalidTimeout(MESSAGE);

        assertError(DiwanDatabaseErrorCode.INVALID_TIMEOUT, Collections.emptyMap(), error);
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
        assertNull(error.getCause());
    }
}
