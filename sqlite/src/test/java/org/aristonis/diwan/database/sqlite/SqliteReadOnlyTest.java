// --- about start ---
// desc: Tests that a write on a read-only SQLite connection gives the read-only kind.
// --- about end ---
package org.aristonis.diwan.database.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.driver.SqliteResultCodes;
import org.aristonis.diwan.database.exception.DriverException;
import org.aristonis.diwan.database.jdbc.JdbcFailures;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteConfig;

/** A write on a connection opened read-only fails with SQLite's READONLY code, and Diwan reports READ_ONLY. */
class SqliteReadOnlyTest {

    @TempDir
    Path folder;

    @Test
    void anInsertOnAReadOnlyConnectionGivesTheReadOnlyKind() throws SQLException {
        String url = "jdbc:sqlite:" + folder.resolve("ro.db");
        try (Connection writer = DriverManager.getConnection(url); Statement statement = writer.createStatement()) {
            statement.execute("create table t (id integer)");
        }
        SQLiteConfig config = new SQLiteConfig();
        config.setReadOnly(true);

        try (Connection reader = DriverManager.getConnection(url, config.toProperties());
                Statement statement = reader.createStatement()) {
            SQLException raised = assertThrows(SQLException.class, () -> statement.execute("insert into t values (1)"));

            // The driver's own exception type and code are what the classification reads, so they are pinned here.
            assertEquals(SqliteResultCodes.READONLY, SqliteResultCodes.primary(raised.getErrorCode()),
                    "driver raised " + raised.getClass().getName() + " with code " + raised.getErrorCode());
            DriverException failure = JdbcFailures.translate(raised, "SQLite");
            assertTrue(failure.kinds().contains(DriverFailureKind.READ_ONLY));
            assertEquals("DWN-ACC-0001", failure.error().code());
        }
    }
}
