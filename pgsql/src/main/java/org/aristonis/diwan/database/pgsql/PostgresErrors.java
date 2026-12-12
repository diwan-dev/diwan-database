// --- about start ---
// desc: Builds the errors of the PostgreSQL module, with codes from the database error code enum.
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import java.util.Collections;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;

/**
 * Builds the errors of the PostgreSQL module.
 *
 * <p>Every method returns the exception for the caller to throw. The message stays with the call
 * site; the code comes from {@link PostgresErrorCode} or {@link DiwanDatabaseErrorCode}.
 */
final class PostgresErrors {

    private PostgresErrors() {
    }

    /**
     * Builds the error for a search path that names no existing schema.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    static DiwanDatabaseException searchPathEmpty(String message) {
        return DiwanDatabaseException.of(
                PostgresErrorCode.SEARCH_PATH_EMPTY, message, Collections.emptyMap());
    }

    /**
     * Builds the error for an insert with RETURNING that gave no row or no key column.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    static DiwanDatabaseException insertReturningMissing(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.INSERT_RETURNING_MISSING, message, Collections.emptyMap());
    }

    /**
     * Builds the error for a raw column that has no SQL.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    static DiwanDatabaseException rawColumnWithoutDefinition(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.RAW_COLUMN_WITHOUT_DEFINITION, message, Collections.emptyMap());
    }
}
