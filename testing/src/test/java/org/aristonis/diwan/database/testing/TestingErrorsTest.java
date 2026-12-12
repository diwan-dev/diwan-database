// --- about start ---
// desc: Tests the kind and context of each error built by the testing module.
// --- about end ---
package org.aristonis.diwan.database.testing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.contracts.error.ErrorCode;
import org.aristonis.diwan.contracts.error.ErrorKind;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.testing.internal.TestingErrors;
import org.junit.jupiter.api.Test;

class TestingErrorsTest {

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
    void optionNotApplicableIsUsageWithNoContext() {
        DiwanDatabaseException error = TestingErrors.optionNotApplicable(MESSAGE);

        assertError(TestingErrorCode.OPTION_NOT_APPLICABLE, Collections.emptyMap(), error);
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
        assertNull(error.getCause());
    }

    @Test
    void parallelRunUnsupportedIsUsageWithNoContext() {
        DiwanDatabaseException error = TestingErrors.parallelRunUnsupported(MESSAGE);

        assertError(TestingErrorCode.PARALLEL_RUN_UNSUPPORTED, Collections.emptyMap(), error);
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
        assertNull(error.getCause());
    }

    @Test
    void templateDirectoryRequiredIsUsageWithNoContext() {
        DiwanDatabaseException error = TestingErrors.templateDirectoryRequired(MESSAGE);

        assertError(TestingErrorCode.TEMPLATE_DIRECTORY_REQUIRED, Collections.emptyMap(), error);
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
        assertNull(error.getCause());
    }

    @Test
    void invalidCopyNumberIsUsageWithNoContext() {
        DiwanDatabaseException error = TestingErrors.invalidCopyNumber(MESSAGE);

        assertError(TestingErrorCode.INVALID_COPY_NUMBER, Collections.emptyMap(), error);
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
        assertNull(error.getCause());
    }

    @Test
    void invalidRunIdIsUsageWithNoContext() {
        DiwanDatabaseException error = TestingErrors.invalidRunId(MESSAGE);

        assertError(TestingErrorCode.INVALID_RUN_ID, Collections.emptyMap(), error);
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
        assertNull(error.getCause());
    }

    @Test
    void unsafeDatabaseNameIsInternalWithNoContext() {
        DiwanDatabaseException error = TestingErrors.unsafeDatabaseName(MESSAGE);

        assertError(TestingErrorCode.UNSAFE_DATABASE_NAME, Collections.emptyMap(), error);
        assertEquals(ErrorKind.INTERNAL, error.errorCode().kind());
        assertNull(error.getCause());
    }

    @Test
    void perDatabaseWrongPathIsUsageWithNoContext() {
        DiwanDatabaseException error = TestingErrors.perDatabaseWrongPath(MESSAGE);

        assertError(TestingErrorCode.PER_DATABASE_WRONG_PATH, Collections.emptyMap(), error);
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
        assertNull(error.getCause());
    }

    @Test
    void copyOutsideTemplateDirectoryIsUsageWithNoContext() {
        DiwanDatabaseException error = TestingErrors.copyOutsideTemplateDirectory(MESSAGE);

        assertError(TestingErrorCode.COPY_OUTSIDE_TEMPLATE_DIRECTORY, Collections.emptyMap(), error);
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
        assertNull(error.getCause());
    }

    @Test
    void roleCannotCreateDatabaseIsConfigWithNoContext() {
        Throwable cause = new RuntimeException("boom");

        DiwanDatabaseException error = TestingErrors.roleCannotCreateDatabase(MESSAGE, cause);

        assertError(TestingErrorCode.ROLE_CANNOT_CREATE_DATABASE, Collections.emptyMap(), error);
        assertEquals(ErrorKind.CONFIG, error.errorCode().kind());
        assertSame(cause, error.getCause());
    }

    @Test
    void templateInUseIsUsageWithNoContext() {
        Throwable cause = new RuntimeException("boom");

        DiwanDatabaseException error = TestingErrors.templateInUse(MESSAGE, cause);

        assertError(TestingErrorCode.TEMPLATE_IN_USE, Collections.emptyMap(), error);
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
        assertSame(cause, error.getCause());
    }

    @Test
    void emptyComparisonValuesIsUsageWithNoContext() {
        DiwanDatabaseException error = TestingErrors.emptyComparisonValues(MESSAGE);

        assertError(TestingErrorCode.EMPTY_COMPARISON_VALUES, Collections.emptyMap(), error);
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
        assertNull(error.getCause());
    }

    @Test
    void testManagerNotOpenedIsUsageWithNoContext() {
        DiwanDatabaseException error = TestingErrors.testManagerNotOpened(MESSAGE);

        assertError(TestingErrorCode.TEST_MANAGER_NOT_OPENED, Collections.emptyMap(), error);
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
        assertNull(error.getCause());
    }

    @Test
    void migrationListConflictIsUsageWithItsContext() {
        DiwanDatabaseException error = TestingErrors.migrationListConflict(MESSAGE, "connection-value");

        assertError(TestingErrorCode.MIGRATION_LIST_CONFLICT, context("connection", "connection-value"), error);
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
        assertNull(error.getCause());
    }

    @Test
    void templateOptionsConflictIsUsageWithItsContext() {
        DiwanDatabaseException error = TestingErrors.templateOptionsConflict(MESSAGE, "template-value");

        assertError(TestingErrorCode.TEMPLATE_OPTIONS_CONFLICT, context("template", "template-value"), error);
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
        assertNull(error.getCause());
    }

    @Test
    void templateDriverUnsupportedIsUsageWithItsContext() {
        DiwanDatabaseException error = TestingErrors.templateDriverUnsupported(MESSAGE, "driver-value");

        assertError(TestingErrorCode.TEMPLATE_DRIVER_UNSUPPORTED, context("driver", "driver-value"), error);
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
        assertNull(error.getCause());
    }

    @Test
    void perDatabaseReturnedNullIsUsageWithItsContext() {
        DiwanDatabaseException error = TestingErrors.perDatabaseReturnedNull(MESSAGE, "database-value");

        assertError(TestingErrorCode.PER_DATABASE_RETURNED_NULL, context("database", "database-value"), error);
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
        assertNull(error.getCause());
    }

    @Test
    void templateProviderConflictIsConfigWithItsContext() {
        DiwanDatabaseException error = TestingErrors.templateProviderConflict(MESSAGE, "driver-value", "a.A, b.B");

        assertError(TestingErrorCode.TEMPLATE_PROVIDER_CONFLICT,
                context("driver", "driver-value", "providers", "a.A, b.B"), error);
        assertEquals(ErrorKind.CONFIG, error.errorCode().kind());
        assertNull(error.getCause());
    }

    @Test
    void templateProviderFailedIsConfigWithItsContextAndCause() {
        Throwable cause = new RuntimeException("boom");

        DiwanDatabaseException error = TestingErrors.templateProviderFailed(MESSAGE, "provider-value", cause);

        assertError(TestingErrorCode.TEMPLATE_PROVIDER_FAILED, context("provider", "provider-value"), error);
        assertEquals(ErrorKind.CONFIG, error.errorCode().kind());
        assertSame(cause, error.getCause());
    }

    @Test
    void templateFileFailedIsEnvironmentWithNoContext() {
        Throwable cause = new RuntimeException("boom");

        DiwanDatabaseException error = TestingErrors.templateFileFailed(MESSAGE, cause);

        assertError(TestingErrorCode.TEMPLATE_FILE_FAILED, Collections.emptyMap(), error);
        assertEquals(ErrorKind.ENVIRONMENT, error.errorCode().kind());
        assertSame(cause, error.getCause());
    }

    @Test
    void templateLockFailedIsEnvironmentWithNoContext() {
        Throwable cause = new RuntimeException("boom");

        DiwanDatabaseException error = TestingErrors.templateLockFailed(MESSAGE, cause);

        assertError(TestingErrorCode.TEMPLATE_LOCK_FAILED, Collections.emptyMap(), error);
        assertEquals(ErrorKind.ENVIRONMENT, error.errorCode().kind());
        assertSame(cause, error.getCause());
    }

    @Test
    void waitInterruptedIsEnvironmentWithNoContext() {
        Throwable cause = new RuntimeException("boom");

        DiwanDatabaseException error = TestingErrors.waitInterrupted(MESSAGE, cause);

        assertError(TestingErrorCode.WAIT_INTERRUPTED, Collections.emptyMap(), error);
        assertEquals(ErrorKind.ENVIRONMENT, error.errorCode().kind());
        assertSame(cause, error.getCause());
    }
}
