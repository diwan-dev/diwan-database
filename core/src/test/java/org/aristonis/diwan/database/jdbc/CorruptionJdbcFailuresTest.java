// --- about start ---
// desc: SQLite corruption codes and PostgreSQL corruption states give the corruption kind.
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.junit.jupiter.api.Test;

/** A corruption failure is recognised by a result code or a server-raised SQL state, never by message text. */
class CorruptionJdbcFailuresTest {

    private static final String CORRUPTION_CODE = "DWN-STO-0002";

    private static DriverException translate(String state, int code, String product) {
        return JdbcFailures.translate(new SQLException("raw text", state, code), product);
    }

    private static boolean isCorruption(DriverException failure) {
        return failure.kinds().contains(DriverFailureKind.CORRUPTION);
    }

    private static void assertCorruption(DriverException failure) {
        assertTrue(isCorruption(failure));
        assertEquals(CORRUPTION_CODE, failure.error().code());
    }

    @Test
    void sqliteCorruptAndNotADatabaseGiveTheKindAndTheCode() {
        assertCorruption(translate(null, 11, "SQLite"));
        assertCorruption(translate(null, 26, "SQLite"));
    }

    @Test
    void everyExtendedSqliteCorruptCodeGivesTheKind() {
        for (int code : new int[] {267, 523, 779}) {
            assertCorruption(translate(null, code, "SQLite"));
        }
    }

    @Test
    void otherSqliteCodesGiveNoCorruptionKind() {
        for (int code : new int[] {0, 10, 12, 25, 27, 8202, 8458, 3082}) {
            assertFalse(isCorruption(translate(null, code, "SQLite")), "code " + code);
        }
    }

    @Test
    void otherFamiliesSharingTheLowByteGiveNoKind() {
        assertFalse(isCorruption(translate("HY000", 11, "MySQL")));
        assertFalse(isCorruption(translate("HY000", 26, "Oracle")));
        assertFalse(isCorruption(translate("HY000", 267, "MySQL")));
    }

    @Test
    void postgresCorruptionStatesFromTheServerGiveTheKindAndTheCode() {
        assertCorruption(JdbcFailures.translate(new JdbcFailuresTest.ServerSideException("XX001", new Object()), "PostgreSQL"));
        assertCorruption(JdbcFailures.translate(new JdbcFailuresTest.ServerSideException("XX002", new Object()), "PostgreSQL"));
    }

    @Test
    void postgresCorruptionStatesWithoutAServerAnswerGiveNoKind() {
        assertFalse(isCorruption(translate("XX001", 0, "PostgreSQL")));
        assertFalse(isCorruption(translate("XX002", 0, "PostgreSQL")));
    }

    @Test
    void theInternalErrorStateGivesNoKind() {
        assertFalse(isCorruption(JdbcFailures.translate(new JdbcFailuresTest.ServerSideException("XX000", new Object()), "PostgreSQL")));
    }

    @Test
    void theStateIsNotReadOnOtherFamilies() {
        assertFalse(isCorruption(translate("XX001", 0, "SQLite")));
        assertFalse(isCorruption(translate("XX002", 0, "MySQL")));
    }

    @Test
    void messageTextAloneGivesNoKind() {
        SQLException failure = new SQLException("database disk image is malformed", null, 0);

        assertFalse(isCorruption(JdbcFailures.translate(failure, "SQLite")));
        assertFalse(isCorruption(JdbcFailures.translate(new SQLException("file is not a database"), "SQLite")));
    }
}
