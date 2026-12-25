// --- about start ---
// desc: Tests the keys and counts a row hook gets for each write against real PostgreSQL, and how
//   the key columns of a table are chosen.
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.event.RowChangeKind;
import org.aristonis.diwan.database.event.RowsChanged;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.exception.QueryException;
import org.aristonis.diwan.database.pgsql.fixtures.PostgresServer;
import org.aristonis.diwan.database.query.Builder;
import org.junit.jupiter.api.Test;

/** Row changes against a real PostgreSQL; skipped when it is not installed. */
class PostgresRowWritesTest {

    private final List<RowsChanged> changes = new ArrayList<>();

    private static Connection database() {
        Connection db = PostgresServer.newDatabase();
        db.statement("create table items (id serial primary key, name text unique,"
                + " n int not null default 0)");
        db.statement("create table orders (id serial primary key, item_id int, total int)");
        return db;
    }

    private static Connection seeded() {
        Connection db = database();
        db.statement("insert into items (name) values ('a'), ('b'), ('c')");
        db.statement("insert into orders (item_id, total) values (1, 10), (2, 1), (1, 20)");
        return db;
    }

    private Connection watch(Connection db) {
        db.events().onRowsChanged((tx, change) -> changes.add(change));
        return db;
    }

    private static Builder table(Connection db, String name) {
        return PostgresQuery.of(db).table(name);
    }

    private RowsChanged onlyChange() {
        assertEquals(1, changes.size(), () -> "changes: " + changes);
        return changes.get(0);
    }

    private static List<Integer> numbers(RowsChanged change, String column) {
        List<Integer> values = new ArrayList<>();
        for (Map<String, Object> key : change.keys()) {
            values.add(((Number) key.get(column)).intValue());
        }
        Collections.sort(values);
        return values;
    }

    private void assertChange(RowChangeKind kind, Integer... ids) {
        RowsChanged change = onlyChange();
        assertEquals(kind, change.kind());
        assertEquals(Arrays.asList(ids), numbers(change, "id"));
        assertTrue(change.isEveryRowKnown());
        changes.clear();
    }

    private static int count(Connection db, String table) {
        return ((Number) db.scalar("select count(*) from " + table).orElseThrow()).intValue();
    }

    @Test
    void anInsertReportsTheKeyOfEveryNewRow() {
        Connection db = watch(database());

        table(db, "items").insert(Map.of("name", "a"));
        assertChange(RowChangeKind.INSERTED, 1);

        table(db, "items").insert(List.of(Map.of("name", "b"), Map.of("name", "c")));
        assertChange(RowChangeKind.INSERTED, 2, 3);
    }

    @Test
    void anInsertOfDefaultValuesReportsTheNewKey() {
        Connection db = database();
        db.statement("create table ticks (id serial primary key)");
        watch(db);

        table(db, "ticks").insert(Collections.<String, Object>emptyMap());

        assertChange(RowChangeKind.INSERTED, 1);
    }

    @Test
    void insertGetIdReturnsTheNewIdAndReportsTheRow() {
        Connection db = watch(database());

        Object id = table(db, "items").insertGetId(Map.of("name", "a"));

        assertEquals(1L, ((Number) id).longValue());
        assertChange(RowChangeKind.INSERTED, 1);
    }

    @Test
    void insertGetIdOfAColumnThatIsNotTheKeyReportsTheKey() {
        Connection db = database();
        db.statement("create table codes (code text primary key, id serial)");
        watch(db);

        Object id = table(db, "codes").insertGetId(Map.of("code", "x"));

        assertEquals(1L, ((Number) id).longValue());
        assertEquals(List.of(Map.of("code", "x")), onlyChange().keys());
    }

    @Test
    void insertUsingReportsOneAndManyRows() {
        Connection db = watch(seeded());

        int one = table(db, "items").insertUsing(List.of("name"),
                query -> query.from("orders").selectRaw("'o' || id").where("total", ">", 15));
        assertEquals(1, one);
        assertChange(RowChangeKind.INSERTED, 4);

        int many = table(db, "items").insertUsing(List.of("name"),
                query -> query.from("orders").selectRaw("'p' || id"));
        assertEquals(3, many);
        assertChange(RowChangeKind.INSERTED, 5, 6, 7);
    }

    @Test
    void insertOrIgnoreReportsOnlyTheRowsItInserted() {
        Connection db = watch(seeded());

        int inserted = table(db, "items").insertOrIgnore(
                List.of(Map.of("id", 1, "name", "a"), Map.of("id", 9, "name", "z")));

        assertEquals(1, inserted);
        assertChange(RowChangeKind.INSERTED, 9);

        assertEquals(0, table(db, "items").insertOrIgnore(Map.of("id", 1, "name", "a")));
        assertTrue(changes.isEmpty());
    }

    @Test
    void insertOrIgnoreUsingReportsOnlyTheRowsItInserted() {
        Connection db = watch(seeded());

        int inserted = table(db, "items").insertOrIgnoreUsing(List.of("id", "name"),
                query -> query.from("orders").selectRaw("id, 'o' || id").where("id", ">", 0));

        assertEquals(0, inserted);
        assertTrue(changes.isEmpty());

        assertEquals(2, table(db, "items").insertOrIgnoreUsing(List.of("id", "name"),
                query -> query.from("orders").selectRaw("id + 2, 'q' || id")));
        assertChange(RowChangeKind.INSERTED, 4, 5);
    }

    @Test
    void anUpsertReportsNewAndExistingRows() {
        Connection db = watch(seeded());

        int written = table(db, "items").upsert(
                List.of(Map.of("id", 1, "name", "a2"), Map.of("id", 9, "name", "z")),
                List.of("id"),
                List.of("name"));

        assertEquals(2, written);
        assertChange(RowChangeKind.AFFECTED, 1, 9);
    }

    @Test
    void anUpsertThatChangesNothingReportsOnlyTheNewRows() {
        Connection db = watch(seeded());

        int written = table(db, "items").upsert(
                List.of(Map.of("id", 1, "name", "a2"), Map.of("id", 9, "name", "z")),
                List.of("id"),
                Collections.<String>emptyList());

        assertEquals(1, written);
        assertChange(RowChangeKind.AFFECTED, 9);
    }

    @Test
    void anUpdateReportsOneAndManyRows() {
        Connection db = watch(seeded());

        assertEquals(1, table(db, "items").where("id", 2).update(Map.of("name", "b2")));
        assertEquals(Collections.singleton("name"), changes.get(0).columns());
        assertChange(RowChangeKind.UPDATED, 2);

        assertEquals(3, table(db, "items").increment("n"));
        assertChange(RowChangeKind.UPDATED, 1, 2, 3);

        assertEquals(1, table(db, "items").where("id", 3).decrement("n"));
        assertChange(RowChangeKind.UPDATED, 3);
    }

    @Test
    void anUpdateWithAJoinReportsEachChangedRowOnce() {
        Connection db = watch(seeded());

        int updated = table(db, "items").join("orders", "orders.item_id", "=", "items.id")
                .where("orders.total", ">", 5).update(Map.of("n", 7));

        assertEquals(1, updated);
        assertChange(RowChangeKind.UPDATED, 1);
    }

    @Test
    void anUpdateAndADeleteWithALimitReportTheLimitedRows() {
        Connection db = watch(seeded());

        assertEquals(2, table(db, "items").orderBy("id").limit(2).update(Map.of("n", 1)));
        assertChange(RowChangeKind.UPDATED, 1, 2);

        assertEquals(1, table(db, "items").orderBy("id", "desc").limit(1).delete());
        assertChange(RowChangeKind.DELETED, 3);
    }

    @Test
    void aDeleteReportsOneAndManyRows() {
        Connection db = watch(seeded());

        assertEquals(1, table(db, "items").delete(2));
        assertChange(RowChangeKind.DELETED, 2);

        assertEquals(2, table(db, "items").delete());
        assertChange(RowChangeKind.DELETED, 1, 3);
    }

    @Test
    void aDeleteWithAJoinReportsTheDeletedRows() {
        Connection db = watch(seeded());

        int deleted = table(db, "items")
                .join("orders", "orders.item_id", "=", "items.id").delete();

        assertEquals(2, deleted);
        assertChange(RowChangeKind.DELETED, 1, 2);
    }

    @Test
    void writesThroughATableAliasReportTheTableName() {
        Connection db = watch(seeded());

        table(db, "items as i").insert(Map.of("name", "d"));
        assertEquals("items", changes.get(0).table());
        assertChange(RowChangeKind.INSERTED, 4);

        table(db, "items as i").where("i.id", 1).update(Map.of("n", 2));
        assertChange(RowChangeKind.UPDATED, 1);

        table(db, "items as i").where("i.id", 1).delete();
        assertChange(RowChangeKind.DELETED, 1);
    }

    @Test
    void aRawConditionThatEndsInACommentStillReturnsTheKeys() {
        Connection db = watch(seeded());

        assertEquals(1,
                table(db, "items").whereRaw("id = 2 -- the second").update(Map.of("n", 2)));
        assertChange(RowChangeKind.UPDATED, 2);

        assertEquals(1, table(db, "items").whereRaw("id = 2 -- the second").delete());
        assertChange(RowChangeKind.DELETED, 2);
    }

    @Test
    void aWriteThatMatchesNoRowReportsNothing() {
        Connection db = watch(seeded());

        assertEquals(0, table(db, "items").where("id", 99).update(Map.of("n", 2)));
        assertEquals(0, table(db, "items").where("id", 99).delete());

        assertTrue(changes.isEmpty());
    }

    @Test
    void watchedWritesReturnWhatUnwatchedWritesReturn() {
        Connection plain = seeded();
        Connection watched = watch(seeded());

        assertEquals(results(plain), results(watched));
    }

    private static List<Object> results(Connection db) {
        List<Object> results = new ArrayList<>();
        results.add(table(db, "items").insert(Map.of("name", "d")));
        results.add(table(db, "items").insert(List.of(Map.of("name", "e"), Map.of("name", "f"))));
        results.add(table(db, "items").insertGetId(Map.of("name", "g")));
        results.add(table(db, "items").insertUsing(List.of("name"),
                query -> query.from("orders").selectRaw("'o' || id")));
        results.add(table(db, "items")
                .insertOrIgnore(List.of(Map.of("name", "a"), Map.of("name", "h"))));
        results.add(table(db, "items").insertOrIgnoreUsing(List.of("name"),
                query -> query.from("orders").selectRaw("'o' || id")));
        results.add(table(db, "items").upsert(
                List.of(Map.of("name", "a", "n", 5), Map.of("name", "i", "n", 5)), List.of("name"),
                List.of("n")));
        results.add(table(db, "items").where("n", 5).update(Map.of("n", 6)));
        results.add(table(db, "items").increment("n"));
        results.add(table(db, "items").where("id", 1).decrement("n", 2));
        results.add(table(db, "items").updateOrInsert(Map.of("name", "a"), Map.of("n", 3)));
        results.add(table(db, "items").updateOrInsert(Map.of("name", "j"), Map.of("n", 3)));
        results.add(table(db, "items").delete(1));
        results.add(table(db, "items").where("id", ">", 2).delete());
        results.add(count(db, "items"));
        return results;
    }

    @Test
    void aCompositePrimaryKeyIsReportedInItsColumnOrder() {
        Connection db = database();
        db.statement("create table pairs (a int, b int, v text, primary key (b, a))");
        watch(db);

        table(db, "pairs").insert(Map.of("a", 1, "b", 2, "v", "x"));

        Map<String, Object> key = onlyChange().keys().get(0);
        assertEquals(List.of("b", "a"), new ArrayList<>(key.keySet()));
        assertEquals(2, ((Number) key.get("b")).intValue());
    }

    private List<String> keyOf(Connection db, String table, Map<String, ?> row) {
        changes.clear();
        table(db, table).insert(row);
        return new ArrayList<>(onlyChange().keys().get(0).keySet());
    }

    @Test
    void aUniqueIndexOnNotNullColumnsIsTheKeyWhenThereIsNoPrimaryKey() {
        Connection db = database();
        db.statement("create table codes (code text not null, label text)");
        db.statement("create unique index codes_code on codes (code) include (label)");
        watch(db);

        assertEquals(List.of("code"), keyOf(db, "codes", Map.of("code", "x", "label", "l")));
    }

    @Test
    void theUniqueIndexWithTheFewestColumnsAndThenTheFirstNameIsTheKey() {
        Connection db = database();
        db.statement("create table codes"
                + " (a int not null, b int not null, c int not null, d int not null)");
        db.statement("create unique index a_two on codes (a, b)");
        db.statement("create unique index z_one on codes (d)");
        db.statement("create unique index m_one on codes (c)");
        watch(db);

        assertEquals(List.of("c"), keyOf(db, "codes", Map.of("a", 1, "b", 2, "c", 3, "d", 4)));
    }

    @Test
    void thePrimaryKeyWinsOverASmallerUniqueIndex() {
        Connection db = database();
        db.statement("create table codes"
                + " (a int, b int, c int not null unique, primary key (a, b))");
        watch(db);

        assertEquals(List.of("a", "b"), keyOf(db, "codes", Map.of("a", 1, "b", 2, "c", 3)));
    }

    @Test
    void aDeferrableKeyIsPassedOverForAnImmediateOne() {
        Connection db = database();
        db.statement("create table codes"
                + " (id int primary key deferrable, code text not null unique)");
        watch(db);

        assertEquals(List.of("code"), keyOf(db, "codes", Map.of("id", 1, "code", "x")));
    }

    private void assertNoKey(Connection db, String table) {
        watch(db);

        DiwanDatabaseException refused = assertThrows(DiwanDatabaseException.class,
                () -> table(db, table).insert(Map.of("a", 2)));

        assertEquals(DiwanDatabaseErrorCode.ROW_KEY_MISSING, refused.errorCode());
        assertEquals(0, ((Number) db.scalar("select count(*) from " + table + " where a = 2")
                .orElseThrow()).intValue());
        assertTrue(changes.isEmpty());
    }

    @Test
    void aTableWithoutAKeyIsRefused() {
        Connection db = database();
        db.statement("create table loose (a int not null)");

        assertNoKey(db, "loose");
    }

    @Test
    void aNullableUniqueColumnIsNoKey() {
        Connection db = database();
        db.statement("create table loose (a int unique)");

        assertNoKey(db, "loose");
    }

    @Test
    void aPartialUniqueIndexIsNoKey() {
        Connection db = database();
        db.statement("create table loose (a int not null)");
        db.statement("create unique index loose_a on loose (a) where a > 0");

        assertNoKey(db, "loose");
    }

    @Test
    void anExpressionIndexIsNoKey() {
        Connection db = database();
        db.statement("create table loose (a int not null)");
        db.statement("create unique index loose_a on loose (a, (a + 1))");

        assertNoKey(db, "loose");
    }

    @Test
    void aDeferrableUniqueConstraintIsNoKey() {
        Connection db = database();
        db.statement("create table loose (a int not null unique deferrable initially deferred)");

        assertNoKey(db, "loose");
    }

    @Test
    void anInvalidIndexIsNoKey() {
        Connection db = database();
        db.statement("create table loose (a int not null)");
        db.statement("insert into loose values (1), (1)");
        assertThrows(QueryException.class,
                () -> db.statement("create unique index concurrently loose_a on loose (a)"));

        assertNoKey(db, "loose");
    }

    @Test
    void aViewHasNoKey() {
        Connection db = database();
        db.statement("create table base (a int primary key)");
        db.statement("create view looking as select a from base");

        assertNoKey(db, "looking");
    }

    @Test
    void aTemporaryTableThatHidesAPermanentOneGivesItsOwnKey() {
        Connection db = watch(database());

        db.transaction(tx -> {
            tx.statement("create temporary table items (code text primary key, name text)"
                    + " on commit drop");
            return table(tx, "items").insert(Map.of("code", "t", "name", "x"));
        });

        assertEquals(List.of(Map.of("code", "t")), onlyChange().keys());
    }

    private static Connection withSecondSchema() {
        Connection db = database();
        db.statement("create schema tenant");
        db.statement("create table tenant.items (code text primary key, name text)");
        return db;
    }

    @Test
    void aSchemaQualifiedTableGivesTheKeyOfThatSchema() {
        Connection db = watch(withSecondSchema());

        table(db, "tenant.items").insert(Map.of("code", "s", "name", "x"));

        assertEquals("tenant.items", onlyChange().table());
        assertEquals(List.of(Map.of("code", "s")), onlyChange().keys());
    }

    @Test
    void aTableFoundThroughTheSearchPathGivesItsKey() {
        Connection db = watch(withSecondSchema());

        db.transaction(tx -> {
            tx.statement("set local search_path to tenant, public");
            return table(tx, "items").insert(Map.of("code", "s", "name", "x"));
        });

        assertEquals(List.of(Map.of("code", "s")), onlyChange().keys());
    }

    @Test
    void aMixedCaseTableIsNotMistakenForItsLowerCaseNamesake() {
        Connection db = database();
        db.statement("create table mixed (other int primary key)");
        db.statement("create table \"Mixed\" (\"Id\" int primary key, name text)");
        watch(db);

        table(db, "Mixed").insert(Map.of("Id", 5, "name", "x"));

        assertEquals("Mixed", onlyChange().table());
        assertEquals(List.of("Id"), new ArrayList<>(onlyChange().keys().get(0).keySet()));
    }

    @Test
    void aPrefixedTableIsReportedWithoutThePrefix() {
        String name = PostgresServer.newDatabaseName();
        Connection db = Connection.builder().name("prefixed")
                .dataSource(PostgresServer.dataSource(name)).tablePrefix("app_").build();
        db.statement("create table app_items (id serial primary key, name text)");
        watch(db);

        table(db, "items as i").insert(Map.of("name", "a"));

        assertEquals("items", onlyChange().table());
        assertChange(RowChangeKind.INSERTED, 1);
    }

    @Test
    void aTruncateWithCascadeReportsOnlyTheNamedTable() {
        Connection db = database();
        db.statement("create table parents (id int primary key)");
        db.statement("create table children"
                + " (id int primary key, parent_id int references parents)");
        db.statement("insert into parents values (1)");
        db.statement("insert into children values (1, 1)");
        watch(db);

        PostgresQuery.of(db).truncate(List.of("parents"), true);

        assertEquals("parents", onlyChange().table());
        assertEquals(RowChangeKind.DELETED, onlyChange().kind());
        assertTrue(onlyChange().keys().isEmpty());
        assertFalse(onlyChange().isEveryRowKnown());
        assertEquals(0, count(db, "children"));
    }
}
