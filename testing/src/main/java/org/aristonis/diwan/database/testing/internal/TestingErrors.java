// --- about start ---
// desc: Builds the errors of the testing module for refresh options, template databases and
//   assertions.
// --- about end ---
package org.aristonis.diwan.database.testing.internal;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.contracts.error.ErrorCode;
import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.testing.TestingErrorCode;

/**
 * Builds the errors of the testing module: refresh modes and their options, template databases and
 * their copies, and assertions given unusable input.
 *
 * <p>Each method returns the error so the caller writes {@code throw TestingErrors.x(...)}. Public
 * only so the database engines of the kit can use it; not a supported API.
 */
@Internal
public final class TestingErrors {

    private TestingErrors() {
    }

    private static DiwanDatabaseException plain(ErrorCode code, String message) {
        return DiwanDatabaseException.of(code, message, Collections.<String, Object>emptyMap());
    }

    private static DiwanDatabaseException keyed(
            ErrorCode code, String message, String key, String value) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put(key, value);
        return DiwanDatabaseException.of(code, message, context);
    }

    private static DiwanDatabaseException keyedCaused(
            ErrorCode code, String message, String key, String value, Throwable cause) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put(key, value);
        return DiwanDatabaseException.of(code, message, context, cause);
    }

    private static DiwanDatabaseException caused(ErrorCode code, String message, Throwable cause) {
        return DiwanDatabaseException.of(code, message, Collections.<String, Object>emptyMap(), cause);
    }

    /**
     * Builds the error for a test option that does not fit the chosen refresh mode or driver.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException optionNotApplicable(String message) {
        return plain(TestingErrorCode.OPTION_NOT_APPLICABLE, message);
    }

    /**
     * Builds the error for a mode or option that cannot run tests in parallel.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException parallelRunUnsupported(String message) {
        return plain(TestingErrorCode.PARALLEL_RUN_UNSUPPORTED, message);
    }

    /**
     * Builds the error for template mode on an in-memory SQLite database that has no directory.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException templateDirectoryRequired(String message) {
        return plain(TestingErrorCode.TEMPLATE_DIRECTORY_REQUIRED, message);
    }

    /**
     * Builds the error for a negative copy number.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidCopyNumber(String message) {
        return plain(TestingErrorCode.INVALID_COPY_NUMBER, message);
    }

    /**
     * Builds the error for a run id of the wrong shape.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidRunId(String message) {
        return plain(TestingErrorCode.INVALID_RUN_ID, message);
    }

    /**
     * Builds the error for a generated database name that failed the safety check.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException unsafeDatabaseName(String message) {
        return plain(TestingErrorCode.UNSAFE_DATABASE_NAME, message);
    }

    /**
     * Builds the error for a {@code perDatabase} function that opened another database or file.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException perDatabaseWrongPath(String message) {
        return plain(TestingErrorCode.PER_DATABASE_WRONG_PATH, message);
    }

    /**
     * Builds the error for a copy that is not in the template directory.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException copyOutsideTemplateDirectory(String message) {
        return plain(TestingErrorCode.COPY_OUTSIDE_TEMPLATE_DIRECTORY, message);
    }

    /**
     * Builds the error for a PostgreSQL role that lacks {@code CREATEDB}.
     *
     * @param message the description of the problem
     * @param cause the failure that led to this error, or {@code null} for none
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException roleCannotCreateDatabase(String message, Throwable cause) {
        return caused(TestingErrorCode.ROLE_CANNOT_CREATE_DATABASE, message, cause);
    }

    /**
     * Builds the error for a template database that has a session open on it.
     *
     * @param message the description of the problem
     * @param cause the failure that led to this error, or {@code null} for none
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException templateInUse(String message, Throwable cause) {
        return caused(TestingErrorCode.TEMPLATE_IN_USE, message, cause);
    }

    /**
     * Builds the error for an assertion that got no values to compare.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException emptyComparisonValues(String message) {
        return plain(TestingErrorCode.EMPTY_COMPARISON_VALUES, message);
    }

    /**
     * Builds the error for a copy that has no manager opened on it.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException testManagerNotOpened(String message) {
        return plain(TestingErrorCode.TEST_MANAGER_NOT_OPENED, message);
    }

    /**
     * Builds the error for a connection that was migrated with a different migration list.
     *
     * @param message the description of the problem
     * @param connection the name of the connection
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException migrationListConflict(String message, String connection) {
        return keyed(TestingErrorCode.MIGRATION_LIST_CONFLICT, message, "connection", connection);
    }

    /**
     * Builds the error for a template that was set up with other options.
     *
     * @param message the description of the problem
     * @param template the name of the template
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException templateOptionsConflict(String message, String template) {
        return keyed(TestingErrorCode.TEMPLATE_OPTIONS_CONFLICT, message, "template", template);
    }

    /**
     * Builds the error for a driver that template mode does not support.
     *
     * @param message the description of the problem
     * @param driver the name of the driver
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException templateDriverUnsupported(String message, String driver) {
        return keyed(TestingErrorCode.TEMPLATE_DRIVER_UNSUPPORTED, message, "driver", driver);
    }

    /**
     * Builds the error for two template engines that both claim one database driver.
     *
     * @param message the description of the problem
     * @param driver the name of the driver
     * @param providers the class names of the providers that claim it, sorted
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException templateProviderConflict(
            String message, String driver, String providers) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("driver", driver);
        context.put("providers", providers);
        return DiwanDatabaseException.of(TestingErrorCode.TEMPLATE_PROVIDER_CONFLICT, message, context);
    }

    /**
     * Builds the error for a template engine that could not be loaded.
     *
     * @param message the description of the problem
     * @param provider the class name of the provider, or {@code unknown} if it cannot be told
     * @param cause the failure that led to this error, or {@code null} for none
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException templateProviderFailed(
            String message, String provider, Throwable cause) {
        return keyedCaused(TestingErrorCode.TEMPLATE_PROVIDER_FAILED, message, "provider", provider, cause);
    }

    /**
     * Builds the error for a {@code perDatabase} function that returned {@code null}.
     *
     * @param message the description of the problem
     * @param database the name of the database
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException perDatabaseReturnedNull(String message, String database) {
        return keyed(TestingErrorCode.PER_DATABASE_RETURNED_NULL, message, "database", database);
    }

    /**
     * Builds the error for a template file or directory step that failed on disk.
     *
     * @param message the description of the problem
     * @param cause the failure that led to this error, or {@code null} for none
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException templateFileFailed(String message, Throwable cause) {
        return caused(TestingErrorCode.TEMPLATE_FILE_FAILED, message, cause);
    }

    /**
     * Builds the error for a run lock file that could not be held or released.
     *
     * @param message the description of the problem
     * @param cause the failure that led to this error, or {@code null} for none
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException templateLockFailed(String message, Throwable cause) {
        return caused(TestingErrorCode.TEMPLATE_LOCK_FAILED, message, cause);
    }

    /**
     * Builds the error for a thread that was interrupted while it waited for a database.
     *
     * @param message the description of the problem
     * @param cause the failure that led to this error, or {@code null} for none
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException waitInterrupted(String message, Throwable cause) {
        return caused(TestingErrorCode.WAIT_INTERRUPTED, message, cause);
    }
}
