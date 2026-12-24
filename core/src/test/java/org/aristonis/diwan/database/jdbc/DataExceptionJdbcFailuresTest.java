// --- about start ---
// desc: Tests that a PostgreSQL state and the numbers of other databases give no data exception
//   in the core.
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.junit.jupiter.api.Test;

class DataExceptionJdbcFailuresTest {

    private static DriverException vendor(int code, String product) {
        return JdbcFailures.translate(new SQLException("raw text", (String) null, code), product);
    }

    private static void assertNotData(DriverException failure) {
        assertFalse(failure.kinds().contains(DriverFailureKind.DATA_EXCEPTION));
        assertTrue(failure.dataReason().isEmpty());
    }

    @Test
    void aPostgreSqlClassTwentyTwoStateGivesNoKindWithoutThePostgreSqlModule() {
        DriverException failure = JdbcFailures.translate(new SQLException("raw text", "22001", 0), "PostgreSQL");

        assertNotData(failure);
    }

    @Test
    void theNumbersOfOtherDatabasesGiveNoKind() {
        assertNotData(vendor(18, "MySQL"));
        assertNotData(vendor(18, "Microsoft SQL Server"));
        assertNotData(vendor(20, "Oracle"));
    }
}
