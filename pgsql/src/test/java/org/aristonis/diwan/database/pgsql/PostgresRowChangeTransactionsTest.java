// --- about start ---
// desc: Tests that a watched write, its row hook and the table events commit and roll back
//   together on real PostgreSQL.
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.TransactionIsolation;
import org.aristonis.diwan.database.TransactionOptions;
import org.aristonis.diwan.database.TransactionScope;
import org.aristonis.diwan.database.event.TableChangeKind;
import org.aristonis.diwan.database.event.TablesChanged;
import org.aristonis.diwan.database.pgsql.fixtures.PostgresServer;
import org.aristonis.diwan.database.query.Builder;
import org.junit.jupiter.api.Test;

/** Row hooks and transactions on a real PostgreSQL; skipped when it is not installed. */
class PostgresRowChangeTransactionsTest {

    private static final String REFUSED = "bad";

    private final List<TablesChanged> events = new ArrayList<>();

    private static Connection database(String name) {
        Connection db = Connection.builder().name("pgsql")
                .dataSource(PostgresServer.dataSource(name)).build();
        db.statement("create table items (id serial primary key, name text)");
        db.statement("create table outbox (id serial primary key, item int not null)");
        db.statement("create table counters (id int primary key, v int not null)");
        db.statement("insert into counters values (1, 0)");
        return db;
    }

    // The hook writes one outbox row per changed key, and fails after writing for a refused item.
    private Connection outboxed(Connection db) {
        db.events().onRowsChangedExcept(List.of("outbox"), (tx, change) -> {
            for (Map<String, Object> key : change.keys()) {
                table(tx, "outbox").insert(Map.of("item", key.get("id")));
            }
            boolean isItem = change.table().equals("items");
            if (isItem && table(tx, "items").where("name", REFUSED).exists()) {
                throw new IllegalStateException("hook failed");
            }
        });
        db.events().onTablesChanged(events::add);
        return db;
    }

    private Connection outboxed() {
        return outboxed(database(PostgresServer.newDatabaseName()));
    }

    private static Builder table(Connection db, String name) {
        return PostgresQuery.of(db).table(name);
    }

    private static boolean insert(Connection db, String name) {
        return table(db, "items").insert(Map.of("name", name));
    }

    private static List<String> names(Connection db) {
        List<String> names = new ArrayList<>();
        db.select("select name from items order by id")
                .forEach(row -> names.add((String) row.get("name")));
        return names;
    }

    private static int outboxRows(Connection db) {
        return ((Number) db.scalar("select count(*) from outbox").orElseThrow()).intValue();
    }

    @Test
    void aWriteOutsideATransactionCommitsTheDataAndTheOutboxTogether() {
        Connection db = outboxed();

        insert(db, "a");

        assertEquals(List.of("a"), names(db));
        assertEquals(1, outboxRows(db));
        assertEquals(1, events.size());
        assertEquals(Set.of("items", "outbox"), events.get(0).tables());
        assertEquals(Set.of(TableChangeKind.INSERTED), events.get(0).kinds("items"));
    }

    @Test
    void aHookFailureOutsideATransactionUndoesTheWriteAndAnnouncesNothing() {
        Connection db = outboxed();

        assertThrows(IllegalStateException.class, () -> insert(db, REFUSED));

        assertTrue(names(db).isEmpty());
        assertEquals(0, outboxRows(db));
        assertTrue(events.isEmpty());
    }

    @Test
    void aCaughtHookFailureLeavesTheTransactionUsableAndKeepsEarlierWrites() {
        Connection db = outboxed();

        db.transaction(tx -> {
            insert(tx, "a");
            assertThrows(IllegalStateException.class, () -> insert(tx, REFUSED));
            return insert(tx, "c");
        });

        assertEquals(List.of("a", "c"), names(db));
        assertEquals(2, outboxRows(db));
        assertEquals(1, events.size());
    }

    @Test
    void aHookFailureInASavepointKeepsTheOuterWrites() {
        Connection db = outboxed();

        db.transaction(tx -> {
            insert(tx, "a");
            assertThrows(IllegalStateException.class, () -> tx.transaction(inner -> {
                insert(inner, "b");
                return insert(inner, REFUSED);
            }));
            return null;
        });

        assertEquals(List.of("a"), names(db));
        assertEquals(1, outboxRows(db));
    }

    @Test
    void aCaughtHookFailureOnATransactionScopeKeepsEarlierWrites() {
        Connection db = outboxed();

        try (TransactionScope scope = db.beginTransaction()) {
            insert(scope, "a");
            assertThrows(IllegalStateException.class, () -> insert(scope, REFUSED));
            insert(scope, "c");
            scope.commit();
        }

        assertEquals(List.of("a", "c"), names(db));
        assertEquals(2, outboxRows(db));
    }

    @Test
    void aRollbackRemovesTheDataAndTheOutboxRows() {
        Connection db = outboxed();

        assertThrows(UnsupportedOperationException.class, () -> db.transaction(tx -> {
            insert(tx, "a");
            throw new UnsupportedOperationException("rule");
        }));

        assertTrue(names(db).isEmpty());
        assertEquals(0, outboxRows(db));
        assertTrue(events.isEmpty());
    }

    @Test
    void aRetriedTransactionLeavesOneSetOfOutboxRows() {
        String name = PostgresServer.newDatabaseName();
        Connection db = outboxed(database(name));
        Connection other = Connection.builder().name("other")
                .dataSource(PostgresServer.dataSource(name)).build();
        AtomicInteger runs = new AtomicInteger();

        db.transaction(tx -> {
            tx.scalar("select v from counters where id = 1");
            insert(tx, "a");
            if (runs.incrementAndGet() == 1) {
                other.update("update counters set v = v + 1 where id = 1");
            }
            return table(tx, "counters").where("id", 1).increment("v");
        }, TransactionOptions.isolation(TransactionIsolation.SERIALIZABLE).withAttempts(2));

        assertEquals(2, runs.get());
        assertEquals(List.of("a"), names(db));
        assertEquals(2, outboxRows(db));
        assertEquals(1, events.size());
    }

    @Test
    void anUpsertStillAnnouncesInsertedAndUpdated() {
        Connection db = outboxed();
        insert(db, "a");
        events.clear();

        table(db, "items").upsert(
                Arrays.asList(Map.of("id", 1, "name", "a2"), Map.of("id", 9, "name", "z")),
                List.of("id"), List.of("name"));

        assertEquals(Set.of(TableChangeKind.INSERTED, TableChangeKind.UPDATED),
                events.get(0).kinds("items"));
    }

    @Test
    void anUpdateAndADeleteAnnounceTheirOwnKind() {
        Connection db = outboxed();
        insert(db, "a");
        events.clear();

        table(db, "items").where("id", 1).update(Map.of("name", "b"));
        table(db, "items").where("id", 1).delete();
        table(db, "items").where("id", 1).delete();

        assertEquals(2, events.size());
        assertEquals(Set.of(TableChangeKind.UPDATED), events.get(0).kinds("items"));
        assertEquals(Set.of(TableChangeKind.DELETED), events.get(1).kinds("items"));
    }
}
