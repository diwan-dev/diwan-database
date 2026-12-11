// --- about start ---
// desc: On a real SQLite file, a write refused by another connection's lock reports a lock wait.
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

/** A write that waits out the busy timeout on a locked file fails with SQLITE_BUSY, and Diwan reports a lock wait. */
class SqliteLockWaitCodeTest {

    private static final int BUSY_TIMEOUT_MILLIS = 50;

    @TempDir
    Path folder;

    @Test
    void aWriteBlockedByAnotherWriterIsALockWaitTimeout() throws SQLException {
        String url = "jdbc:sqlite:" + folder.resolve("busy.db");
        SQLiteConfig config = new SQLiteConfig();
        config.setBusyTimeout(BUSY_TIMEOUT_MILLIS);
        try (Connection holder = DriverManager.getConnection(url);
                Connection waiter = DriverManager.getConnection(url, config.toProperties());
                Statement hold = holder.createStatement();
                Statement wait = waiter.createStatement()) {
            hold.execute("create table t (id integer)");
            hold.execute("begin immediate");
            try {
                SQLException raised = assertThrows(SQLException.class, () -> wait.execute("insert into t values (1)"));

                assertEquals(SqliteResultCodes.BUSY, SqliteResultCodes.primary(raised.getErrorCode()),
                        "driver raised " + raised.getClass().getName() + " with code " + raised.getErrorCode());
                DriverException failure = JdbcFailures.translate(raised, "SQLite");
                assertTrue(failure.kinds().contains(DriverFailureKind.LOCK_WAIT_TIMEOUT));
                assertEquals("DWN-TXN-0002", failure.error().code());
                assertTrue(failure.getMessage().startsWith("diwan.database.LOCK_WAIT_TIMEOUT: "));
                assertTrue(failure.isConcurrencyFailure());
            } finally {
                hold.execute("rollback");
            }
        }
    }
}
