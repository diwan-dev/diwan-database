// --- about start ---
// desc: Tests that the core reads no insufficient resources kind from the result codes of other
//   families or from a PostgreSQL state.
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.sql.SQLException;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.junit.jupiter.api.Test;

/**
 * Insufficient resources: the SQLite codes are read by the SQLite JDBC module and the PostgreSQL
 * classes 53 and 54 by the PostgreSQL module, not here.
 */
class ResourcesJdbcFailuresTest {

    @Test
    void anotherFamilyVendorNumberGivesNoKind() {
        // MySQL 1290 and 1032 end in the bytes 10 and 8; MySQL 1013 ends in 245; 1031 ends in 7.
        assertFalse(JdbcFailures.translate(new SQLException("x", "HY000", 1031), "MySQL").kinds()
                .contains(DriverFailureKind.INSUFFICIENT_RESOURCES));
        assertFalse(JdbcFailures.translate(new SQLException("x", "HY000", 269), "MySQL").kinds()
                .contains(DriverFailureKind.INSUFFICIENT_RESOURCES));
    }

    @Test
    void aPostgreSqlResourceStateIsNotReadWithoutThePostgreSqlModule() {
        SQLException failure = new SQLException("x", "53200", 0);

        assertFalse(JdbcFailures.translate(failure, "PostgreSQL").kinds()
                .contains(DriverFailureKind.INSUFFICIENT_RESOURCES));
    }
}
