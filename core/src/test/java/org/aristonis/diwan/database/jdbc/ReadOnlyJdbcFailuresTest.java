// --- about start ---
// desc: SQLite's read-only code and PostgreSQL's read-only state give the read-only kind.
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.junit.jupiter.api.Test;

/** A read-only failure is recognised by a result code or a server-raised SQL state, never by message text. */
class ReadOnlyJdbcFailuresTest {

    private static final String READ_ONLY_CODE = "DWN-ACC-0001";

    private static DriverException translate(String state, int code, String product) {
        return JdbcFailures.translate(new SQLException("raw text", state, code), product);
    }

    private static void assertReadOnly(DriverException failure) {
        assertTrue(failure.kinds().contains(DriverFailureKind.READ_ONLY));
        assertEquals(READ_ONLY_CODE, failure.error().code());
    }

    @Test
    void sqliteReadOnlyCodeGivesTheKindAndTheCode() {
        assertReadOnly(translate(null, 8, "SQLite"));
    }

    @Test
    void everyExtendedSqliteReadOnlyCodeGivesTheKind() {
        for (int code : new int[] {264, 520, 776, 1032, 1288, 1544}) {
            assertReadOnly(translate(null, code, "SQLite"));
        }
    }

    @Test
    void otherSqliteCodesGiveNoReadOnlyKind() {
        for (int code : new int[] {0, 5, 7, 9, 10, 19, 1033}) {
            assertFalse(translate(null, code, "SQLite").kinds().contains(DriverFailureKind.READ_ONLY), "code " + code);
        }
    }

    @Test
    void mysqlCodesThatShareTheLowByteGiveNoKind() {
        assertFalse(translate("HY000", 1032, "MySQL").kinds().contains(DriverFailureKind.READ_ONLY));
        assertFalse(translate("HY000", 1290, "MySQL").kinds().contains(DriverFailureKind.READ_ONLY));
        assertFalse(translate("HY000", 8, "MySQL").kinds().contains(DriverFailureKind.READ_ONLY));
        assertFalse(translate("HY000", 8, "Oracle").kinds().contains(DriverFailureKind.READ_ONLY));
    }

    @Test
    void postgresReadOnlyStateFromTheServerGivesTheKindAndTheCode() {
        assertReadOnly(JdbcFailures.translate(new JdbcFailuresTest.ServerSideException("25006", new Object()), "PostgreSQL"));
    }

    @Test
    void postgresReadOnlyStateWithoutAServerAnswerGivesNoKind() {
        assertFalse(translate("25006", 0, "PostgreSQL").kinds().contains(DriverFailureKind.READ_ONLY));
    }

    @Test
    void aServerStateOfAnotherCodeGivesNoReadOnlyKind() {
        assertFalse(JdbcFailures.translate(new JdbcFailuresTest.ServerSideException("25P02", new Object()), "PostgreSQL").kinds()
                .contains(DriverFailureKind.READ_ONLY));
    }

    @Test
    void theStateIsNotReadOnOtherFamilies() {
        assertFalse(translate("25006", 0, "SQLite").kinds().contains(DriverFailureKind.READ_ONLY));
        assertFalse(translate("25006", 0, "MySQL").kinds().contains(DriverFailureKind.READ_ONLY));
    }

    @Test
    void messageTextAloneGivesNoKind() {
        SQLException failure = new SQLException("attempt to write a readonly database", null, 0);

        assertFalse(JdbcFailures.translate(failure, "SQLite").kinds().contains(DriverFailureKind.READ_ONLY));
    }
}
