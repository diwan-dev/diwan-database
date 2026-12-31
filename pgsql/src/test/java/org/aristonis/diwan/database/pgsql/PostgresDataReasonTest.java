// --- about start ---
// desc: Tests that PostgreSQL class 22 states from the server give a data exception kind and its
//   reason, and that a state the driver raised itself does not.
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.Optional;
import org.aristonis.diwan.database.driver.DataReason;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.aristonis.diwan.database.jdbc.JdbcFailures;
import org.junit.jupiter.api.Test;

class PostgresDataReasonTest {

    private static final String PRODUCT = "PostgreSQL";

    private static DriverException server(String state) {
        return JdbcFailures.translate(PostgresServerFailure.answered(state), PRODUCT);
    }

    private static DriverException driverRaised(String state) {
        return JdbcFailures.translate(PostgresServerFailure.raised(state), PRODUCT);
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
    void statesGiveTheirReason() {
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
    void aStateWithVendorCodeZeroIsClassifiedByState() {
        DriverException failure = JdbcFailures.translate(PostgresServerFailure.answered("22001"), PRODUCT);

        assertEquals(0, failure.vendorCode());
        assertData(failure, DataReason.VALUE_TOO_LONG);
    }

    @Test
    void aVendorCodeAloneGivesNoReason() {
        assertNotData(JdbcFailures.translate(new SQLException("raw text", (String) null, 20), PRODUCT));
    }

    @Test
    void theDirectHookGivesTheReasonOnlyForAServerAnswer() {
        assertEquals(Optional.of(DataReason.VALUE_TOO_LONG),
                PostgresDialect.INSTANCE.failures().dataReason(PostgresServerFailure.answered("22001")));
        assertEquals(Optional.empty(),
                PostgresDialect.INSTANCE.failures().dataReason(PostgresServerFailure.raised("22001")));
    }
}
