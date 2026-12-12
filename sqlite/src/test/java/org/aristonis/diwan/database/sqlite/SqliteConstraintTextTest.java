// --- about start ---
// desc: Tests extraction of constraint names, tables and columns from SQLite driver error
//   messages.
// --- about end ---
package org.aristonis.diwan.database.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import org.aristonis.diwan.database.driver.ConstraintDetails;
import org.junit.jupiter.api.Test;

class SqliteConstraintTextTest {

    @Test
    void uniqueGivesTheColumnsAfterTheDot() {
        ConstraintDetails details = SqliteConstraintText.details("UNIQUE constraint failed: t.a, t.b");

        assertEquals(Arrays.asList("a", "b"), details.columns());
        assertFalse(details.key().isPresent());
    }

    @Test
    void notNullGivesTheColumn() {
        assertEquals(Arrays.asList("a"),
                SqliteConstraintText.details("NOT NULL constraint failed: t.a").columns());
    }

    @Test
    void columnsStopBeforeTheAndroidCodeSuffixAndTheClosingBracket() {
        assertEquals(Arrays.asList("email"), SqliteConstraintText.details(
                "UNIQUE constraint failed: u.email (code 2067 SQLITE_CONSTRAINT_UNIQUE)").columns());
        assertEquals(Arrays.asList("email"), SqliteConstraintText.details(
                "[SQLITE_CONSTRAINT_UNIQUE] A UNIQUE constraint failed (UNIQUE constraint failed: u.email)")
                .columns());
    }

    @Test
    void checkGivesTheNameAsKey() {
        assertEquals("positive",
                SqliteConstraintText.details("CHECK constraint failed: positive").key().orElseThrow());
        assertEquals("positive", SqliteConstraintText.details(
                "CHECK constraint failed: positive (code 275 SQLITE_CONSTRAINT_CHECK)").key().orElseThrow());
        assertEquals("positive", SqliteConstraintText.details(
                "[SQLITE_CONSTRAINT_CHECK] A CHECK constraint failed (CHECK constraint failed: positive)")
                .key().orElseThrow());
    }

    @Test
    void foreignKeyAndOtherTextGiveNothing() {
        for (String text : new String[] {"FOREIGN KEY constraint failed", "no such table: x", "", null}) {
            ConstraintDetails details = SqliteConstraintText.details(text);
            assertFalse(details.key().isPresent());
            assertTrue(details.columns().isEmpty());
        }
    }

    @Test
    void namesLongerThan128CharactersAreDropped() {
        String longName = new String(new char[129]).replace('\0', 'x');

        assertTrue(SqliteConstraintText.details("NOT NULL constraint failed: t." + longName)
                .columns().isEmpty());
        assertFalse(SqliteConstraintText.details("CHECK constraint failed: " + longName).key().isPresent());
    }

    @Test
    void tableIsReadOnlyWhenOneTableIsNamed() {
        assertEquals("users", SqliteConstraintText.details("UNIQUE constraint failed: users.email")
                .table().orElseThrow());
        assertEquals("users", SqliteConstraintText.details("UNIQUE constraint failed: users.a, users.b")
                .table().orElseThrow());
        assertFalse(SqliteConstraintText.details("UNIQUE constraint failed: users.a, other.b")
                .table().isPresent());
        assertFalse(SqliteConstraintText.details("FOREIGN KEY constraint failed").table().isPresent());
        assertFalse(SqliteConstraintText.details("CHECK constraint failed: x").table().isPresent());
        assertFalse(SqliteConstraintText.details(null).table().isPresent());
    }
}
