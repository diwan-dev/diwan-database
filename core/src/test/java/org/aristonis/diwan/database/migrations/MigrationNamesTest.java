// --- about start ---
// desc: Tests that plain migration table names are accepted and SQL-like names refused.
// --- about end ---
package org.aristonis.diwan.database.migrations;

import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.migrations.internal.MigrationNames;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;


import java.util.function.ToIntFunction;
import org.junit.jupiter.api.Test;

class MigrationNamesTest {

    private static final int LIMIT = 63;
    private static final ToIntFunction<String> LENGTH = String::length;
    private static final String SUPPLEMENTARY = new String(Character.toChars(0x1F600));

    @Test
    void acceptsPlainLowercaseTableNames() {
        assertEquals("migrations", MigrationNames.checkTable("migrations", LIMIT, LENGTH));
        assertEquals("_app_migrations2", MigrationNames.checkTable("_app_migrations2", LIMIT, LENGTH));
        assertEquals(63, MigrationNames.checkTable(MigrationEntryTest.repeat('m', 63), LIMIT, LENGTH).length());
    }

    @Test
    void refusesTableNamesThatCouldCarrySql() {
        String[] bad = {"", "my table", "t\"x", "t;drop", "1table", "Migrations", "t-x", "t.x",
            MigrationEntryTest.repeat('m', 64)};
        DiwanDatabaseException reference =
                assertThrows(DiwanDatabaseException.class, () -> MigrationNames.checkTable("t;drop", LIMIT, LENGTH));
        assertEquals(MigrationErrorCode.INVALID_MIGRATIONS_TABLE_NAME, reference.errorCode());
        String fixedMessage = reference.getMessage();
        for (String name : bad) {
            DiwanDatabaseException error =
                    assertThrows(DiwanDatabaseException.class, () -> MigrationNames.checkTable(name, LIMIT, LENGTH));
            assertEquals(MigrationErrorCode.INVALID_MIGRATIONS_TABLE_NAME, error.errorCode());
            assertEquals(fixedMessage, error.getMessage(), "the message never echoes the name");
        }
        assertThrows(NullPointerException.class, () -> MigrationNames.checkTable(null, LIMIT, LENGTH));
    }

    @Test
    void tableLimitFollowsTheGivenLimitAndCounter() {
        String name = MigrationEntryTest.repeat('m', 100);

        assertEquals(100, MigrationNames.checkTable(name, 100, LENGTH).length());
        DiwanDatabaseException error =
                assertThrows(DiwanDatabaseException.class, () -> MigrationNames.checkTable(name, 99, LENGTH));
        assertEquals(MigrationErrorCode.INVALID_MIGRATIONS_TABLE_NAME, error.errorCode());
        assertThrows(NullPointerException.class, () -> MigrationNames.checkTable("t", LIMIT, null));
    }

    @Test
    void nameLimitCountsCodePoints() {
        String atLimit = MigrationEntryTest.repeat('a', 190) + SUPPLEMENTARY;
        String overLimit = MigrationEntryTest.repeat('a', 191) + SUPPLEMENTARY;

        assertEquals(atLimit, MigrationNames.checkName(atLimit));
        DiwanDatabaseException error =
                assertThrows(DiwanDatabaseException.class, () -> MigrationNames.checkName(overLimit));
        assertEquals(MigrationErrorCode.INVALID_MIGRATION_NAME, error.errorCode());
    }
}
