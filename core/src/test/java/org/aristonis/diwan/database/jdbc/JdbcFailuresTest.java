// --- about start ---
// desc: Tests the recognition of unique, concurrency and lost-connection failures across
//   databases, with no dialect of the core owning a vendor number.
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.EnumSet;
import java.util.Set;
import org.aristonis.diwan.database.driver.DriverCapability;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.driver.DriverFailureMessages;
import org.aristonis.diwan.database.exception.DriverException;
import org.junit.jupiter.api.Test;

class JdbcFailuresTest {

    private static DriverException translate(String state, int code, String product) {
        return JdbcFailures.translate(new SQLException("raw text with secret@x", state, code), product);
    }

    @Test
    void doesNotTreatVendorCodeOneAsUnique() {
        assertFalse(translate("HY000", 1, "MySQL").isUniqueViolation());
    }

    @Test
    void reportsCapabilitiesPerDatabase() {
        assertTrue(capabilities("PostgreSQL").isEmpty());
        assertTrue(capabilities("MySQL").isEmpty());
        assertTrue(capabilities("Microsoft SQL Server").isEmpty());
        assertTrue(capabilities("Oracle").isEmpty());
        assertTrue(capabilities("SomethingElse").isEmpty());
    }

    private static Set<DriverCapability> capabilities(String productName) {
        return CoreDialects.registry().findLenient(productName).capabilities();
    }

    @Test
    void readsVendorCodesOnlyForTheDatabaseThatOwnsThem() {
        assertFalse(translate("72000", 1555, "Oracle").isUniqueViolation());
        assertFalse(translate("72000", 2067, "Oracle").isUniqueViolation());
        assertFalse(translate(null, 5, "Oracle").isConcurrencyFailure());
        assertFalse(translate("HY000", 2627, "MySQL").isUniqueViolation());
    }

    @Test
    void commitOutcomeUnknownIsInTheMessage() {
        String message = DriverFailureMessages.message(
                EnumSet.of(DriverFailureKind.CONNECTION_LOST, DriverFailureKind.COMMIT_OUTCOME_UNKNOWN),
                "08006", 0, null);

        assertTrue(message.contains("connection lost, commit outcome unknown"), message);
    }

    @Test
    void aPostgreSqlStateIsReadGenericallyWithoutThePostgreSqlModule() {
        DriverException deadlock = translate("40P01", 0, "PostgreSQL");
        DriverException shutdown = translate("57P01", 0, null);

        assertFalse(deadlock.isConcurrencyFailure());
        assertFalse(shutdown.kinds().contains(DriverFailureKind.CONNECTION_LOST));
        assertFalse(translate("57P05", 0, null).kinds().contains(DriverFailureKind.CONNECTION_LOST));
    }

    @Test
    void aClassZeroEightStateIsAlwaysALostConnection() {
        assertTrue(translate("08006", 0, null).kinds().contains(DriverFailureKind.CONNECTION_LOST));
        assertTrue(translate("08001", 0, "PostgreSQL").kinds().contains(DriverFailureKind.CONNECTION_LOST));
    }

    @Test
    void aLostConnectionIsNeverAConcurrencyFailure() {
        SQLException lost = new SQLException("connection reset", "08006", 0);
        lost.setNextException(new SQLException("deadlock", "40001", 1213));

        assertFalse(JdbcFailures.translate(lost, "SQLite").isConcurrencyFailure());
    }

    @Test
    void theGenericPathFindsTheStateDeeperInTheChainAndSurvivesALoop() {
        SQLException outer = new SQLException("batch failed", null, 0);
        outer.setNextException(new SQLException("lost", "08006", 0));
        SQLException first = new SQLException("a", "XX000", 0);
        SQLException second = new SQLException("b", "XX000", 0);
        first.setNextException(second);
        second.setNextException(first);

        assertTrue(JdbcFailures.translate(outer, "SQLite").kinds().contains(DriverFailureKind.CONNECTION_LOST));
        assertFalse(JdbcFailures.translate(first, "SQLite").isUniqueViolation());
    }

    @Test
    void failuresOfOtherDatabasesAreAlwaysFromTheServer() {
        assertTrue(translate("23505", 0, "SQLite").isFromServer());
        assertTrue(translate("23505", 0, "MySQL").isFromServer());
    }
}
