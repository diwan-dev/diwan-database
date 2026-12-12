// --- about start ---
// desc: Tests that the core reads no access denied kind from the result codes or states of other
//   families.
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.sql.SQLException;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.junit.jupiter.api.Test;

/** An access denied failure is recognised by a result code, never by message text. */
class AccessDeniedJdbcFailuresTest {

    private static final String ACCESS_DENIED_CODE = "DWN-ACC-0002";

    private static DriverException translate(String state, int code, String product) {
        return JdbcFailures.translate(new SQLException("raw text", state, code), product);
    }

    private static boolean isDenied(DriverException failure) {
        return failure.kinds().contains(DriverFailureKind.ACCESS_DENIED);
    }

    @Test
    void otherFamiliesThatShareTheLowByteGiveNoKind() {
        assertFalse(isDenied(translate("42000", 1044, "MySQL")));
        assertFalse(isDenied(translate("28000", 1045, "MySQL")));
        assertFalse(isDenied(translate("HY000", 3, "MySQL")));
        assertFalse(isDenied(translate("HY000", 23, "Oracle")));
    }

    @Test
    void theStateIsNotReadOnOtherFamilies() {
        assertFalse(isDenied(translate("42501", 0, "MySQL")));
    }
}
