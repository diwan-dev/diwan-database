// --- about start ---
// desc: Tests the PostgreSQL states that count only when the server answered: resources, I/O
//   errors, access denied, corruption and read-only.
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import org.aristonis.diwan.database.driver.DiwanErrorCodes;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.aristonis.diwan.database.jdbc.JdbcFailures;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PostgresServerAnswerKindsTest {

    private static final String PRODUCT = "PostgreSQL";

    private static DriverException server(String state) {
        return JdbcFailures.translate(PostgresServerFailure.answered(state), PRODUCT);
    }

    private static DriverException driverRaised(String state) {
        return JdbcFailures.translate(PostgresServerFailure.raised(state), PRODUCT);
    }

    private static DriverException plain(String state) {
        return JdbcFailures.translate(new SQLException("raw text", state, 0), PRODUCT);
    }

    private static boolean has(DriverException failure, DriverFailureKind kind) {
        return failure.kinds().contains(kind);
    }

    // --- insufficient resources (classes 53 and 54) ---

    @ParameterizedTest
    @ValueSource(strings = {"53000", "53100", "53200", "53300", "53400", "54000", "54001", "54011", "54023"})
    void serverRaisedClassesFiftyThreeAndFiftyFourAreResources(String state) {
        DriverException failure = server(state);

        assertTrue(has(failure, DriverFailureKind.INSUFFICIENT_RESOURCES));
        assertEquals("DWN-RES-0001", DiwanErrorCodes.codeOf(failure.kinds()));
        assertTrue(failure.isFromServer());
    }

    @ParameterizedTest
    @ValueSource(strings = {"53200", "53300", "54000"})
    void driverRaisedResourceStatesGiveNoKind(String state) {
        DriverException failure = driverRaised(state);

        assertFalse(has(failure, DriverFailureKind.INSUFFICIENT_RESOURCES));
        assertFalse(failure.isFromServer());
    }

    @ParameterizedTest
    @ValueSource(strings = {"55000", "55P03", "5", "53", "530", "", "530000"})
    void otherClassesAndMalformedStatesAreNotResources(String state) {
        assertFalse(has(server(state), DriverFailureKind.INSUFFICIENT_RESOURCES));
    }

    @Test
    void aNullStateIsNotAResourceOrAnIoError() {
        assertFalse(has(server(null), DriverFailureKind.INSUFFICIENT_RESOURCES));
        assertFalse(has(server(null), DriverFailureKind.IO_ERROR));
    }

    @Test
    void resourceWordsInTheMessageAreNotASource() {
        SQLException failure = new SQLException("database or disk is full, out of memory", null, 0);

        assertFalse(has(JdbcFailures.translate(failure, PRODUCT), DriverFailureKind.INSUFFICIENT_RESOURCES));
    }

    // --- I/O errors (class 58) ---

    @ParameterizedTest
    @ValueSource(strings = {"58000", "58030", "58P01", "58P02", "58P03"})
    void serverRaisedClassFiftyEightIsAnIoError(String state) {
        DriverException failure = server(state);

        assertTrue(has(failure, DriverFailureKind.IO_ERROR));
        assertEquals("DWN-STO-0001", DiwanErrorCodes.codeOf(failure.kinds()));
        assertTrue(failure.isFromServer());
    }

    @ParameterizedTest
    @ValueSource(strings = {"58030", "58000"})
    void driverRaisedIoStatesGiveNoKind(String state) {
        DriverException failure = driverRaised(state);

        assertFalse(has(failure, DriverFailureKind.IO_ERROR));
        assertFalse(failure.isFromServer());
    }

    @ParameterizedTest
    @ValueSource(strings = {"57P01", "XX001", "5", "58", "580", "", "580300"})
    void otherClassesAndMalformedStatesAreNotIoErrors(String state) {
        assertFalse(has(server(state), DriverFailureKind.IO_ERROR));
    }

    @Test
    void aLostConnectionOverAnIoStateStaysConnectionLost() {
        SQLException lost = new SQLException("connection reset", "08006", 0);
        lost.initCause(PostgresServerFailure.answered("58030"));

        DriverException failure = JdbcFailures.translate(lost, PRODUCT);

        assertTrue(has(failure, DriverFailureKind.CONNECTION_LOST));
        assertEquals("DWN-CNX-0001", DiwanErrorCodes.codeOf(failure.kinds()));
    }

    @Test
    void ioWordsInTheMessageAreNotASource() {
        SQLException failure = new SQLException("disk I/O error, could not write file", null, 0);

        assertFalse(has(JdbcFailures.translate(failure, PRODUCT), DriverFailureKind.IO_ERROR));
    }

    // --- access denied ---

    @Test
    void privilegeStatesFromTheServerGiveTheKindAndTheCode() {
        for (String state : new String[] {"42501", "0P000", "0L000", "0LP01"}) {
            DriverException failure = server(state);

            assertTrue(has(failure, DriverFailureKind.ACCESS_DENIED), state);
            assertEquals("DWN-ACC-0002", failure.error().code());
        }
    }

    @Test
    void privilegeStatesNeverBecomeConnectionOrConcurrencyKinds() {
        DriverException failure = server("42501");

        assertFalse(has(failure, DriverFailureKind.CONNECTION_LOST));
        assertFalse(has(failure, DriverFailureKind.CONCURRENCY));
    }

    @Test
    void privilegeStatesWithoutAServerAnswerGiveNoKind() {
        for (String state : new String[] {"42501", "0P000", "0L000", "0LP01"}) {
            assertFalse(has(plain(state), DriverFailureKind.ACCESS_DENIED), state);
        }
    }

    @Test
    void authenticationStatesAndOtherStatesAreNotAccessDenied() {
        for (String state : new String[] {"28000", "28P01", "42P01", "42601", "42703", "42883"}) {
            assertFalse(has(server(state), DriverFailureKind.ACCESS_DENIED), state);
        }
    }

    @Test
    void permissionWordsInTheMessageAreNotASource() {
        SQLException failure = new SQLException("permission denied for table users", null, 0);

        assertFalse(has(JdbcFailures.translate(failure, PRODUCT), DriverFailureKind.ACCESS_DENIED));
    }

    // --- corruption ---

    @Test
    void corruptionStatesFromTheServerGiveTheKindAndTheCode() {
        for (String state : new String[] {"XX001", "XX002"}) {
            DriverException failure = server(state);

            assertTrue(has(failure, DriverFailureKind.CORRUPTION), state);
            assertEquals("DWN-STO-0002", failure.error().code());
        }
    }

    @Test
    void corruptionStatesWithoutAServerAnswerGiveNoKind() {
        assertFalse(has(plain("XX001"), DriverFailureKind.CORRUPTION));
        assertFalse(has(plain("XX002"), DriverFailureKind.CORRUPTION));
    }

    @Test
    void theInternalErrorStateIsNotCorruption() {
        assertFalse(has(server("XX000"), DriverFailureKind.CORRUPTION));
    }

    @Test
    void corruptionWordsInTheMessageAreNotASource() {
        SQLException failure = new SQLException("database disk image is malformed", null, 0);

        assertFalse(has(JdbcFailures.translate(failure, PRODUCT), DriverFailureKind.CORRUPTION));
    }

    // --- read-only ---

    @Test
    void theReadOnlyStateFromTheServerGivesTheKindAndTheCode() {
        DriverException failure = server("25006");

        assertTrue(has(failure, DriverFailureKind.READ_ONLY));
        assertEquals("DWN-ACC-0001", failure.error().code());
    }

    @Test
    void theReadOnlyStateWithoutAServerAnswerGivesNoKind() {
        assertFalse(has(plain("25006"), DriverFailureKind.READ_ONLY));
    }

    @Test
    void aServerStateOfAnotherCodeIsNotReadOnly() {
        assertFalse(has(server("25P02"), DriverFailureKind.READ_ONLY));
    }

    @Test
    void readOnlyWordsInTheMessageAreNotASource() {
        SQLException failure = new SQLException("cannot execute INSERT in a read-only transaction", null, 0);

        assertFalse(has(JdbcFailures.translate(failure, PRODUCT), DriverFailureKind.READ_ONLY));
    }
}
