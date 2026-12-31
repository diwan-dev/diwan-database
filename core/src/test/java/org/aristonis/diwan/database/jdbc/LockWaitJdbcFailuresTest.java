// --- about start ---
// desc: Tests that the numbers of other families are not lock wait timeouts.
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.sql.SQLException;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.junit.jupiter.api.Test;

class LockWaitJdbcFailuresTest {

    private static DriverException translate(String state, int code, String product) {
        return JdbcFailures.translate(new SQLException("raw text", state, code), product);
    }

    @Test
    void numbersOfOtherFamiliesAreNotLockWaits() {
        assertFalse(translate("40001", 1205, "Microsoft SQL Server").kinds()
                .contains(DriverFailureKind.LOCK_WAIT_TIMEOUT));
        assertFalse(translate("HY000", 1205, "MySQL").kinds().contains(DriverFailureKind.LOCK_WAIT_TIMEOUT));
        assertFalse(translate("HY000", 773, "MySQL").kinds().contains(DriverFailureKind.LOCK_WAIT_TIMEOUT));
    }
}
