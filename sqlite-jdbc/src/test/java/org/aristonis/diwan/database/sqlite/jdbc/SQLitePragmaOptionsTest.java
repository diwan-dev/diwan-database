// --- about start ---
// desc: Tests that busy timeout, synchronous and foreign key options from the URL reach the
//   database.
// --- about end ---
package org.aristonis.diwan.database.sqlite.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.aristonis.diwan.database.manager.DatabaseManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** SQLite settings given in the connection URL reach the database as pragmas. */
class SQLitePragmaOptionsTest {

    @TempDir
    Path folder;

    private DatabaseManager managerOver(String query) {
        String url = "jdbc:sqlite:" + folder.resolve("pragma.db") + query;
        return ManagerFixtures.manager(
                TestConfigs.connection("main", TestConfigs.map("driver", "sqlite", "url", url)));
    }

    private static int number(Object value) {
        return ((Number) value).intValue();
    }

    @Test
    void aBusyTimeoutInTheUrlReachesTheDatabase() {
        try (DatabaseManager manager = managerOver("?busy_timeout=1234")) {
            assertEquals(1234, number(manager.connection().scalar("pragma busy_timeout").orElseThrow()));
        }
    }

    @Test
    void aSynchronousSettingInTheUrlReachesTheDatabase() {
        try (DatabaseManager manager = managerOver("?synchronous=OFF")) {
            assertEquals(0, number(manager.connection().scalar("pragma synchronous").orElseThrow()));
        }
    }

    @Test
    void foreignKeyEnforcementStaysOnNextToOtherUrlSettings() {
        try (DatabaseManager manager = managerOver("?synchronous=NORMAL")) {
            assertEquals(1, number(manager.connection().scalar("pragma foreign_keys").orElseThrow()));
            assertEquals(1, number(manager.connection().scalar("pragma synchronous").orElseThrow()));
        }
    }
}
