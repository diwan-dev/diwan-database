// --- about start ---
// desc: Tests table change events on a real SQLite file across writes, transactions and truncate.
// outline: insertOutsideTransactionFiresOneEventRightAfterTheStatement,
//   transactionWithInsertAndUpdateFiresOneMergedEventAfterCommit,
//   truncateFiresDeletedForTheTable
// --- about end ---
package org.aristonis.diwan.database.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.event.TableChangeKind;
import org.aristonis.diwan.database.event.TablesChanged;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

/** Table change events against a real SQLite file, one database per test. */
class SQLiteTableChangesTest {

    @TempDir
    Path folder;

    private final List<TablesChanged> events = new ArrayList<>();
    private Connection db;

    @BeforeEach
    void open() {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + folder.resolve("changes.db"));
        db = Connection.builder().name("sqlite").dataSource(dataSource).build();
        db.statement("create table bookings (id integer primary key autoincrement, room text)");
        db.statement("create table items (id integer primary key autoincrement, name text)");
        db.events().onTablesChanged(events::add);
    }

    @Test
    void insertOutsideTransactionFiresOneEventRightAfterTheStatement() {
        SQLiteQuery.of(db).table("bookings").insert(Map.of("room", "101"));

        assertEquals(1, events.size());
        assertEquals(Set.of("bookings"), events.get(0).tables());
        assertEquals(Set.of(TableChangeKind.INSERTED), events.get(0).kinds("bookings"));
    }

    @Test
    void updateAffectingNoRowsFiresNoEvent() {
        SQLiteQuery.of(db).table("items").insert(Map.of("name", "chair"));
        events.clear();

        SQLiteQuery.of(db).table("items").where("id", 999).update(Map.of("name", "table"));

        assertTrue(events.isEmpty());
    }

    @Test
    void transactionWithInsertAndUpdateFiresOneMergedEventAfterCommit() {
        SQLiteQuery.of(db).table("items").insert(Map.of("name", "chair"));
        events.clear();

        db.transaction(tx -> {
            SQLiteQuery.of(tx).table("bookings").insert(Map.of("room", "101"));
            SQLiteQuery.of(tx).table("items").where("id", 1).update(Map.of("name", "table"));
            return null;
        });

        assertEquals(1, events.size());
        assertEquals(Set.of("bookings", "items"), events.get(0).tables());
        assertEquals(Set.of(TableChangeKind.INSERTED), events.get(0).kinds("bookings"));
        assertEquals(Set.of(TableChangeKind.UPDATED), events.get(0).kinds("items"));
    }

    @Test
    void transactionThatThrowsFiresNoEventAndKeepsNoRows() {
        assertThrows(IllegalStateException.class, () -> db.transaction(tx -> {
            SQLiteQuery.of(tx).table("bookings").insert(Map.of("room", "101"));
            throw new IllegalStateException("rule");
        }));

        assertTrue(events.isEmpty());
        assertEquals(0L, SQLiteQuery.of(db).table("bookings").count());
    }

    @Test
    void rolledBackNestedTransactionDropsItsTablesFromTheCommittedEvent() {
        db.transaction(tx -> {
            SQLiteQuery.of(tx).table("bookings").insert(Map.of("room", "101"));
            assertThrows(IllegalStateException.class, () -> tx.transaction(inner -> {
                SQLiteQuery.of(inner).table("items").insert(Map.of("name", "gone"));
                throw new IllegalStateException("rule");
            }));
            return null;
        });

        assertEquals(1, events.size());
        assertEquals(Set.of("bookings"), events.get(0).tables());
    }

    @Test
    void truncateFiresDeletedForTheTable() {
        SQLiteQuery.of(db).table("bookings").insert(Map.of("room", "101"));
        events.clear();

        SQLiteQuery.of(db).table("bookings").truncate();

        assertEquals(1, events.size());
        assertEquals(Set.of(TableChangeKind.DELETED), events.get(0).kinds("bookings"));
    }

    @Test
    void listenerSeesTheCommittedRowCountWhenItQueriesTheTable() {
        List<Long> counts = new ArrayList<>();
        db.events().onTablesChanged(Set.of("bookings"),
                event -> counts.add(SQLiteQuery.of(db).table("bookings").count()));

        db.transaction(tx -> {
            SQLiteQuery.of(tx).table("bookings").insert(Map.of("room", "101"));
            SQLiteQuery.of(tx).table("bookings").insert(Map.of("room", "102"));
            return null;
        });

        assertEquals(List.of(2L), counts);
    }
}
