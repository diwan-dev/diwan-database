// --- about start ---
// desc: Tests that memory and disk limits map to the insufficient resources kind for SQLite and
//   PostgreSQL results.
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
 * Insufficient resources: SQLite codes 7 and 13 and PostgreSQL classes 53 and 54 from the server.
 *
 * <p>There is no live test: disk full and out of memory cannot be triggered cheaply, so fixtures stand
 * in for the driver.
 */
class ResourcesJdbcFailuresTest {

    private static DriverException sqlite(int code) {
        return JdbcFailures.translate(new SQLException("raw text with secret@x", null, code), "SQLite");
    }

    private static DriverException pg(String state, boolean isFromServer) {
        return JdbcFailures.translate(
                new JdbcFailuresTest.ServerSideException(state, isFromServer ? new Object() : null), "PostgreSQL");
    }

    private static void assertResources(DriverException failure) {
        assertTrue(failure.kinds().contains(DriverFailureKind.INSUFFICIENT_RESOURCES));
        assertEquals("DWN-RES-0001", DiwanErrorCodes.codeOf(failure.kinds()));
    }

    @ParameterizedTest
    @ValueSource(ints = {7, 13})
    void sqlitePrimaryCodesAreResources(int code) {
        assertResources(sqlite(code));
    }

    @Test
    void sqliteExtendedFullAndNomemCodesReadAsTheirPrimary() {
        assertResources(sqlite(7 + 256));
        assertResources(sqlite(13 + 256));
    }

    @Test
    void ioErrNomemStaysOnTheIoSide() {
        assertFalse(sqlite(3082).kinds().contains(DriverFailureKind.INSUFFICIENT_RESOURCES));
    }

    @Test
    void otherSqliteCodesAndZeroGiveNoKind() {
        assertFalse(sqlite(0).kinds().contains(DriverFailureKind.INSUFFICIENT_RESOURCES));
        assertFalse(sqlite(8).kinds().contains(DriverFailureKind.INSUFFICIENT_RESOURCES));
    }

    @Test
    void anotherFamilyVendorNumberGivesNoKind() {
        // MySQL 1290 and 1032 end in the bytes 10 and 8; MySQL 1013 ends in 245; 1031 ends in 7.
        assertFalse(JdbcFailures.translate(new SQLException("x", "HY000", 1031), "MySQL").kinds()
                .contains(DriverFailureKind.INSUFFICIENT_RESOURCES));
        assertFalse(JdbcFailures.translate(new SQLException("x", "HY000", 269), "MySQL").kinds()
                .contains(DriverFailureKind.INSUFFICIENT_RESOURCES));
    }

    @ParameterizedTest
    @ValueSource(strings = {"53000", "53100", "53200", "53300", "53400", "54000", "54001", "54011", "54023"})
    void serverRaisedPostgresClassesFiftyThreeAndFiftyFourAreResources(String state) {
        DriverException failure = pg(state, true);

        assertResources(failure);
        assertTrue(failure.isFromServer());
    }

    @ParameterizedTest
    @ValueSource(strings = {"53200", "53300", "54000"})
    void driverRaisedPostgresStatesGiveNoKind(String state) {
        DriverException failure = pg(state, false);

        assertFalse(failure.kinds().contains(DriverFailureKind.INSUFFICIENT_RESOURCES));
        assertFalse(failure.isFromServer());
    }

    @ParameterizedTest
    @ValueSource(strings = {"55000", "55P03", "5", "53", "530", "", "530000"})
    void otherClassesAndMalformedStatesGiveNoKind(String state) {
        assertFalse(pg(state, true).kinds().contains(DriverFailureKind.INSUFFICIENT_RESOURCES));
    }

    @Test
    void aNullStateGivesNoKind() {
        assertFalse(pg(null, true).kinds().contains(DriverFailureKind.INSUFFICIENT_RESOURCES));
    }

    @Test
    void messageWordsAreNotASource() {
        SQLException failure = new SQLException("database or disk is full, out of memory", null, 0);

        assertFalse(JdbcFailures.translate(failure, "SQLite").kinds()
                .contains(DriverFailureKind.INSUFFICIENT_RESOURCES));
        assertFalse(JdbcFailures.translate(failure, "PostgreSQL").kinds()
                .contains(DriverFailureKind.INSUFFICIENT_RESOURCES));
    }
}
