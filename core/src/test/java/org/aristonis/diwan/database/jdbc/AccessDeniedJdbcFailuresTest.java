// --- about start ---
// desc: Tests that SQLite's permission and authorization codes and PostgreSQL's privilege states
//   give the access denied kind.
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.junit.jupiter.api.Test;

/** An access denied failure is recognised by a result code or a server-raised SQL state, never by message text. */
class AccessDeniedJdbcFailuresTest {

    private static final String ACCESS_DENIED_CODE = "DWN-ACC-0002";

    private static DriverException translate(String state, int code, String product) {
        return JdbcFailures.translate(new SQLException("raw text", state, code), product);
    }

    private static boolean isDenied(DriverException failure) {
        return failure.kinds().contains(DriverFailureKind.ACCESS_DENIED);
    }

    private static DriverException server(String state) {
        return JdbcFailures.translate(new JdbcFailuresTest.ServerSideException(state, new Object()), "PostgreSQL");
    }

    @Test
    void sqlitePermAndAuthGiveTheKindAndTheCode() {
        for (int code : new int[] {3, 23}) {
            DriverException failure = translate(null, code, "SQLite");

            assertTrue(isDenied(failure), "code " + code);
            assertEquals(ACCESS_DENIED_CODE, failure.error().code());
        }
    }

    @Test
    void extendedSqlitePermAndAuthCodesGiveTheKind() {
        assertTrue(isDenied(translate(null, 3 | (1 << 8), "SQLite")));
        assertTrue(isDenied(translate(null, 23 | (1 << 8), "SQLite")));
    }

    @Test
    void otherSqliteCodesGiveNoKind() {
        for (int code : new int[] {0, 1, 5, 8, 22, 24}) {
            assertFalse(isDenied(translate(null, code, "SQLite")), "code " + code);
        }
    }

    @Test
    void otherFamiliesThatShareTheLowByteGiveNoKind() {
        assertFalse(isDenied(translate("42000", 1044, "MySQL")));
        assertFalse(isDenied(translate("28000", 1045, "MySQL")));
        assertFalse(isDenied(translate("HY000", 3, "MySQL")));
        assertFalse(isDenied(translate("HY000", 23, "Oracle")));
        assertFalse(isDenied(translate("HY000", 3, "PostgreSQL")));
    }

    @Test
    void postgresPrivilegeStatesFromTheServerGiveTheKindAndTheCode() {
        for (String state : new String[] {"42501", "0P000", "0L000", "0LP01"}) {
            DriverException failure = server(state);

            assertTrue(isDenied(failure), state);
            assertEquals(ACCESS_DENIED_CODE, failure.error().code());
        }
    }

    @Test
    void privilegeStatesNeverBecomeConnectionOrConcurrencyKinds() {
        DriverException failure = server("42501");

        assertFalse(failure.kinds().contains(DriverFailureKind.CONNECTION_LOST));
        assertFalse(failure.kinds().contains(DriverFailureKind.CONCURRENCY));
    }

    @Test
    void privilegeStatesWithoutAServerAnswerGiveNoKind() {
        for (String state : new String[] {"42501", "0P000", "0L000", "0LP01"}) {
            assertFalse(isDenied(translate(state, 0, "PostgreSQL")), state);
        }
    }

    @Test
    void authenticationStatesAndOtherStatesGiveNoKind() {
        for (String state : new String[] {"28000", "28P01", "42P01", "42601", "42703", "42883"}) {
            assertFalse(isDenied(server(state)), state);
        }
    }

    @Test
    void theStateIsNotReadOnOtherFamilies() {
        assertFalse(isDenied(translate("42501", 0, "SQLite")));
        assertFalse(isDenied(translate("42501", 0, "MySQL")));
    }

    @Test
    void messageTextAloneGivesNoKind() {
        assertFalse(isDenied(JdbcFailures.translate(
                new SQLException("access permission denied: authorization denied", null, 0), "SQLite")));
        assertFalse(isDenied(JdbcFailures.translate(
                new SQLException("permission denied for table users", null, 0), "PostgreSQL")));
    }
}
