// --- about start ---
// desc: Tests that opening a file that is not a SQLite database gives the corruption kind.
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The real SQLite driver reports a file of garbage bytes as NOTADB, which is corruption. */
class SqliteCorruptionTest {

    private static final int GARBAGE_LENGTH = 4096;
    private static final int NOTADB = 26;

    @TempDir
    Path folder;

    @Test
    void aFileThatIsNotADatabaseGivesCorruption() throws IOException {
        Path file = folder.resolve("garbage.db");
        byte[] garbage = new byte[GARBAGE_LENGTH];
        Arrays.fill(garbage, (byte) 'x');
        Files.write(file, garbage);
        Connection db = Connection.builder().name("sqlite")
                .dataSource(new CountingDataSource(file.toString())).build();

        RuntimeException error = assertThrows(RuntimeException.class, () -> db.select("select 1 from sqlite_master"));

        DriverException driver = driverFailure(error);
        assertNotNull(driver);
        assertEquals(NOTADB, driver.vendorCode());
        assertTrue(driver.kinds().contains(DriverFailureKind.CORRUPTION));
        assertEquals("DWN-STO-0002", driver.error().code());
    }

    private static DriverException driverFailure(Throwable error) {
        for (Throwable link = error; link != null; link = link.getCause()) {
            if (link instanceof DriverException) {
                return (DriverException) link;
            }
        }
        return null;
    }
}
