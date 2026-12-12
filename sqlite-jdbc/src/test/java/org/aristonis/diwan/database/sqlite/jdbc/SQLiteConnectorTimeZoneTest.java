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
import org.aristonis.diwan.database.manager.ConnectionConfig;
import org.aristonis.diwan.database.manager.DatabaseManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SQLiteConnectorTimeZoneTest {

    @TempDir
    Path folder;

    private static ConnectionConfig memory(String zone) {
        ConnectionConfig.Builder builder = ConnectionConfig.builder("main").driver("sqlite").database(":memory:");
        if (zone != null) {
            builder.option("timezone", zone);
        }
        return builder.build();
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
        ConnectionConfig config = ConnectionConfig.builder("main").driver("sqlite")
                .database(folder.resolve("write.db").toString()).option("timezone", "Asia/Dubai")
                .read(side -> side.database(folder.resolve("read.db").toString())).build();

        try (DatabaseManager manager = manager(config)) {
            assertEquals(Optional.of(ZoneId.of("Asia/Dubai")), manager.connection("main").getTimeZone());
        }
    }
}
