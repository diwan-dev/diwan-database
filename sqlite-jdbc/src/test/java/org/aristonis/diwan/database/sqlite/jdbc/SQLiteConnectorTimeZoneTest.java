// --- about start ---
// desc: Tests that the SQLite connector reads the timezone option into the connection's zone and
//   refuses a bad value.
// --- about end ---
package org.aristonis.diwan.database.sqlite.jdbc;

import static org.aristonis.diwan.database.sqlite.jdbc.ManagerFixtures.manager;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Path;
import java.time.ZoneId;
import java.util.Optional;
import org.aristonis.diwan.database.exception.DatabaseConfigException;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.aristonis.diwan.database.manager.ConnectionConfig;
import org.aristonis.diwan.database.manager.DatabaseManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SQLiteConnectorTimeZoneTest {

    @TempDir
    Path folder;

    private static ConnectionConfig memory(String zone) {
        if (zone == null) {
            return TestConfigs.connection("main", TestConfigs.map("driver", "sqlite", "database", ":memory:"));
        }
        return TestConfigs.connection("main",
                TestConfigs.map("driver", "sqlite", "database", ":memory:", "timezone", zone));
    }

    @Test
    void theTimezoneOptionBecomesTheConnectionZone() {
        try (DatabaseManager manager = manager(memory("Asia/Dubai"))) {
            assertEquals(Optional.of(ZoneId.of("Asia/Dubai")), manager.connection("main").getTimeZone());
        }
    }

    @Test
    void aConnectionWithoutTheOptionHasNoZone() {
        try (DatabaseManager manager = manager(memory(null))) {
            assertEquals(Optional.empty(), manager.connection("main").getTimeZone());
        }
    }

    @Test
    void aBadTimezoneValueFailsWhenTheConnectionIsBuilt() {
        try (DatabaseManager manager = manager(memory("Mars/Olympus"))) {
            assertThrows(DatabaseConfigException.class, () -> manager.connection("main"));
        }
    }

    @Test
    void aConnectionWithAReadSideKeepsTheTimezoneOption() {
        ConnectionConfig config = TestConfigs.connection("main", TestConfigs.map(
                "driver", "sqlite",
                "database", folder.resolve("write.db").toString(),
                "timezone", "Asia/Dubai",
                "read.database", folder.resolve("read.db").toString()));

        try (DatabaseManager manager = manager(config)) {
            assertEquals(Optional.of(ZoneId.of("Asia/Dubai")), manager.connection("main").getTimeZone());
        }
    }
}
