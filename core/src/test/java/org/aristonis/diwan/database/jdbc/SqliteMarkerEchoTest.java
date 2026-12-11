// --- about start ---
// desc: SQLite message text echoing a constraint marker does not override the result code.
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.EnumSet;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.junit.jupiter.api.Test;

class SqliteMarkerEchoTest {

    private static DriverException translate(String message, int code) {
        return JdbcFailures.translate(new SQLException(message, null, code), "SQLite");
    }

    @Test
    void anErrorCodeMessageEchoingNotNullIsNotANotNullViolation() {
        DriverException error = translate("[SQLITE_ERROR] SQL error (no such column: NOT NULL constraint failed: t.a)", 1);

        assertFalse(error.kinds().contains(DriverFailureKind.NOT_NULL_VIOLATION));
        assertTrue(error.error().columns().isEmpty());
    }

    @Test
    void anErrorCodeMessageEchoingCheckIsNotACheckViolation() {
        DriverException error = translate("[SQLITE_ERROR] SQL error (no such table: CHECK constraint failed: x)", 1);

        assertFalse(error.kinds().contains(DriverFailureKind.CHECK_VIOLATION));
        assertFalse(error.error().key().isPresent());
    }

    @Test
    void normalSqliteMessagesStillGiveTheirKindsAndDetails() {
        DriverException unique = translate(
                "[SQLITE_CONSTRAINT_UNIQUE] A UNIQUE constraint failed (UNIQUE constraint failed: u.email)", 19);
        DriverException notNull = translate(
                "[SQLITE_CONSTRAINT_NOTNULL] A NOT NULL constraint failed (NOT NULL constraint failed: t.a)", 19);
        DriverException foreign = translate("[SQLITE_CONSTRAINT_FOREIGNKEY] A foreign key constraint failed "
                + "(FOREIGN KEY constraint failed)", 19);

        assertTrue(unique.kinds().contains(DriverFailureKind.UNIQUE_VIOLATION));
        assertEquals(Arrays.asList("email"), unique.error().columns());
        assertTrue(notNull.kinds().contains(DriverFailureKind.NOT_NULL_VIOLATION));
        assertEquals(Arrays.asList("a"), notNull.error().columns());
        assertTrue(foreign.kinds().contains(DriverFailureKind.FOREIGN_KEY_VIOLATION));
        assertTrue(foreign.error().columns().isEmpty());
    }

    @Test
    void theLeadTokenDecidesTheBareConstraintCodeAlone() {
        DriverException unique = translate(
                "[SQLITE_CONSTRAINT_UNIQUE] A UNIQUE constraint failed (UNIQUE constraint failed: t.CHECK constraint failed)",
                19);
        DriverException check = translate(
                "[SQLITE_CONSTRAINT_CHECK] A CHECK constraint failed (CHECK constraint failed: UNIQUE constraint failed)",
                19);

        assertEquals(EnumSet.of(DriverFailureKind.UNIQUE_VIOLATION), unique.kinds());
        assertEquals(EnumSet.of(DriverFailureKind.CHECK_VIOLATION), check.kinds());
    }

    @Test
    void anExactExtendedCodeDecidesWithoutText() {
        assertEquals(EnumSet.of(DriverFailureKind.CHECK_VIOLATION), translate("", 275).kinds());
        assertEquals(EnumSet.of(DriverFailureKind.NOT_NULL_VIOLATION), translate("other text", 1299).kinds());
        assertEquals(EnumSet.of(DriverFailureKind.CHECK_VIOLATION),
                translate("NOT NULL constraint failed: t.a", 275).kinds());
    }

    @Test
    void aBareConstraintCodeWithoutLeadReadsTheTextOnlyAtItsStart() {
        DriverException start = translate("CHECK constraint failed: UNIQUE constraint failed", 19);
        DriverException echoed = translate("failed: UNIQUE constraint failed", 19);

        assertEquals(EnumSet.of(DriverFailureKind.CHECK_VIOLATION), start.kinds());
        assertTrue(echoed.kinds().isEmpty());
    }
}
