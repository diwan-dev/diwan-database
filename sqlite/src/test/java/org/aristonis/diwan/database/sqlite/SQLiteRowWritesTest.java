// --- about start ---
// desc: Tests that each watched write on a real SQLite file reports the keys of the rows it
//   changed, with the count and result of the same write on an unwatched table.
// outline: insert, insertOrIgnore, insertGetId, insertUsing, upsert, update, delete
// --- about end ---
package org.aristonis.diwan.database.sqlite;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.Expression;
import org.aristonis.diwan.database.Row;
import org.aristonis.diwan.database.event.RowChangeKind;
import org.aristonis.diwan.database.event.RowsChanged;
import org.aristonis.diwan.database.event.TableChangeKind;
import org.aristonis.diwan.database.event.TablesChanged;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.exception.QueryException;
import org.aristonis.diwan.database.query.Builder;
import org.aristonis.diwan.database.query.QueryFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

/**
 * Watched writes against a real SQLite file. The table {@code plain} is a twin of {@code orders}
 * that the hook skips, so results can be compared.
 */
class SQLiteRowWritesTest {

    private static final int OVER_ONE_CHUNK = 20_001;

    @TempDir
    Path folder;

    private final List<RowsChanged> changes = new ArrayList<>();
    private final List<TablesChanged> tableEvents = new ArrayList<>();
    private Connection connection;
    private QueryFactory db;

    @BeforeEach
    void open() {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + folder.resolve("rows.db"));
        connection = Connection.builder().name("sqlite").dataSource(dataSource).build();
        for (String table : Arrays.asList("orders", "plain")) {
            connection.statement("create table " + table
                    + " (id integer primary key autoincrement, code text unique, status text,"
                    + " total integer default 0)");
        }
        connection.statement("create table lines (order_id int not null, no int not null,"
                + " primary key (order_id, no))");
        connection.events().onRowsChangedExcept(Collections.singletonList("plain"),
                (tx, change) -> changes.add(change));
        connection.events().onTablesChanged(tableEvents::add);
        db = SQLiteQuery.of(connection);
    }

    private static Map<String, Object> row(Object... pairs) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            row.put((String) pairs[i], pairs[i + 1]);
        }
        return row;
    }

    private void seed(String... codes) {
        for (String table : Arrays.asList("orders", "plain")) {
            for (String code : codes) {
                String sql = "insert into " + table + " (code, status) values (?, 'new')";
                connection.insert(sql, code);
            }
        }
    }

    private void seedMany(String table) {
        connection.statement("with recursive n(i) as (select 1 union all select i + 1 from n"
                + " where i < " + OVER_ONE_CHUNK + ") insert into " + table
                + " (total) select i from n");
    }

    private RowsChanged last() {
        return changes.get(changes.size() - 1);
    }

    private List<Long> lastIds() {
        List<Long> ids = new ArrayList<>();
        for (Map<String, Object> key : last().keys()) {
            ids.add(((Number) key.get("id")).longValue());
        }
        Collections.sort(ids);
        return ids;
    }

    private static List<Long> ids(long... values) {
        List<Long> ids = new ArrayList<>();
        for (long value : values) {
            ids.add(value);
        }
        return ids;
    }

    private long number(String sql) {
        return ((Number) connection.scalar(sql).orElseThrow()).longValue();
    }

    // ---- insert ----

    @Test
    void anInsertOfOneAndOfManyRowsReportsEveryKey() {
        assertTrue(db.table("orders").insert(row("code", "a")));
        assertEquals(ids(1), lastIds());

        assertTrue(db.table("orders").insert(Arrays.asList(row("code", "b"), row("code", "c"))));

        assertEquals(RowChangeKind.INSERTED, last().kind());
        assertEquals(ids(2, 3), lastIds());
    }

    @Test
    void anInsertOfDefaultValuesReportsItsKey() {
        db.table("orders").insert(row());

        assertEquals(ids(1), lastIds());
    }

    @Test
    void keysComeWithTheTypesOfANormalSelect() {
        db.table("orders").insert(row("code", "a"));
        db.table("lines").insert(row("order_id", 5_000_000_000L, "no", 1));

        Row selected = db.table("lines").get().iterator().next();

        assertEquals(selected.get("order_id"), last().keys().get(0).get("order_id"));
        assertEquals(selected.get("no"), last().keys().get(0).get("no"));
    }

    @Test
    void aRowSkippedByAConflictClauseOrATriggerIsNotReported() {
        connection.statement("create table ignoring (id integer primary key,"
                + " code text unique on conflict ignore)");
        connection.statement("create trigger skip_bad before insert on ignoring"
                + " when new.code = 'bad' begin select raise(ignore); end");

        db.table("ignoring").insert(Arrays.asList(row("code", "a"), row("code", "a"),
                row("code", "bad"), row("code", "b")));

        assertEquals(ids(1, 2), lastIds());
    }

    @Test
    void aFailingRowInTheMiddleOfAListLeavesNoRow() {
        assertThrows(QueryException.class, () -> db.table("orders")
                .insert(Arrays.asList(row("code", "a"), row("code", "a"), row("code", "b"))));

        assertEquals(0, number("select count(*) from orders"));
        assertTrue(changes.isEmpty());
        assertTrue(tableEvents.isEmpty());
    }

    // ---- insert or ignore, insert get id ----

    @Test
    void insertOrIgnoreReportsOnlyTheRowsItInserted() {
        seed("a");

        List<Map<String, Object>> rows = Arrays.asList(row("code", "a"), row("code", "b"));

        int watched = db.table("orders").insertOrIgnore(rows);
        int unwatched = db.table("plain").insertOrIgnore(rows);

        assertEquals(unwatched, watched);
        assertEquals(1, watched);
        assertEquals(1, last().keys().size());
        assertEquals(ids(number("select id from orders where code = 'b'")), lastIds());
    }

    @Test
    void insertOrIgnoreThatSkipsEveryRowCallsNoHook() {
        seed("a");

        assertEquals(0, db.table("orders").insertOrIgnore(row("code", "a")));

        assertTrue(changes.isEmpty());
    }

    @Test
    void insertGetIdReturnsTheSameIdAsWithoutAHook() {
        seed("a");

        Object watched = db.table("orders").insertGetId(row("code", "b"));
        Object unwatched = db.table("plain").insertGetId(row("code", "b"));

        assertEquals(unwatched, watched);
        assertEquals(ids(2), lastIds());
    }

    @Test
    void insertGetIdOfAKeyThatIsNotTheRowidReturnsThatColumn() {
        connection.statement("create table tokens (code text not null primary key, label text)");

        assertEquals("abc", db.table("tokens").insertGetId(row("code", "abc"), "code"));
        assertEquals(Collections.singletonList(row("code", "abc")), last().keys());
    }

    @Test
    void insertGetIdOfASkippedRowReturnsWhatItReturnsWithoutAHook() {
        connection.statement("create table skipping (id integer primary key,"
                + " code text unique on conflict ignore)");
        connection.insert("insert into skipping (code) values ('a')");

        Object unwatched = connection.events()
                .withoutRowChanges(() -> db.table("skipping").insertGetId(row("code", "a")));
        Object watched = db.table("skipping").insertGetId(row("code", "a"));

        assertEquals(unwatched, watched);
        assertNull(watched);
        assertTrue(changes.isEmpty());
    }

    // ---- insert using ----

    @Test
    void insertUsingReportsEveryInsertedRow() {
        seed("a", "b");

        int count = db.table("lines").insertUsing(Arrays.asList("order_id", "no"),
                q -> q.from("orders").select("id", "total"));

        assertEquals(2, count);
        assertEquals(Arrays.asList(row("order_id", 1, "no", 0), row("order_id", 2, "no", 0)),
                last().keys());
    }

    @Test
    void insertUsingKeepsTheTypeOfEveryValueAndAllowsRepeatedLabels() {
        connection.statement("create table source (i integer, r real, t text, b blob, n text)");
        connection.insert("insert into source values (1, 2.0, '3', x'00ff', null)");
        connection.statement("create table target (id integer primary key, i, r, t, b, n, t2)");

        db.table("target").insertUsing(Arrays.asList("i", "r", "t", "b", "n", "t2"),
                q -> q.from("source as s").select("s.i", "s.r", "s.t", "s.b", "s.n", "s.t"));

        Row types = connection.selectOne("select typeof(i) || ' ' || typeof(r) || ' ' || typeof(t)"
                + " || ' ' || typeof(b) || ' ' || typeof(n) || ' ' || typeof(t2) as types,"
                + " b as blob from target").orElseThrow();
        assertEquals("integer real text blob null text", types.get("types"));
        assertArrayEquals(new byte[] {0, -1}, (byte[]) types.get("blob"));
        assertEquals(1, last().keys().size());
    }

    @Test
    void insertUsingWithoutColumnsFillsTheWholeTable() {
        connection.statement("create table source (id integer, name text)");
        connection.insert("insert into source values (4, 'x')");
        connection.statement("create table target (id integer primary key, name text)");

        int count = db.table("target").insertUsing(Collections.emptyList(), q -> q.from("source"));

        assertEquals(1, count);

        assertEquals(ids(4), lastIds());
    }

    @Test
    void insertOrIgnoreUsingReportsOnlyTheRowsItInserted() {
        seed("a", "b");
        connection.statement("create table target (code text not null primary key)");
        connection.insert("insert into target values ('a')");

        int count = db.table("target").insertOrIgnoreUsing(Collections.singletonList("code"),
                q -> q.from("orders").select("code"));

        assertEquals(1, count);
        assertEquals(Collections.singletonList(row("code", "b")), last().keys());
    }

    @Test
    void insertUsingThatReadsNoRowCallsNoHook() {
        assertEquals(0, db.table("lines").insertUsing(Arrays.asList("order_id", "no"),
                q -> q.from("orders").select("id", "total")));

        assertTrue(changes.isEmpty());
    }

    // ---- upsert ----

    @Test
    void upsertReportsNewAndExistingRowsAsAffected() {
        seed("a");

        int watched = db.table("orders").upsert(Arrays.asList(row("code", "a", "status", "x"),
                row("code", "b", "status", "y")), Collections.singletonList("code"));
        int unwatched = db.table("plain").upsert(Arrays.asList(row("code", "a", "status", "x"),
                row("code", "b", "status", "y")), Collections.singletonList("code"));

        assertEquals(unwatched, watched);
        assertEquals(RowChangeKind.AFFECTED, changes.get(0).kind());
        assertEquals(ids(1, number("select id from orders where code = 'b'")), lastIds());
        assertEquals(Set.of(TableChangeKind.INSERTED, TableChangeKind.UPDATED),
                tableEvents.get(0).kinds("orders"));
    }

    @Test
    void anUpsertThatLeavesAConflictingRowAloneDoesNotReportIt() {
        seed("a");

        int count = db.table("orders").upsert(Arrays.asList(row("code", "a"), row("code", "b")),
                Collections.singletonList("code"), Collections.<String>emptyList());

        assertEquals(1, count);
        assertEquals(1, last().keys().size());
        assertEquals(ids(number("select id from orders where code = 'b'")), lastIds());
    }

    @Test
    void anUpsertFindsTheRowUnderTheCollationOfItsIndex() {
        connection.statement("create table people (id integer primary key, email text,"
                + " name text)");
        connection.statement("create unique index people_email on people (email collate nocase)");
        connection.insert("insert into people (email, name) values ('a@x', 'A')");

        db.table("people").upsert(Collections.singletonList(row("email", "A@X", "name", "B")),
                Collections.singletonList("email"), Collections.singletonList("name"));

        assertEquals(ids(1), lastIds());
    }

    @Test
    void anUpsertRowWithANullUniqueValueIsANewRow() {
        seed("a");

        db.table("orders").upsert(Collections.singletonList(row("code", null, "status", "x")),
                Collections.singletonList("code"), Collections.singletonList("status"));

        assertEquals(ids(number("select max(id) from orders")), lastIds());
    }

    @Test
    void anUpsertOnTheRowidColumnFindsItsRow() {
        seed("a");

        db.table("orders").upsert(Collections.singletonList(row("id", 1, "status", "x")),
                Collections.singletonList("id"), Collections.singletonList("status"));

        assertEquals(ids(1), lastIds());
    }

    @Test
    void anUpsertWithoutAPlainValueForAUniqueColumnIsRefusedBeforeAnyWrite() {
        seed("a");
        List<Map<String, Object>> missing = Collections.singletonList(row("status", "x"));
        List<Map<String, Object>> raw = Arrays.asList(row("code", "b"),
                row("code", Expression.raw("'c'")));

        for (List<Map<String, Object>> rows : Arrays.asList(missing, raw)) {
            DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class, () -> db
                    .table("orders").upsert(rows, Collections.singletonList("code")));
            assertEquals(DiwanDatabaseErrorCode.ROW_CHANGE_UNSUPPORTED, error.errorCode());
        }

        assertEquals(1, number("select count(*) from orders"));
        assertTrue(changes.isEmpty());
    }

    // ---- update and delete ----

    @Test
    void updateAndDeleteReportTheRowsTheyPicked() {
        seed("a", "b", "c");

        assertEquals(2, db.table("orders").where("id", ">", 1).update(row("status", "paid")));
        assertEquals(RowChangeKind.UPDATED, last().kind());
        assertEquals(ids(2, 3), lastIds());
        assertEquals(Set.of("status"), last().columns());

        assertEquals(1, db.table("orders").where("id", 2).delete());
        assertEquals(RowChangeKind.DELETED, last().kind());
        assertEquals(ids(2), lastIds());
    }

    @Test
    void anUpdateThatSetsTheValueItPicksByReportsThoseRows() {
        seed("a", "b");

        assertEquals(2, db.table("orders").where("status", "new").update(row("status", "paid")));

        assertEquals(ids(1, 2), lastIds());
    }

    @Test
    void aWriteThatMatchesNoRowCallsNoHook() {
        seed("a");

        assertEquals(0, db.table("orders").where("id", 9).update(row("status", "x")));
        assertEquals(0, db.table("orders").where("id", 9).delete());
        assertEquals(0, db.table("orders").limit(0).delete());

        assertTrue(changes.isEmpty());
        assertTrue(tableEvents.isEmpty());
    }

    @Test
    void anOffsetOrOrderWithoutALimitIsIgnoredAsWithoutAHook() {
        seed("a", "b");

        int watched = db.table("orders").orderBy("id").offset(1).update(row("status", "x"));
        int unwatched = db.table("plain").orderBy("id").offset(1).update(row("status", "x"));

        assertEquals(unwatched, watched);
        assertEquals(ids(1, 2), lastIds());
    }

    @Test
    void aLimitReportsOnlyTheRowsItChose() {
        seed("a", "b", "c");

        assertEquals(2, db.table("orders").orderByDesc("id").limit(2).update(row("status", "x")));
        assertEquals(ids(2, 3), lastIds());

        assertEquals(1, db.table("orders").orderByDesc("id").limit(1).delete());
        assertEquals(ids(3), lastIds());
    }

    @Test
    void joinsThatRepeatARowReportItOnce() {
        seed("a", "b");
        connection.insert("insert into lines values (1, 1), (1, 2)");

        int updated = db.table("orders").join("lines", "lines.order_id", "=", "orders.id")
                .update(row("status", "x"));
        assertEquals(1, updated);
        assertEquals(ids(1), lastIds());

        assertEquals(1, db.table("orders as o").join("lines as l", "l.order_id", "=", "o.id")
                .where("l.no", ">", 0).delete());
        assertEquals("orders", last().table());
        assertEquals(ids(1), lastIds());
    }

    @Test
    void anIncrementAndASubqueryValueWorkWithinOneChunk() {
        seed("a", "b");

        assertEquals(2, db.table("orders").increment("total", 5));
        assertEquals(1, db.table("orders").where("id", 1).update(row("status",
                db.table("plain").select("code").where("id", 2))));

        assertEquals(10, number("select sum(total) from orders"));
        assertEquals(ids(1), lastIds());
    }

    @Test
    void moreRowsThanOneChunkTakePlainValuesIncrementsAndDeletes() {
        seedMany("orders");

        assertEquals(OVER_ONE_CHUNK, db.table("orders").update(row("status", "x")));
        assertEquals(OVER_ONE_CHUNK, last().keys().size());
        assertEquals(OVER_ONE_CHUNK, db.table("orders").decrement("total", 1));
        assertEquals(1, number("select min(total) + 1 from orders"));
        assertEquals(OVER_ONE_CHUNK, db.table("orders").increment("total", 2.5));
        assertEquals(OVER_ONE_CHUNK, db.table("orders").delete());
        assertEquals(OVER_ONE_CHUNK, last().keys().size());
        assertEquals(0, number("select count(*) from orders"));
    }

    @Test
    void moreRowsThanOneChunkRefuseAValueEveryChunkWouldComputeAgain() {
        seedMany("orders");
        List<Object> values = Arrays.asList(Expression.raw("(select max(total) from orders) + 1"),
                db.table("orders").selectRaw("max(total)"));

        for (Object value : values) {
            DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                    () -> db.table("orders").update(row("total", value)));
            assertEquals(DiwanDatabaseErrorCode.ROW_CHANGE_UNSUPPORTED, error.errorCode());
        }

        assertEquals(OVER_ONE_CHUNK, number("select max(total) from orders"));
        assertTrue(changes.isEmpty());
    }

    @Test
    void aWriteOnATableNoHookWatchesSendsItsOwnStatementOnly() {
        seed("a");
        List<String> statements = new ArrayList<>();
        connection.events().listen(query -> statements.add(query.sql()));

        db.table("plain").where("id", 1).update(row("status", "x"));

        assertEquals(Collections.singletonList(
                "update \"plain\" set \"status\" = ? where \"id\" = ?"), statements);
    }

    @Test
    void aPretendedWriteSendsTheStatementOfAnUnwatchedOne() {
        List<String> statements = new ArrayList<>();

        connection.pretend(held -> {
            Builder orders = SQLiteQuery.of(held).table("orders").where("id", 1);
            orders.delete();
        }).forEach(query -> statements.add(query.sql()));

        assertEquals(Collections.singletonList("delete from \"orders\" where \"id\" = ?"),
                statements);
        assertTrue(changes.isEmpty());
    }
}
