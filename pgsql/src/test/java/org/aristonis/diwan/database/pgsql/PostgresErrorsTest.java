// --- about start ---
// desc: Tests that the PostgreSQL error builders produce the matching error messages.
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.contracts.error.ErrorCode;
import org.aristonis.diwan.contracts.error.ErrorKind;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.Test;

class PostgresErrorsTest {

    private static void assertError(DiwanDatabaseException error, ErrorCode code, ErrorKind kind,
            Map<String, Object> context) {
        assertEquals(code, error.errorCode());
        assertEquals(kind, error.errorCode().kind());
        assertEquals(context, error.context());
        assertEquals("diwan.database." + code.caseName() + ": boom", error.getMessage());
    }

    @Test
    void searchPathEmptyBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = PostgresErrors.searchPathEmpty("boom");

        assertError(error, PostgresErrorCode.SEARCH_PATH_EMPTY, ErrorKind.CONFIG, context);
    }

    @Test
    void insertReturningMissingBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = PostgresErrors.insertReturningMissing("boom");

        assertError(error, DiwanDatabaseErrorCode.INSERT_RETURNING_MISSING, ErrorKind.INTERNAL, context);
    }

    @Test
    void autoIncrementColumnLockedBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("table", "table-value");
        context.put("column", "column-value");
        DiwanDatabaseException error = PostgresErrors.autoIncrementColumnLocked(
                "boom", "table-value", "column-value");

        assertError(error, DiwanDatabaseErrorCode.AUTO_INCREMENT_COLUMN_LOCKED,
                ErrorKind.USAGE, context);
    }
}
