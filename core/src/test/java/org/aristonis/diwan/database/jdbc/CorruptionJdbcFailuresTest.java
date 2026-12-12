// --- about start ---
// desc: Tests that the core reads no corruption kind from the result codes or states of other
//   families.
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.sql.SQLException;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.junit.jupiter.api.Test;

/** A corruption failure is recognised by a result code, never by message text. */
class CorruptionJdbcFailuresTest {

    private static DriverException translate(String state, int code, String product) {
        return JdbcFailures.translate(new SQLException("raw text", state, code), product);
    }

    private static boolean isCorruption(DriverException failure) {
        return failure.kinds().contains(DriverFailureKind.CORRUPTION);
    }

    @Test
    void otherFamiliesSharingTheLowByteGiveNoKind() {
        assertFalse(isCorruption(translate("HY000", 11, "MySQL")));
        assertFalse(isCorruption(translate("HY000", 26, "Oracle")));
        assertFalse(isCorruption(translate("HY000", 267, "MySQL")));
    }

    @Test
    void theStateIsNotReadOnOtherFamilies() {
        assertFalse(isCorruption(translate("XX002", 0, "MySQL")));
    }
}
