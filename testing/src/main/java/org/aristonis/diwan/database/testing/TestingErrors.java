// --- about start ---
// desc: Builds the errors of the testing module for refresh options, template databases and
//   assertions.
// --- about end ---
package org.aristonis.diwan.database.testing;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;

/**
 * Builds the errors of the testing module: refresh modes and their options, template databases and
 * their copies, and assertions given unusable input.
 *
 * <p>Each method returns the error so the caller writes {@code throw TestingErrors.x(...)}.
 */
final class TestingErrors {

    private TestingErrors() {
    }

    private static DiwanDatabaseException plain(DiwanDatabaseErrorCode code, String message) {
        return DiwanDatabaseException.of(code, message, Collections.<String, Object>emptyMap());
    }

    private static DiwanDatabaseException keyed(
            DiwanDatabaseErrorCode code, String message, String key, String value) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put(key, value);
        return DiwanDatabaseException.of(code, message, context);
    }

    private static DiwanDatabaseException caused(DiwanDatabaseErrorCode code, String message, Throwable cause) {
        return DiwanDatabaseException.of(code, message, Collections.<String, Object>emptyMap(), cause);
    }

    /**
     * Builds the error for a test option that does not fit the chosen refresh mode or driver.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    static DiwanDatabaseException optionNotApplicable(String message) {
        return plain(DiwanDatabaseErrorCode.OPTION_NOT_APPLICABLE, message);
    }

    /**
     * Builds the error for a mode or option that cannot run tests in parallel.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    static DiwanDatabaseException parallelRunUnsupported(String message) {
        return plain(DiwanDatabaseErrorCode.PARALLEL_RUN_UNSUPPORTED, message);
    }

    /**
     * Builds the error for template mode on an in-memory SQLite database that has no directory.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    static DiwanDatabaseException templateDirectoryRequired(String message) {
        return plain(DiwanDatabaseErrorCode.TEMPLATE_DIRECTORY_REQUIRED, message);
    }

    /**
     * Builds the error for a negative copy number.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    static DiwanDatabaseException invalidCopyNumber(String message) {
        return plain(DiwanDatabaseErrorCode.INVALID_COPY_NUMBER, message);
    }

    /**
     * Builds the error for a run id of the wrong shape.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    static DiwanDatabaseException invalidRunId(String message) {
        return plain(DiwanDatabaseErrorCode.INVALID_RUN_ID, message);
    }

    /**
     * Builds the error for a generated database name that failed the safety check.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    static DiwanDatabaseException unsafeDatabaseName(String message) {
        return plain(DiwanDatabaseErrorCode.UNSAFE_DATABASE_NAME, message);
    }

    /**
     * Builds the error for a {@code perDatabase} function that did not open the given path.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    static DiwanDatabaseException perDatabaseWrongPath(String message) {
        return plain(DiwanDatabaseErrorCode.PER_DATABASE_WRONG_PATH, message);
    }

    /**
     * Builds the error for a copy that is not in the template directory.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    static DiwanDatabaseException copyOutsideTemplateDirectory(String message) {
        return plain(DiwanDatabaseErrorCode.COPY_OUTSIDE_TEMPLATE_DIRECTORY, message);
    }

    /**
     * Builds the error for a PostgreSQL role that lacks {@code CREATEDB}.
     *
     * @param message the description of the problem
     * @param cause the failure that led to this error, or {@code null} for none
     * @return the error, ready to throw
     */
    static DiwanDatabaseException roleCannotCreateDatabase(String message, Throwable cause) {
        return caused(DiwanDatabaseErrorCode.ROLE_CANNOT_CREATE_DATABASE, message, cause);
    }

    /**
     * Builds the error for a template database that has a session open on it.
     *
     * @param message the description of the problem
     * @param cause the failure that led to this error, or {@code null} for none
     * @return the error, ready to throw
     */
    static DiwanDatabaseException templateInUse(String message, Throwable cause) {
        return caused(DiwanDatabaseErrorCode.TEMPLATE_IN_USE, message, cause);
    }

    /**
     * Builds the error for an assertion that got no values to compare.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    static DiwanDatabaseException emptyComparisonValues(String message) {
        return plain(DiwanDatabaseErrorCode.EMPTY_COMPARISON_VALUES, message);
    }

    /**
     * Builds the error for a copy that has no manager opened on it.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    static DiwanDatabaseException testManagerNotOpened(String message) {
        return plain(DiwanDatabaseErrorCode.TEST_MANAGER_NOT_OPENED, message);
    }

    /**
     * Builds the error for a connection that was migrated with a different migration list.
     *
     * @param message the description of the problem
     * @param connection the name of the connection
     * @return the error, ready to throw
     */
    static DiwanDatabaseException migrationListConflict(String message, String connection) {
        return keyed(DiwanDatabaseErrorCode.MIGRATION_LIST_CONFLICT, message, "connection", connection);
    }

    /**
     * Builds the error for a template that was set up with other options.
     *
     * @param message the description of the problem
     * @param template the name of the template
     * @return the error, ready to throw
     */
    static DiwanDatabaseException templateOptionsConflict(String message, String template) {
        return keyed(DiwanDatabaseErrorCode.TEMPLATE_OPTIONS_CONFLICT, message, "template", template);
    }

    /**
     * Builds the error for a driver that template mode does not support.
     *
     * @param message the description of the problem
     * @param driver the name of the driver
     * @return the error, ready to throw
     */
    static DiwanDatabaseException templateDriverUnsupported(String message, String driver) {
        return keyed(DiwanDatabaseErrorCode.TEMPLATE_DRIVER_UNSUPPORTED, message, "driver", driver);
    }

    /**
     * Builds the error for a {@code perDatabase} function that returned {@code null}.
     *
     * @param message the description of the problem
     * @param database the name of the database
     * @return the error, ready to throw
     */
    static DiwanDatabaseException perDatabaseReturnedNull(String message, String database) {
        return keyed(DiwanDatabaseErrorCode.PER_DATABASE_RETURNED_NULL, message, "database", database);
    }

    /**
     * Builds the error for a template file or directory step that failed on disk.
     *
     * @param message the description of the problem
     * @param cause the failure that led to this error, or {@code null} for none
     * @return the error, ready to throw
     */
    static DiwanDatabaseException templateFileFailed(String message, Throwable cause) {
        return caused(DiwanDatabaseErrorCode.TEMPLATE_FILE_FAILED, message, cause);
    }

    /**
     * Builds the error for a run lock file that could not be held or released.
     *
     * @param message the description of the problem
     * @param cause the failure that led to this error, or {@code null} for none
     * @return the error, ready to throw
     */
    static DiwanDatabaseException templateLockFailed(String message, Throwable cause) {
        return caused(DiwanDatabaseErrorCode.TEMPLATE_LOCK_FAILED, message, cause);
    }

    /**
     * Builds the error for a thread that was interrupted while it waited for a database.
     *
     * @param message the description of the problem
     * @param cause the failure that led to this error, or {@code null} for none
     * @return the error, ready to throw
     */
    static DiwanDatabaseException waitInterrupted(String message, Throwable cause) {
        return caused(DiwanDatabaseErrorCode.WAIT_INTERRUPTED, message, cause);
    }
}
