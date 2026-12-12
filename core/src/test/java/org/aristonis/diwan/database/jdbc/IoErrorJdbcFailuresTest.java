// --- about start ---
// desc: Tests that the core reads no I/O error kind from the result codes of other families or
//   from a PostgreSQL state.
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.sql.SQLException;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * I/O error: the SQLite codes are read by the SQLite JDBC module and PostgreSQL class 58 by the
 * PostgreSQL module, not here.
 */
class IoErrorJdbcFailuresTest {

    private static boolean isIoError(DriverException failure) {
        return failure.kinds().contains(DriverFailureKind.IO_ERROR);
    }

    @ParameterizedTest
    @ValueSource(ints = {10, 266, 1290, 1032, 18, 1205})
    void anotherFamilyVendorNumberGivesNoKind(int code) {
        assertFalse(isIoError(JdbcFailures.translate(new SQLException("x", "HY000", code), "MySQL")));
        assertFalse(isIoError(JdbcFailures.translate(new SQLException("x", "HY000", code), "Microsoft SQL Server")));
    }

    @Test
    void aPostgreSqlIoStateIsNotReadWithoutThePostgreSqlModule() {
        assertFalse(isIoError(JdbcFailures.translate(new SQLException("x", "58030", 0), "PostgreSQL")));
    }
}
