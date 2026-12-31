// --- about start ---
// desc: Tests what a watched write reports and refuses, and that an unwatched write sends only its
//   own statement, on a real database.
// outline: RowCaptureTest
// --- about end ---
package org.aristonis.diwan.database.query;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.event.RowChangeKind;
import org.aristonis.diwan.database.event.RowsChanged;
import org.aristonis.diwan.database.event.TableChangeKind;
import org.aristonis.diwan.database.event.TablesChanged;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

class RowCaptureTest {

    private static final String INSERT = "insert into \"items\" (\"id\", \"name\") values (?, ?)";

    @TempDir
    Path folder;

    private final List<String> statements = new ArrayList<>();
    private final List<RowsChanged> changes = new ArrayList<>();
    private final List<TablesChanged> tableEvents = new ArrayList<>();
    private Connection db;

    @BeforeEach
    void createTables() {
        SQLiteDataSource source = new SQLiteDataSource();
        source.setUrl("jdbc:sqlite:" + folder.resolve("capture.db"));
        db = Connection.builder().name("main").dataSource(source).build();
        db.statement("create table items (id integer primary key, name text, n integer default 0)");
        db.statement("create table pairs (a integer, b integer, v text, primary key (b, a))");
        db.events().listen(query -> statements.add(query.sql()));
        db.events().onTablesChanged(tableEvents::add);
    }

    private void watch() {
        db.events().onRowsChanged((tx, change) -> changes.add(change));
    }

    private Builder table(String name, String... key) {
        CaptureGrammar grammar = new CaptureGrammar(Arrays.asList(key));
        return QueryFactory.of(db, grammar, new KeyProcessor()).table(name);
    }

    private Builder items() {
        return table("items", "id");
    }

    private static Map<String, Object> row(Object... pairs) {
        return RecordingConnection.row(pairs);
    }

    private void seed() {
        db.statement("insert into items (id, name) values (1, 'a'), (2, 'b')");
        statements.clear();
    }

    private static List<Long> ids(RowsChanged change) {
        List<Long> ids = new ArrayList<>();
        for (Map<String, Object> key : change.keys()) {
            ids.add(((Number) key.get("id")).longValue());
        }
        Collections.sort(ids);
        return ids;
    }

    private RowsChanged onlyChange() {
        assertEquals(1, changes.size());
        return changes.get(0);
    }

    private String name(int id) {
        return db.select("select name from items where id = " + id).iterator().next().get("name").toString();
    }

    private long count() {
        return ((Number) db.select("select count(*) as c from items").iterator().next().get("c")).longValue();
    }

    private static DiwanDatabaseErrorCode codeOf(Runnable work) {
        return (DiwanDatabaseErrorCode) assertThrows(DiwanDatabaseException.class, work::run).errorCode();
    }

    @Test
    void withoutAHookEveryWriteSendsOnlyItsOwnStatement() {
        items().insert(row("id", 1, "name", "a"));
        items().insertGetId(row("id", 2, "name", "b"));
        items().insertOrIgnore(row("id", 1, "name", "a"));
        items().upsert(Collections.singletonList(row("id", 1, "name", "c")), Collections.singletonList("id"));
        items().where("id", 1).update(row("name", "d"));
        items().where("id", 1).increment("n");
        items().insertUsing(Arrays.asList("id", "name"),
                query -> query.from("items").selectRaw("\"id\" + 10, \"name\""));
        items().where("id", 1).delete();

        assertEquals(Arrays.asList(
                INSERT,
                INSERT,
                INSERT + " on conflict do nothing",
                INSERT + " on conflict (\"id\") do update set \"id\" = \"excluded\".\"id\", "
                        + "\"name\" = \"excluded\".\"name\"",
                "update \"items\" set \"name\" = ? where \"id\" = ?",
                "update \"items\" set \"n\" = \"n\" + 1 where \"id\" = ?",
                "insert into \"items\" (\"id\", \"name\") select \"id\" + 10, \"name\" from \"items\"",
                "delete from \"items\" where \"id\" = ?"), statements);
    }

    @Test
    void reportsTheKeysOfInsertedRows() {
        watch();

        boolean inserted = items().insert(Arrays.asList(row("id", 1, "name", "a"), row("id", 2, "name", "b")));

        assertTrue(inserted);
        assertEquals(RowChangeKind.INSERTED, onlyChange().kind());
        assertEquals("items", onlyChange().table());
        assertEquals(Arrays.asList(1L, 2L), ids(onlyChange()));
        assertTrue(onlyChange().columns().isEmpty());
        assertEquals(EnumSet.of(TableChangeKind.INSERTED), tableEvents.get(0).kinds("items"));
    }

    @Test
    void insertGetIdReturnsTheIdAndReportsTheKey() {
        watch();

        Object id = items().insertGetId(row("name", "a"));

        assertEquals(Long.valueOf(1), id);
        assertEquals(Collections.singletonList(1L), ids(onlyChange()));
    }

    @Test
    void anUpdateReportsTheSetColumns() {
        seed();
        watch();

        int updated = items().where("id", 2).update(row("name", "x"));

        assertEquals(1, updated);
        assertEquals(RowChangeKind.UPDATED, onlyChange().kind());
        assertEquals(Collections.singletonList(2L), ids(onlyChange()));
        assertEquals(Collections.singleton("name"), onlyChange().columns());
    }

    @Test
    void incrementAndDecrementReportAnUpdate() {
        seed();
        watch();

        items().increment("n", 2);
        items().where("id", 1).decrement("n");

        assertEquals(RowChangeKind.UPDATED, changes.get(0).kind());
        assertEquals(Arrays.asList(1L, 2L), ids(changes.get(0)));
        assertEquals(Collections.singleton("n"), changes.get(1).columns());
        assertEquals(Collections.singletonList(1L), ids(changes.get(1)));
    }

    @Test
    void aDeleteReportsTheDeletedKeys() {
        seed();
        watch();

        int deleted = items().delete();

        assertEquals(2, deleted);
        assertEquals(RowChangeKind.DELETED, onlyChange().kind());
        assertEquals(Arrays.asList(1L, 2L), ids(onlyChange()));
        assertEquals(EnumSet.of(TableChangeKind.DELETED), tableEvents.get(0).kinds("items"));
    }

    @Test
    void rowsAnInsertSkipsAreNotReported() {
        seed();
        watch();

        int inserted = items().insertOrIgnore(Arrays.asList(row("id", 1, "name", "a"),
                row("id", 3, "name", "c")));
        int none = items().insertOrIgnore(row("id", 1, "name", "a"));

        assertEquals(1, inserted);
        assertEquals(0, none);
        assertEquals(Collections.singletonList(3L), ids(onlyChange()));
        assertEquals(1, tableEvents.size());
    }

    @Test
    void insertsFromASubqueryReportTheirKeys() {
        seed();
        watch();

        int copied = items().insertUsing(Arrays.asList("id", "name"),
                query -> query.from("items").selectRaw("\"id\" + 10, \"name\""));
        int ignored = items().insertOrIgnoreUsing(Arrays.asList("id", "name"),
                query -> query.from("items").selectRaw("\"id\" + 10, \"name\""));

        assertEquals(2, copied);
        assertEquals(2, ignored);
        assertEquals(Arrays.asList(11L, 12L), ids(changes.get(0)));
        assertEquals(Arrays.asList(21L, 22L), ids(changes.get(1)));
    }

    @Test
    void anUpsertReportsNewAndChangedRowsAsAffected() {
        seed();
        watch();

        int written = items().upsert(Arrays.asList(row("id", 2, "name", "x"), row("id", 3, "name", "y")),
                Collections.singletonList("id"), Collections.singletonList("name"));

        assertEquals(2, written);
        assertEquals(RowChangeKind.AFFECTED, onlyChange().kind());
        assertEquals(Arrays.asList(2L, 3L), ids(onlyChange()));
        assertEquals(Collections.singleton("name"), onlyChange().columns());
        assertEquals(EnumSet.of(TableChangeKind.INSERTED, TableChangeKind.UPDATED),
                tableEvents.get(0).kinds("items"));
    }

    @Test
    void aCompositeKeyIsGivenInKeyColumnOrder() {
        watch();

        table("pairs", "b", "a").insert(row("a", 1, "b", 2, "v", "x"));

        assertEquals(new ArrayList<>(Arrays.asList("b", "a")),
                new ArrayList<>(onlyChange().keys().get(0).keySet()));
    }

    @Test
    void aWriteOfNothingRunsNothing() {
        watch();

        assertTrue(items().insert(Collections.<Map<String, Object>>emptyList()));
        assertEquals(0, items().insertOrIgnore(Collections.<Map<String, Object>>emptyList()));
        assertEquals(0, items().upsert(Collections.<Map<String, Object>>emptyList(),
                Collections.singletonList("id")));

        assertTrue(statements.isEmpty());
        assertTrue(changes.isEmpty());
    }

    @Test
    void anUpdateThatMatchesNoRowRunsNoHook() {
        watch();

        assertEquals(0, items().where("id", 9).update(row("name", "x")));

        assertTrue(changes.isEmpty());
        assertTrue(tableEvents.isEmpty());
    }

    @Test
    void aTableWithoutAKeyIsRefusedBeforeTheWrite() {
        seed();
        watch();

        DiwanDatabaseErrorCode code = codeOf(() -> table("items").delete());

        assertEquals(DiwanDatabaseErrorCode.ROW_KEY_MISSING, code);
        assertTrue(statements.isEmpty());
        assertEquals(2, count());
    }

    @Test
    void settingAKeyColumnIsRefusedBeforeTheWrite() {
        seed();
        watch();
        List<Map<String, Object>> rows = Collections.singletonList(row("id", 1, "name", "x"));
        List<String> byName = Collections.singletonList("name");
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("Id", 7);

        assertEquals(DiwanDatabaseErrorCode.ROW_KEY_CHANGED,
                codeOf(() -> items().update(row("items.ID", 7))));
        assertEquals(DiwanDatabaseErrorCode.ROW_KEY_CHANGED, codeOf(() -> items().increment("id")));
        assertEquals(DiwanDatabaseErrorCode.ROW_KEY_CHANGED, codeOf(() -> items().upsert(rows, byName)));
        assertEquals(DiwanDatabaseErrorCode.ROW_KEY_CHANGED,
                codeOf(() -> items().upsert(rows, byName, values)));

        assertTrue(statements.isEmpty());
        assertTrue(changes.isEmpty());
    }

    @Test
    void anUpsertMayRepeatItsUniqueColumn() {
        seed();
        watch();

        items().upsert(Collections.singletonList(row("id", 1, "name", "x")), Collections.singletonList("id"));

        assertEquals(new LinkedHashSet<>(Arrays.asList("id", "name")), onlyChange().columns());
        assertEquals("x", name(1));
    }

    @Test
    void aFailingHookUndoesTheWriteAndAnnouncesNothing() {
        seed();
        IllegalStateException failure = new IllegalStateException("no log");
        db.events().onRowsChanged((tx, change) -> {
            throw failure;
        });

        IllegalStateException caught = assertThrows(IllegalStateException.class,
                () -> items().where("id", 1).update(row("name", "x")));

        assertSame(failure, caught);
        assertEquals("a", name(1));
        assertTrue(tableEvents.isEmpty());
    }

    @Test
    void aRawConditionEndingInACommentStillReturnsTheKeys() {
        seed();
        watch();

        int deleted = items().whereRaw("\"id\" = 1 -- the first").delete();

        assertEquals(1, deleted);
        assertEquals(Collections.singletonList(1L), ids(onlyChange()));
    }

    @Test
    void aGrammarThatCannotReportRowsRefusesAWatchedWrite() {
        seed();
        watch();
        QueryFactory plain = QueryFactory.of(db, new TestQueries.TestGrammar(""), new Processor());

        DiwanDatabaseErrorCode code = codeOf(() -> plain.table("items").delete());

        assertEquals(DiwanDatabaseErrorCode.ROW_CHANGE_UNSUPPORTED, code);
        assertEquals(2, count());
    }

    @Test
    void aSkippedTableAndSwitchedOffHooksSendTheStatementOnly() {
        seed();
        db.events().onRowsChangedExcept(Collections.singletonList("items"), (tx, change) -> changes.add(change));

        items().where("id", 1).update(row("name", "x"));
        db.events().withoutRowChanges(() -> {
            table("pairs").where("a", 1).delete();
        });

        assertEquals(Arrays.asList("update \"items\" set \"name\" = ? where \"id\" = ?",
                "delete from \"pairs\" where \"a\" = ?"), statements);
        assertFalse(tableEvents.isEmpty());
        assertTrue(changes.isEmpty());
    }

    @Test
    void everyPublicWriteTellsTheHookOrRunsThroughOneThatDoes() {
        Map<String, Runnable> checks = new LinkedHashMap<>();
        checks.put("insert", () -> items().insert(row("id", 10, "name", "a")));
        checks.put("insertGetId", () -> items().insertGetId(row("id", 11, "name", "a")));
        checks.put("insertUsing", () -> items().insertUsing(Arrays.asList("id", "name"),
                query -> query.from("items").selectRaw("\"id\" + 100, \"name\"")));
        checks.put("insertOrIgnoreUsing", () -> items().insertOrIgnoreUsing(Arrays.asList("id", "name"),
                query -> query.from("items").selectRaw("\"id\" + 1000, \"name\"")));
        checks.put("insertOrIgnore", () -> items().insertOrIgnore(row("id", 12, "name", "a")));
        checks.put("upsert", () -> items().upsert(Collections.singletonList(row("id", 1, "name", "u")),
                Collections.singletonList("id")));
        checks.put("update", () -> items().where("id", 1).update(row("name", "v")));
        checks.put("delete", () -> items().where("id", 2).delete());
        checks.put("truncate", () -> items().truncate());
        Set<String> runningThroughOne = new HashSet<>(Arrays.asList(
                "updateOrInsert", "increment", "decrement", "incrementEach", "decrementEach"));
        Set<String> named = new HashSet<>(checks.keySet());
        named.addAll(runningThroughOne);
        Set<String> declared = new HashSet<>();
        for (Method method : WriteQueries.class.getDeclaredMethods()) {
            if (Modifier.isPublic(method.getModifiers()) && !method.isSynthetic()) {
                declared.add(method.getName());
            }
        }
        assertEquals(named, declared);
        seed();
        watch();

        checks.forEach((name, write) -> {
            changes.clear();
            write.run();
            assertEquals(1, changes.size(), name);
        });
    }

    /** Returns a fixed key and writes the conflict forms the test database accepts. */
    private static final class CaptureGrammar extends UpsertStubGrammar {
        private final List<String> key;

        CaptureGrammar(List<String> key) {
            this.key = key;
        }

        @Override
        public String compileInsertOrIgnoreUsing(Builder query, List<String> columns, String sql) {
            return compileInsertUsing(query, columns, sql).replaceFirst("insert", "insert or ignore");
        }

        @Override
        public Map<String, List<Object>> compileTruncate(Builder query) {
            return Collections.singletonMap("delete from \"items\"", Collections.<Object>emptyList());
        }

        @Override
        protected RowWrites rowWrites() {
            return new ReturningRowWrites() {
                @Override
                public List<String> keyColumns(Builder query) {
                    return key;
                }
            };
        }
    }

    private static final class KeyProcessor extends Processor {
        @Override
        public Object processInsertGetId(Builder query, String sql, List<Object> values, String sequence) {
            query.getConnection().insert(sql, values);
            return 0L;
        }
    }
}
