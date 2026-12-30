// --- about start ---
// desc: Tests that a read-only SQLite transaction refuses writes and leaves the session writable.
// --- about end ---
package org.aristonis.diwan.database.sqlite.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.TransactionIsolation;
import org.aristonis.diwan.database.TransactionOptions;
import org.aristonis.diwan.database.driver.LockWaitGuard;
import org.aristonis.diwan.database.exception.QueryException;
import org.aristonis.diwan.database.jdbc.spi.JdbcLockWait;
import org.aristonis.diwan.database.manager.DatabaseManager;
import org.junit.jupiter.api.Test;

class SqliteQueryOnlyTest {

    private static final String URL = "jdbc:sqlite::memory:";
    private static final String INSERT = "insert into t (id) values (1)";
    private static final String READ_ONLY_CODE = "DWN-ACC-0001";

    @Test
    void aReadOnlyTransactionReadsButRefusesAWrite() {
        try (DatabaseManager manager = manager()) {
            Connection db = withTable(manager);

            Long seen = db.transaction(tx -> count(tx), TransactionOptions.readOnly());
            assertEquals(0L, seen);
            QueryException refused = assertThrows(QueryException.class,
                    () -> db.transaction(tx -> tx.insert(INSERT), TransactionOptions.readOnly()));

            assertEquals(READ_ONLY_CODE, refused.error().code());
            assertEquals(0L, count(db));
        }
    }

    @Test
    void theSessionCanWriteAgainAfterAReadOnlyTransactionCommits() {
        try (DatabaseManager manager = manager()) {
            Connection db = withTable(manager);
            db.transaction(tx -> count(tx), TransactionOptions.readOnly());

            db.insert(INSERT);

            assertEquals(1L, count(db));
        }
    }

    @Test
    void theSessionCanWriteAgainAfterAReadOnlyTransactionFails() {
        try (DatabaseManager manager = manager()) {
            Connection db = withTable(manager);
            assertThrows(IllegalStateException.class, () -> db.transaction(tx -> {
                throw new IllegalStateException("roll back");
            }, TransactionOptions.readOnly()));

            db.insert(INSERT);

            assertEquals(1L, count(db));
        }
    }

    @Test
    void anIsolationLevelAloneLeavesTheTransactionWritable() {
        try (DatabaseManager manager = manager()) {
            Connection db = withTable(manager);

            db.transaction(tx -> tx.insert(INSERT),
                    TransactionOptions.isolation(TransactionIsolation.SERIALIZABLE));

            assertEquals(1L, count(db));
        }
    }

    @Test
    void restoringAGuardThatWasNeverAppliedSendsNothing() throws SQLException {
        try (java.sql.Connection connection = DriverManager.getConnection(URL);
                Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA query_only = ON");
            LockWaitGuard guard = new SqliteQueryOnly().guard(connection, TransactionOptions.readOnly());

            guard.beforeBegin();
            guard.restore();

            try (ResultSet rows = statement.executeQuery("PRAGMA query_only")) {
                assertTrue(rows.next());
                assertEquals(1, rows.getInt(1));
            }
        }
    }

    @Test
    void aPragmaOnAClosedConnectionIsReportedAsAFailure() throws SQLException {
        java.sql.Connection connection = DriverManager.getConnection(URL);
        LockWaitGuard guard = new SqliteQueryOnly().guard(connection, TransactionOptions.readOnly());
        connection.close();

        assertThrows(JdbcLockWait.Failure.class, guard::afterBegin);
    }

    private static DatabaseManager manager() {
        return ManagerFixtures.manager(ManagerFixtures.sqlite("main", ":memory:"));
    }

    private static Connection withTable(DatabaseManager manager) {
        Connection db = manager.connection("main");
        db.update("create table t (id integer)");
        return db;
    }

    private static long count(Connection db) {
        return ((Number) db.scalar("select count(*) from t").get()).longValue();
    }
}
