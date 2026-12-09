// --- about start ---
// desc: Tests that plain migration table names are accepted and SQL-like names refused.
// --- about end ---
package org.aristonis.diwan.database.migrations;

import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.migrations.internal.MigrationNames;
import org.aristonis.diwan.database.migrations.MigrationEntryTest;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class MigrationNamesTest {

    @Test
    void acceptsPlainLowercaseTableNames() {
        assertEquals("migrations", MigrationNames.checkTable("migrations"));
        assertEquals("_app_migrations2", MigrationNames.checkTable("_app_migrations2"));
        assertEquals(63, MigrationNames.checkTable(MigrationEntryTest.repeat('m', 63)).length());
    }

    @Test
    void refusesTableNamesThatCouldCarrySql() {
        String[] bad = {"", "my table", "t\"x", "t;drop", "1table", "Migrations", "t-x", "t.x",
            MigrationEntryTest.repeat('m', 64)};
        DiwanDatabaseException reference =
                assertThrows(DiwanDatabaseException.class, () -> MigrationNames.checkTable("t;drop"));
        assertEquals(DiwanDatabaseErrorCode.INVALID_MIGRATIONS_TABLE_NAME, reference.errorCode());
        String fixedMessage = reference.getMessage();
        for (String name : bad) {
            DiwanDatabaseException error =
                    assertThrows(DiwanDatabaseException.class, () -> MigrationNames.checkTable(name));
            assertEquals(DiwanDatabaseErrorCode.INVALID_MIGRATIONS_TABLE_NAME, error.errorCode());
            assertEquals(fixedMessage, error.getMessage(), "the message never echoes the name");
        }
        assertThrows(NullPointerException.class, () -> MigrationNames.checkTable(null));
    }
}
