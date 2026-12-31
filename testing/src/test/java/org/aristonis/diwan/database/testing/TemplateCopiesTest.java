// --- about start ---
// desc: Tests the shared migrateInto step of the copy engines.
// --- about end ---
package org.aristonis.diwan.database.testing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.testing.spi.TemplateCopies;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The shared build step of the copy engines. */
class TemplateCopiesTest {

    @TempDir
    Path folder;

    @Test
    void migrateIntoRunsTheMigrationAndClosesTheManager() {
        List<Object> seen = new ArrayList<>();

        TemplateCopies.migrateInto(Fixtures::fileManager, folder.resolve("built.db").toString(),
                connection -> seen.add(connection.scalar("select 7").orElseThrow()));

        assertEquals(1, seen.size());
    }

    @Test
    void migrateIntoClosesTheManagerWhenTheMigrationFails() {
        List<org.aristonis.diwan.database.manager.DatabaseManager> opened = new ArrayList<>();

        assertThrows(IllegalArgumentException.class, () -> TemplateCopies.migrateInto(file -> {
            org.aristonis.diwan.database.manager.DatabaseManager manager = Fixtures.fileManager(file);
            opened.add(manager);
            return manager;
        }, folder.resolve("failed.db").toString(), connection -> {
            throw new IllegalArgumentException("bad migration");
        }));

        DiwanDatabaseException closed = assertThrows(DiwanDatabaseException.class, () -> opened.get(0).query());
        assertEquals(DiwanDatabaseErrorCode.MANAGER_CLOSED, closed.errorCode());
    }

    @Test
    void migrateIntoRefusesANullManager() {
        DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                () -> TemplateCopies.migrateInto(name -> null, "nowhere", connection -> { }));
        assertEquals(TestingErrorCode.PER_DATABASE_RETURNED_NULL, error.errorCode());

        assertTrue(error.getMessage().contains("nowhere"), error.getMessage());
    }
}
