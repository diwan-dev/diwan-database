// --- about start ---
// desc: Tests that the core reads no read-only kind from the result codes or states of other
//   families.
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.sql.SQLException;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.junit.jupiter.api.Test;

/** A read-only failure is recognised by a result code, never by message text. */
class ReadOnlyJdbcFailuresTest {

    private static DriverException translate(String state, int code, String product) {
        return JdbcFailures.translate(new SQLException("raw text", state, code), product);
    }

    @Test
    void mysqlCodesThatShareTheLowByteGiveNoKind() {
        assertFalse(translate("HY000", 1032, "MySQL").kinds().contains(DriverFailureKind.READ_ONLY));
        assertFalse(translate("HY000", 1290, "MySQL").kinds().contains(DriverFailureKind.READ_ONLY));
        assertFalse(translate("HY000", 8, "MySQL").kinds().contains(DriverFailureKind.READ_ONLY));
        assertFalse(translate("HY000", 8, "Oracle").kinds().contains(DriverFailureKind.READ_ONLY));
    }

    @Test
    void theStateIsNotReadOnOtherFamilies() {
        assertFalse(translate("25006", 0, "MySQL").kinds().contains(DriverFailureKind.READ_ONLY));
    }
}
