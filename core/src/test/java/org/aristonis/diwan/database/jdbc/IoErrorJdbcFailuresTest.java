// --- about start ---
// desc: Tests that disk and storage failures map to the I/O error kind for SQLite and PostgreSQL
//   results.
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import org.aristonis.diwan.database.driver.DiwanErrorCodes;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * I/O error: SQLite primary code 10 with its extended forms, and PostgreSQL class 58 from the server.
 *
 * <p>There is no live test: a failing disk cannot be triggered cheaply, so fixtures stand in for the
 * driver.
 */
class IoErrorJdbcFailuresTest {

    private static DriverException sqlite(int code) {
        return JdbcFailures.translate(new SQLException("raw text with secret@x", null, code), "SQLite");
    }

    private static DriverException pg(String state, boolean isFromServer) {
        return JdbcFailures.translate(
                new JdbcFailuresTest.ServerSideException(state, isFromServer ? new Object() : null), "PostgreSQL");
    }

    private static void assertIoError(DriverException failure) {
        assertTrue(failure.kinds().contains(DriverFailureKind.IO_ERROR));
        assertEquals("DWN-STO-0001", DiwanErrorCodes.codeOf(failure.kinds()));
    }

    private static boolean isIoError(DriverException failure) {
        return failure.kinds().contains(DriverFailureKind.IO_ERROR);
    }

    @ParameterizedTest
    @ValueSource(ints = {10, 266, 778, 3082, 8202, 8458})
    void sqlitePrimaryAndExtendedCodesAreIoErrors(int code) {
        assertIoError(sqlite(code));
    }

    @Test
    void ioErrNomemStaysIoErrorAndNotResources() {
        DriverException failure = sqlite(3082);

        assertIoError(failure);
        assertFalse(failure.kinds().contains(DriverFailureKind.INSUFFICIENT_RESOURCES));
    }

    @Test
    void otherSqliteCodesAndZeroGiveNoKind() {
        assertFalse(isIoError(sqlite(0)));
        assertFalse(isIoError(sqlite(11)));
        assertFalse(isIoError(sqlite(13)));
    }

    @ParameterizedTest
    @ValueSource(ints = {10, 266, 1290, 1032, 18, 1205})
    void anotherFamilyVendorNumberGivesNoKind(int code) {
        assertFalse(isIoError(JdbcFailures.translate(new SQLException("x", "HY000", code), "MySQL")));
        assertFalse(isIoError(JdbcFailures.translate(new SQLException("x", "HY000", code), "Microsoft SQL Server")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"58000", "58030", "58P01", "58P02", "58P03"})
    void serverRaisedPostgresClassFiftyEightIsAnIoError(String state) {
        DriverException failure = pg(state, true);

        assertIoError(failure);
        assertTrue(failure.isFromServer());
    }

    @ParameterizedTest
    @ValueSource(strings = {"58030", "58000"})
    void driverRaisedPostgresStatesGiveNoKind(String state) {
        DriverException failure = pg(state, false);

        assertFalse(isIoError(failure));
        assertFalse(failure.isFromServer());
    }

    @ParameterizedTest
    @ValueSource(strings = {"57P01", "XX001", "5", "58", "580", "", "580300"})
    void otherClassesAndMalformedStatesGiveNoKind(String state) {
        assertFalse(isIoError(pg(state, true)));
    }

    @Test
    void aNullStateGivesNoKind() {
        assertFalse(isIoError(pg(null, true)));
    }

    @Test
    void aLostConnectionOverAnIoStateStaysConnectionLost() {
        SQLException lost = new SQLException("connection reset", "08006", 0);
        lost.initCause(new JdbcFailuresTest.ServerSideException("58030", new Object()));

        DriverException failure = JdbcFailures.translate(lost, "PostgreSQL");

        assertTrue(failure.kinds().contains(DriverFailureKind.CONNECTION_LOST));
        assertEquals("DWN-CNX-0001", DiwanErrorCodes.codeOf(failure.kinds()));
    }

    @Test
    void messageWordsAreNotASource() {
        SQLException failure = new SQLException("disk I/O error, could not write file", null, 0);

        assertFalse(isIoError(JdbcFailures.translate(failure, "SQLite")));
        assertFalse(isIoError(JdbcFailures.translate(failure, "PostgreSQL")));
    }
}
