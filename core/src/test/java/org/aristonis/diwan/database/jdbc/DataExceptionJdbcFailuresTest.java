// --- about start ---
// desc: Data exception SQL states and SQLite codes map to DATA_EXCEPTION with the right reason.
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.Optional;
import org.aristonis.diwan.database.driver.DataReason;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.junit.jupiter.api.Test;

class DataExceptionJdbcFailuresTest {

    /** Stands in for the PostgreSQL driver's exception, which exposes the server's error message by name. */
    public static final class ServerSideException extends SQLException {

        private static final long serialVersionUID = 1L;

        private final transient Object serverMessage;

        ServerSideException(String state, Object serverMessage) {
            super("raw text", state);
            this.serverMessage = serverMessage;
        }

        /** Returns the server error message, or {@code null} for a failure the driver raised itself. */
        public Object getServerErrorMessage() {
            return serverMessage;
        }
    }

    private static DriverException server(String state) {
        return JdbcFailures.translate(new ServerSideException(state, new Object()), "PostgreSQL");
    }

    private static DriverException driverRaised(String state) {
        return JdbcFailures.translate(new ServerSideException(state, null), "PostgreSQL");
    }

    private static DriverException vendor(int code, String product) {
        return JdbcFailures.translate(new SQLException("raw text", (String) null, code), product);
    }

    private static void assertData(DriverException failure, DataReason reason) {
        assertTrue(failure.kinds().contains(DriverFailureKind.DATA_EXCEPTION));
        assertEquals("DWN-DAT-0001", failure.error().code());
        assertEquals(Optional.of(reason), failure.dataReason());
    }

    private static void assertNotData(DriverException failure) {
        assertFalse(failure.kinds().contains(DriverFailureKind.DATA_EXCEPTION));
        assertTrue(failure.dataReason().isEmpty());
    }

    @Test
    void postgresStatesGiveTheirReason() {
        assertData(server("22001"), DataReason.VALUE_TOO_LONG);
        assertData(server("22003"), DataReason.NUMERIC_OVERFLOW);
        assertData(server("22012"), DataReason.DIVISION_BY_ZERO);
        assertData(server("22P02"), DataReason.INVALID_VALUE);
        assertData(server("22007"), DataReason.INVALID_VALUE);
        assertData(server("22008"), DataReason.INVALID_VALUE);
    }

    @Test
    void anotherClass22StateFromTheServerIsOther() {
        assertData(server("22023"), DataReason.OTHER);
        assertData(server("22000"), DataReason.OTHER);
    }

    @Test
    void aDriverRaisedClass22StateGivesNoKind() {
        for (String state : new String[] {"22001", "22007", "22023", "22000", "22P02"}) {
            assertNotData(driverRaised(state));
        }
    }

    @Test
    void statesThatAreNotFiveCharactersGiveNoKind() {
        for (String state : new String[] {null, "", "2", "22", "220", "220012"}) {
            assertNotData(server(state));
        }
    }

    @Test
    void otherClassesGiveNoKind() {
        assertNotData(server("23505"));
        assertNotData(server("42P01"));
    }

    @Test
    void aPostgresStateWithVendorCodeZeroIsClassifiedByState() {
        DriverException failure = JdbcFailures.translate(new ServerSideException("22001", new Object()),
                "PostgreSQL");

        assertEquals(0, failure.vendorCode());
        assertData(failure, DataReason.VALUE_TOO_LONG);
    }

    @Test
    void sqliteCodesGiveTheirReason() {
        assertData(vendor(18, "SQLite"), DataReason.VALUE_TOO_LONG);
        assertData(vendor(20, "SQLite"), DataReason.INVALID_VALUE);
    }

    @Test
    void sqliteStatesAreNotDataExceptions() {
        DriverException failure = JdbcFailures.translate(new SQLException("raw text", "22001", 0), "SQLite");

        assertNotData(failure);
    }

    @Test
    void extendedSqliteCodesOfOtherFamiliesAreNotData() {
        assertNotData(vendor(2067, "SQLite"));
        assertNotData(vendor(19, "SQLite"));
        assertNotData(vendor(0, "SQLite"));
    }

    @Test
    void theNumbersOfOtherDatabasesGiveNoKind() {
        assertNotData(vendor(18, "MySQL"));
        assertNotData(vendor(20, "PostgreSQL"));
        assertNotData(vendor(18, "Microsoft SQL Server"));
        assertNotData(vendor(20, "Oracle"));
    }
}
