// --- about start ---
// desc: Tests that a watched write on a real SQLite file stores and reports what the unwatched
//   write does, also with raw values, skipped rows, listeners and an old SQLite.
// outline: raw values, update and delete, listeners, schema reads, old versions
// --- about end ---
package org.aristonis.diwan.database.sqlite;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.DatabaseMetaData;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import javax.sql.DataSource;
import org.aristonis.diwan.contracts.error.ErrorCode;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.Expression;
import org.aristonis.diwan.database.Row;
import org.aristonis.diwan.database.event.RowsChanged;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.exception.QueryException;
import org.aristonis.diwan.database.query.QueryFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

/** The table {@code plain} is a twin of {@code orders} that the hook skips. */
class SQLiteRowWriteFixesTest {

    private static final String NEXT_TOTAL = "(select coalesce(max(total), 0) + 1 from %s)";

    @TempDir
    Path folder;

    private final List<RowsChanged> changes = new ArrayList<>();
    private Connection connection;
    private QueryFactory db;

    @BeforeEach
    void open() {
        connection = watched(dataSource());
        for (String table : Arrays.asList("orders", "plain")) {
            connection.statement("create table " + table + " (id integer primary key,"
                    + " code text unique, total, note)");
        }
        db = SQLiteQuery.of(connection);
    }

    private SQLiteDataSource dataSource() {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + folder.resolve("fixes.db"));
        return dataSource;
    }

    private Connection watched(DataSource dataSource) {
        Connection watched = Connection.builder().name("sqlite").dataSource(dataSource).build();
        watched.events().onRowsChangedExcept(Arrays.asList("plain", "noise"),
                (tx, change) -> changes.add(change));
        return watched;
    }

    private static Map<String, Object> row(Object... pairs) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            row.put((String) pairs[i], pairs[i + 1]);
        }
        return row;
    }

    private List<Map<String, Object>> lastKeys() {
        return changes.get(changes.size() - 1).keys();
    }

    private List<String> stored(String table) {
        List<String> rows = new ArrayList<>();
        String sql = "select quote(code) || ' ' || quote(total) || ' ' || quote(note) as r from "
                + table + " order by id";
        for (Row row : connection.select(sql)) {
            rows.add(row.get("r").toString());
        }
        return rows;
    }

    private static List<Map<String, Object>> rawRows(String table) {
        Expression next = Expression.raw(String.format(NEXT_TOTAL, table));
        return Arrays.asList(row("code", "a", "total", next, "note", 2.5),
                row("code", "b", "total", next, "note", Expression.raw("x'00ff'")),
                row("code", "c", "total", 7, "note", null));
    }

    private static ErrorCode codeOf(Runnable write) {
        return assertThrows(DiwanDatabaseException.class, write::run).errorCode();
    }

    // ---- raw values in a list ----

    @Test
    void rawValuesOfAListAreComputedBeforeTheFirstRowIsWritten() {
        db.table("orders").insert(rawRows("orders"));
        db.table("plain").insert(rawRows("plain"));

        assertEquals(stored("plain"), stored("orders"));
        assertEquals(3, lastKeys().size());
    }

    @Test
    void rawValuesOfAnInsertOrIgnoreAndAnUpsertListAreComputedOnce() {
        db.table("orders").insertOrIgnore(rawRows("orders"));
        db.table("plain").insertOrIgnore(rawRows("plain"));
        List<String> code = Collections.singletonList("code");

        db.table("orders").upsert(rawRows("orders"), code);
        db.table("plain").upsert(rawRows("plain"), code);

        assertEquals(stored("plain"), stored("orders"));
    }

    // ---- keys ----

    @Test
    void valuesOfEveryBindingTypeFindTheirRowAgain() {
        Object[][] cases = {
            {"boolean", Boolean.TRUE},
            {"numeric", new BigDecimal("12.50")},
            {"blob", new byte[] {0, -1}},
            {"integer", Instant.parse("2026-01-02T03:04:05Z")},
            {"text", LocalDate.of(2026, 1, 2)},
        };
        for (int i = 0; i < cases.length; i++) {
            String table = "typed" + i;
            connection.statement("create table " + table + " (k " + cases[i][0]
                    + " not null primary key, v text)");
            db.table(table).insert(row("k", cases[i][1], "v", "a"));

            db.table(table).upsert(Collections.singletonList(row("k", cases[i][1], "v", "b")),
                    Collections.singletonList("k"));

            Object selected = connection.selectOne("select k from " + table).orElseThrow()
                    .get("k");
            Object reported = lastKeys().get(0).get("k");
            if (selected instanceof byte[]) {
                assertArrayEquals((byte[]) selected, (byte[]) reported);
            } else {
                assertEquals(selected, reported, table);
            }
        }
    }

    @Test
    void aRowAListWritesTwiceHasOneKeyAndCountsTwice() {
        List<Map<String, Object>> rows = Arrays.asList(row("code", "a", "total", 1),
                row("code", "a", "total", 2));

        int count = db.table("orders").upsert(rows, Collections.singletonList("code"));

        assertEquals(2, count);
        assertEquals(1, lastKeys().size());
    }

    @Test
    void anInsertOrIgnoreListReportsARepeatedRowOnce() {
        int count = db.table("orders").insertOrIgnore(Arrays.asList(row("code", "a"),
                row("code", "a"), row("code", "b")));

        assertEquals(2, count);
        assertEquals(2, lastKeys().size());
    }

    // ---- update and delete ----

    @Test
    void anUpdateThatSkipsAPickedRowIsRefusedAndUndone() {
        connection.statement("create table ignoring (id integer primary key,"
                + " code text unique on conflict ignore)");
        connection.insert("insert into ignoring (code) values ('a'), ('b')");

        assertEquals(DiwanDatabaseErrorCode.ROW_CHANGE_UNSUPPORTED,
                codeOf(() -> db.table("ignoring").update(row("code", "c"))));

        assertEquals(0, db.table("ignoring").where("code", "c").count());
        assertTrue(changes.isEmpty());
    }

    @Test
    void aDeletedRowThatATriggerPutsBackIsReported() {
        connection.insert("insert into orders (id, code) values (1, 'a')");
        connection.statement("create trigger again after delete on orders begin"
                + " insert into orders (id, code) values (old.id, old.code); end");

        assertEquals(1, db.table("orders").where("id", 1).delete());

        assertEquals(Collections.singletonList(row("id", 1)), lastKeys());
    }

    @Test
    void aTableThatAMismatchedForeignKeyNamesStillTakesInserts() {
        connection.statement("pragma foreign_keys = on");
        connection.statement("create table lines (id integer primary key,"
                + " note text references orders (note))");

        assertTrue(db.table("orders").insert(row("id", 5, "code", "e")));

        assertEquals(Collections.singletonList(row("id", 5)), lastKeys());
    }

    @Test
    void aRowADeleteSkipsIsNotReported() {
        connection.insert("insert into orders (id, code) values (1, 'a'), (2, 'b')");
        connection.statement("create trigger keep before delete on orders when old.code = 'a'"
                + " begin select raise(ignore); end");

        assertEquals(1, db.table("orders").delete());

        assertEquals(Collections.singletonList(row("id", 2)), lastKeys());
    }

    @Test
    void anUpdateOfTheRowidUnderAnotherNameIsAKeyChange() {
        connection.insert("insert into orders (id, code) values (1, 'a')");

        for (String name : Arrays.asList("rowid", "_rowid_", "OID", "orders.rowid")) {
            assertEquals(DiwanDatabaseErrorCode.ROW_KEY_CHANGED,
                    codeOf(() -> db.table("orders").update(row(name, 9))), name);
        }

        assertEquals(1, db.table("orders").where("id", 1).count());
    }

    @Test
    void anUpsertThatSetsTheRowidUnderAnotherNameIsAKeyChange() {
        connection.insert("insert into orders (id, code) values (1, 'a')");

        assertEquals(DiwanDatabaseErrorCode.ROW_KEY_CHANGED,
                codeOf(() -> db.table("orders").upsert(Collections.singletonList(row("code", "a")),
                        Collections.singletonList("code"), row("rowid", 9))));

        assertEquals(1, db.table("orders").where("id", 1).count());
    }

    @Test
    void aColumnNamedOidIsAnOrdinaryColumn() {
        connection.statement("create table things (id integer primary key, oid text)");
        connection.insert("insert into things (id) values (1)");

        assertEquals(1, db.table("things").update(row("oid", "x")));

        assertEquals(Collections.singletonList(row("id", 1)), lastKeys());
    }

    @Test
    void anUpdateThatPicksNoRowFailsOnAWrongColumnAsWithoutAHook() {
        for (String table : Arrays.asList("orders", "plain")) {
            assertThrows(QueryException.class,
                    () -> db.table(table).where("id", 9).update(row("nope", 1)));
        }
    }

    // ---- listeners and schema reads ----

    @Test
    void aListenerThatInsertsDoesNotChangeTheKeysRead() {
        connection.statement("create table noise (id integer primary key)");
        connection.insert("insert into noise (id) values (100)");
        connection.events().listen(query -> {
            if (query.sql().startsWith("insert") && query.sql().contains("\"orders\"")) {
                connection.insert("insert into noise default values");
            }
        });

        db.table("orders").insert(row("code", "a"));
        assertEquals(Collections.singletonList(row("id", 1)), lastKeys());
        db.table("orders").upsert(Collections.singletonList(row("code", null)),
                Collections.singletonList("code"), Collections.singletonList("total"));
        assertEquals(Collections.singletonList(row("id", 2)), lastKeys());
        assertEquals(3L, db.table("orders").insertGetId(row("code", "c")));
    }

    @Test
    void anOldSqliteProcessorReadsTheIdBeforeAListenerInserts() {
        connection.statement("create table noise (id integer primary key)");
        connection.insert("insert into noise (id) values (100)");
        connection.events().listen(query -> {
            if (query.sql().startsWith("insert into \"plain\"")) {
                connection.insert("insert into noise default values");
            }
        });
        QueryFactory old = QueryFactory.of(connection, new SQLiteQueryGrammar(""),
                new SQLiteProcessor(c -> "3.34.1"));

        assertEquals(1L, old.table("plain").insertGetId(row("code", "a")));
    }

    @Test
    void theTableIsDescribedOnceForEachWrite() {
        List<String> reads = new ArrayList<>();
        connection.events().listen(query -> {
            if (query.sql().contains("pragma_table_")) {
                reads.add(query.sql());
            }
        });

        db.table("orders").insertGetId(row("code", "a"));
        db.table("orders").upsert(Collections.singletonList(row("code", "a")),
                Collections.singletonList("code"));
        db.table("orders").where("id", 1).update(row("total", 1));

        assertEquals(3, reads.size());
    }

    // ---- old versions ----

    @Test
    void onAnOldSqliteTheIdIsTheRowidWhateverTheSequenceNames() {
        Connection old = watched(reporting("3.34.1"));
        old.statement("create table tokens (code text not null primary key)");

        Object id = SQLiteQuery.of(old).table("tokens").insertGetId(row("code", "abc"), "code");

        assertEquals(1L, id);
        assertEquals(Collections.singletonList(row("code", "abc")), lastKeys());
    }

    @Test
    void anUpsertBelow324IsRefusedWithAHookToo() {
        SQLiteQueryGrammar old = new SQLiteQueryGrammar("") {
            @Override
            protected void checkUpsert(String databaseVersion) {
                super.checkUpsert("3.22.0");
            }
        };
        QueryFactory factory = QueryFactory.of(connection, old, new SQLiteProcessor());

        assertEquals(DiwanDatabaseErrorCode.UNSUPPORTED_SERVER_VERSION,
                codeOf(() -> factory.table("orders").upsert(
                        Collections.singletonList(row("code", "a")),
                        Collections.singletonList("code"))));

        assertTrue(changes.isEmpty());
    }

    // ---- attached schema ----

    @Test
    void joinsAndLimitsOnAnAttachedSchemaReportTheirRows() {
        connection.statement("create table lines (order_id int)");
        connection.insert("insert into lines values (1)");

        connection.session(held -> {
            held.statement("attach database '" + folder.resolve("other.db") + "' as other");
            held.statement("create table other.orders (id integer primary key, total int)");
            held.insert("insert into other.orders (id) values (1), (2), (3)");
            QueryFactory on = SQLiteQuery.of(held);

            assertEquals(1, on.table("other.orders")
                    .join("lines", "lines.order_id", "=", "orders.id")
                    .update(row("total", 5)));
            assertEquals(Collections.singletonList(row("id", 1)), lastKeys());
            assertEquals(1, on.table("other.orders").orderByDesc("id").limit(1).delete());
            assertEquals(Collections.singletonList(row("id", 3)), lastKeys());
            return null;
        });
    }

    // A condition that answers differently each time it is asked: the rows read for the keys and
    // a second run of it need not agree.
    private static final String COIN = "abs(random()) % 2 = 0";

    // Enough tries that a second run of the condition would almost surely have matched once.
    private static final int TRIES = 60;

    @Test
    void aWatchedDeleteWhoseConditionChangesNeverChangesARowItDidNotPick() {
        for (int i = 0; i < TRIES; i++) {
            connection.statement("delete from orders");
            connection.statement("insert into orders (id, code) values (1, 'a')");

            int deleted = db.table("orders").whereRaw(COIN).delete();

            assertEquals(1 - deleted, stored("orders").size());
        }
    }

    @Test
    void aWatchedUpdateWhoseConditionChangesNeverChangesARowItDidNotPick() {
        for (int i = 0; i < TRIES; i++) {
            connection.statement("delete from orders");
            connection.statement("insert into orders (id, code) values (1, 'a')");

            int updated = db.table("orders").whereRaw(COIN).update(row("note", "seen"));

            String note = updated == 1 ? "'seen'" : "NULL";
            assertEquals(List.of("'a' NULL " + note), stored("orders"));
        }
    }

    // The driver of the test with another version in its metadata.
    private DataSource reporting(String version) {
        return proxy(DataSource.class, dataSource(), "getConnection", opened -> proxy(
                java.sql.Connection.class, (java.sql.Connection) opened, "getMetaData",
                metaData -> proxy(DatabaseMetaData.class, (DatabaseMetaData) metaData,
                        "getDatabaseProductVersion", real -> version)));
    }

    private static <T> T proxy(Class<T> type, T target, String name,
            UnaryOperator<Object> replace) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
                (self, method, args) -> {
                    Object result = invoke(method, target, args);
                    return method.getName().equals(name) ? replace.apply(result) : result;
                }));
    }

    private static Object invoke(Method method, Object target, Object[] args) throws Throwable {
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }
}
