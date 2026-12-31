// --- about start ---
// desc: Tests that work registered inside a nested transaction(callback) on a transaction scope
//   follows that savepoint.
// outline: ScopeNestedCallbacksTest
// --- about end ---
package org.aristonis.diwan.database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.aristonis.diwan.database.event.TablesChanged;
import org.aristonis.diwan.database.query.Processor;
import org.aristonis.diwan.database.query.QueryFactory;
import org.aristonis.diwan.database.sqlite.SQLiteQueryGrammar;
import org.junit.jupiter.api.Test;

class ScopeNestedCallbacksTest {

    private static final String SELECT = "select a from t";

    private final FakeDriver driver = new FakeDriver();
    private final List<TablesChanged> events = new ArrayList<>();
    private final List<String> ran = new ArrayList<>();

    private Connection connection() {
        Connection db = Connection.builder().name("main").driver(driver).build();
        db.events().onTablesChanged(events::add);
        return db;
    }

    private static void insert(Connection connection, String table) {
        QueryFactory.of(connection, new SQLiteQueryGrammar(""), new Processor())
                .table(table)
                .insert(Map.of("name", "x"));
    }

    private static void failNested(Connection connection, Consumer<Connection> work) {
        assertThrows(IllegalStateException.class, () -> connection.transaction(inner -> {
            work.accept(inner);
            throw new IllegalStateException("inner failed");
        }));
    }

    private List<String> reportedTables() {
        assertEquals(1, events.size());
        return new ArrayList<>(events.get(0).tables());
    }

    @Test
    void dropsTheAfterCommitOfAFailedNestedCallbackAndRunsItsAfterRollbackOnce() {
        try (TransactionScope tx = connection().beginTransaction()) {
            failNested(tx, inner -> {
                inner.afterCommit(() -> ran.add("commit"));
                inner.afterRollback(() -> ran.add("rollback"));
            });
            tx.commit();
        }

        assertEquals(Arrays.asList("rollback"), ran);
    }

    @Test
    void doesNotReportTheTableChangeOfAFailedNestedCallback() {
        try (TransactionScope tx = connection().beginTransaction()) {
            failNested(tx, inner -> insert(inner, "payments"));
            tx.commit();
        }

        assertTrue(events.isEmpty());
    }

    @Test
    void runsTheWorkOfASucceededNestedCallbackOnceAfterTheOuterCommit() {
        try (TransactionScope tx = connection().beginTransaction()) {
            tx.transaction(inner -> {
                inner.afterCommit(() -> ran.add("commit"));
                insert(inner, "payments");
                return null;
            });
            assertTrue(ran.isEmpty());
            assertTrue(events.isEmpty());
            tx.commit();
        }

        assertEquals(Arrays.asList("commit"), ran);
        assertEquals(Arrays.asList("payments"), reportedTables());
    }

    @Test
    void keepsOnlyTheKeptWorkWhenAnUndonePartSitsInsideAKeptPart() {
        try (TransactionScope tx = connection().beginTransaction()) {
            tx.transaction(kept -> {
                kept.afterCommit(() -> ran.add("before"));
                insert(kept, "bookings");
                failNested(kept, undone -> {
                    undone.afterCommit(() -> ran.add("undone"));
                    insert(undone, "payments");
                });
                kept.afterCommit(() -> ran.add("after"));
                insert(kept, "invoices");
                return null;
            });
            tx.commit();
        }

        assertEquals(Arrays.asList("before", "after"), ran);
        assertEquals(Arrays.asList("bookings", "invoices"), reportedTables());
    }

    @Test
    void dropsTheRootCallsMadeInAFailedNestedCallbackOfAJoinedTransaction() {
        Connection db = connection();

        try (TransactionScope joined = db.beginJoinedTransaction()) {
            failNested(db, inner -> {
                db.afterCommit(() -> ran.add("commit"));
                db.afterRollback(() -> ran.add("rollback"));
                insert(db, "payments");
            });
            joined.commit();
        }

        assertEquals(Arrays.asList("rollback"), ran);
        assertTrue(events.isEmpty());
    }

    @Test
    void dropsWorkRegisteredAfterANestedCallEndedInsideAFailedPart() {
        try (TransactionScope tx = connection().beginTransaction()) {
            failNested(tx, part -> {
                part.transaction(inner -> null);
                part.afterCommit(() -> ran.add("commit"));
                insert(part, "payments");
            });
            tx.commit();
        }

        assertTrue(ran.isEmpty());
        assertTrue(events.isEmpty());
    }

    @Test
    void followsAChildScopeOpenedInsideANestedCallback() {
        try (TransactionScope tx = connection().beginTransaction()) {
            failNested(tx, part -> {
                try (TransactionScope child = part.beginTransaction()) {
                    child.afterCommit(() -> ran.add("dropped"));
                    insert(child, "payments");
                    child.commit();
                }
            });
            tx.transaction(kept -> {
                try (TransactionScope child = kept.beginTransaction()) {
                    child.afterCommit(() -> ran.add("kept"));
                    insert(child, "bookings");
                    child.commit();
                }
                return null;
            });
            tx.commit();
        }

        assertEquals(Arrays.asList("kept"), ran);
        assertEquals(Arrays.asList("bookings"), reportedTables());
    }

    @Test
    void closesACursorLeftOpenByAFailedNestedCallbackBeforeRollingBackItsSavepoint() {
        driver.returns(SELECT, Arrays.asList(FakeDriver.row("a", 1L), FakeDriver.row("a", 2L)));

        try (TransactionScope tx = connection().beginTransaction()) {
            failNested(tx, inner -> inner.cursor(SELECT).iterator().next());

            assertEquals(0, driver.openCursors());
            tx.commit();
        }

        List<String> calls = driver.calls();
        int closed = calls.indexOf("cursorClose");
        assertTrue(closed >= 0);
        assertTrue(calls.get(closed + 1).startsWith("rollbackToSavepoint "));
        assertTrue(calls.contains("commit"));
    }

    @Test
    void keepsAWriteThroughTheOuterScopeWhileAChildScopeIsOpenAtTheOuterLevel() {
        try (TransactionScope tx = connection().beginTransaction()) {
            TransactionScope child = tx.beginTransaction();
            tx.afterCommit(() -> ran.add("commit"));
            insert(tx, "payments");
            child.close();
            tx.commit();
        }

        assertEquals(Arrays.asList("commit"), ran);
        assertEquals(Arrays.asList("payments"), reportedTables());
    }

    @Test
    void filesWorkAtTheScopeLevelAgainAfterANestedTransactionEnded() {
        try (TransactionScope tx = connection().beginTransaction()) {
            failNested(tx, inner -> { });
            tx.afterCommit(() -> ran.add("after failure"));
            insert(tx, "bookings");
            tx.transaction(inner -> null);
            tx.afterCommit(() -> ran.add("after success"));
            insert(tx, "invoices");
            // A later savepoint reuses the nested level, so work left there would be dropped.
            failNested(tx, inner -> { });
            tx.commit();
        }

        assertEquals(Arrays.asList("after failure", "after success"), ran);
        assertEquals(Arrays.asList("bookings", "invoices"), reportedTables());
    }
}
