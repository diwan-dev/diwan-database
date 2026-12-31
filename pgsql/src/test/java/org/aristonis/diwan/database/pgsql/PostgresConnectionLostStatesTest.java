// --- about start ---
// desc: Tests which PostgreSQL SQL states count as a lost connection, on the dialect's
//   translator and through the failure facade.
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.aristonis.diwan.database.jdbc.JdbcFailures;
import org.aristonis.diwan.database.jdbc.spi.JdbcFailureTranslator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PostgresConnectionLostStatesTest {

    private static final JdbcFailureTranslator TRANSLATOR = PostgresDialect.INSTANCE.failures();

    @ParameterizedTest
    @ValueSource(strings = {"08000", "08001", "08003", "08006", "08007", "08S01", "57P01", "57P02", "57P03", "57P05"})
    void connectionAndServerShutdownStatesAreLost(String state) {
        assertTrue(TRANSLATOR.isConnectionLost(state));
    }

    @ParameterizedTest
    @ValueSource(strings = {"57014", "55P03", "40001", "40P01", "57P04", "23505", "42P01", "00000"})
    void otherStatesAreNotLost(String state) {
        assertFalse(TRANSLATOR.isConnectionLost(state));
    }

    @Test
    void aNullStateIsNotLost() {
        assertFalse(TRANSLATOR.isConnectionLost(null));
    }

    @Test
    void anEmptyStateIsNotLost() {
        assertFalse(TRANSLATOR.isConnectionLost(""));
    }

    @ParameterizedTest
    @ValueSource(strings = {"57P01", "57P02", "57P03", "57P05"})
    void aShutdownStateTranslatesToConnectionLostByProductName(String state) {
        DriverException failure = JdbcFailures.translate(new SQLException("raw", state, 0), "PostgreSQL");

        assertTrue(failure.kinds().contains(DriverFailureKind.CONNECTION_LOST), state);
        assertEquals("DWN-CNX-0001", failure.error().code());
    }

    @Test
    void cannotConnectNowIsALostConnectionAndNotAConcurrencyFailure() {
        DriverException failure = JdbcFailures.translate(new SQLException("starting up", "57P03", 0), "PostgreSQL");

        assertTrue(failure.kinds().contains(DriverFailureKind.CONNECTION_LOST));
        assertFalse(failure.kinds().contains(DriverFailureKind.CONCURRENCY));
        assertFalse(failure.isConcurrencyFailure());
    }

    @Test
    void idleSessionTimeoutIsALostConnectionAndNotAConcurrencyFailure() {
        DriverException failure = JdbcFailures.translate(new SQLException("idle", "57P05", 0), "PostgreSQL");

        assertTrue(failure.kinds().contains(DriverFailureKind.CONNECTION_LOST));
        assertFalse(failure.kinds().contains(DriverFailureKind.CONCURRENCY));
    }

    @Test
    void theDatabaseShutdownStateWithoutTheDialectIsNotLost() {
        DriverException failure = JdbcFailures.translate(new SQLException("raw", "57P01", 0), (String) null);

        assertFalse(failure.kinds().contains(DriverFailureKind.CONNECTION_LOST));
    }

    @Test
    void theDialectTranslatorMarksTheStateOfTheDirectFacade() {
        DriverException failure = JdbcFailures.translate(new SQLException("raw", "57P03", 0), PostgresDialect.INSTANCE);

        assertTrue(failure.kinds().contains(DriverFailureKind.CONNECTION_LOST));
    }
}
