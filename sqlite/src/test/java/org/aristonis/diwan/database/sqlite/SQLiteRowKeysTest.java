// --- about start ---
// desc: Tests which columns identify a changed row on a real SQLite file, and which tables are
//   refused.
// outline: aCompositeKeyComesInKeyOrder, aNullablePrimaryKeyIsNotReplacedByAUniqueIndex,
//   aTableWithNoUsableKeyRefusesTheWriteAndKeepsNoRow
// --- about end ---
package org.aristonis.diwan.database.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.event.RowsChanged;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

/** Key choice for the row hooks against a real SQLite file, one database per test. */
class SQLiteRowKeysTest {

    @TempDir
    Path folder;

    private final List<RowsChanged> changes = new ArrayList<>();
    private Connection db;

    @BeforeEach
    void open() {
        db = connection("");
    }

    private Connection connection(String prefix) {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + folder.resolve("keys.db"));
        Connection connection = Connection.builder().name("sqlite").dataSource(dataSource)
                .tablePrefix(prefix).build();
        connection.events().onRowsChanged((tx, change) -> changes.add(change));
        return connection;
    }

    private static Map<String, Object> row(Object... pairs) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            row.put((String) pairs[i], pairs[i + 1]);
        }
        return row;
    }

    private void insert(String table, Map<String, Object> row) {
        SQLiteQuery.of(db).table(table).insert(row);
    }

    private List<Map<String, Object>> lastKeys() {
        return changes.get(changes.size() - 1).keys();
    }

    private long count(String table) {
        String sql = "select count(*) from \"" + table + "\"";
        return ((Number) db.scalar(sql).orElseThrow()).longValue();
    }

    private void assertRefused(String table, Map<String, Object> row) {
        DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                () -> insert(table, row));
        assertEquals(DiwanDatabaseErrorCode.ROW_KEY_MISSING, error.errorCode());
        assertTrue(changes.isEmpty());
    }

    @Test
    void anIntegerPrimaryKeyIsTheKeyThoughItIsNotDeclaredNotNull() {
        db.statement("create table orders (id integer primary key, status text)");

        insert("orders", row("status", "new"));

        assertEquals(Collections.singletonList(row("id", 1)), lastKeys());
    }

    @Test
    void aCompositeKeyComesInKeyOrder() {
        db.statement("create table lines (qty int, no int not null, order_id int not null,"
                + " primary key (order_id, no))");

        insert("lines", row("order_id", 7, "no", 2, "qty", 5));

        assertEquals(Collections.singletonList(row("order_id", 7, "no", 2)), lastKeys());
        assertEquals(Arrays.asList("order_id", "no"), new ArrayList<>(lastKeys().get(0).keySet()));
    }

    @Test
    void aTextKeyDeclaredNotNullIsTheKey() {
        db.statement("create table tokens (code text not null primary key, label text)");

        insert("tokens", row("code", "abc", "label", "x"));

        assertEquals(Collections.singletonList(row("code", "abc")), lastKeys());
    }

    @Test
    void aNullablePrimaryKeyIsNotReplacedByAUniqueIndex() {
        db.statement("create table tokens (code text primary key, slug text not null unique)");

        assertRefused("tokens", row("code", "abc", "slug", "s1"));
        assertEquals(0, count("tokens"));
    }

    @Test
    void aMissingTableIsRefusedForItsKey() {
        assertRefused("nothing", row("a", "x"));
    }

    @Test
    void theUniqueIndexWithTheFewestColumnsThenTheFirstNameWins() {
        db.statement("create table t (a int not null, b int not null, c int not null,"
                + " d int not null)");
        db.statement("create unique index a_pair on t (a, b)");
        db.statement("create unique index z_one on t (c)");
        db.statement("create unique index b_one on t (d)");

        insert("t", row("a", 1, "b", 2, "c", 3, "d", 4));

        assertEquals(Collections.singletonList(row("d", 4)), lastKeys());
    }

    @Test
    void aTableWithNoUsableKeyRefusesTheWriteAndKeepsNoRow() {
        db.statement("create table loose (a text)");
        db.statement("create table nullable (a text unique)");
        db.statement("create table partial (a text not null, b int)");
        db.statement("create unique index partial_a on partial (a) where b = 1");
        db.statement("create table expression (a text not null)");
        db.statement("create unique index expression_a on expression (lower(a))");
        db.statement("create table descending (id integer primary key desc, a text)");
        db.statement("create table plain (id integer, a text)");

        for (String table : Arrays.asList("loose", "nullable", "partial", "expression",
                "descending", "plain")) {
            assertRefused(table, row("a", "x"));
            assertEquals(0, count(table), table);
        }
    }

    @Test
    void aTableWithoutRowidIsRefused() {
        db.statement("create table w (id integer primary key, a text) without rowid");
        db.statement("create table w2 (code text primary key, a text) without rowid");

        assertRefused("w", row("id", 1, "a", "x"));
        assertRefused("w2", row("code", "c", "a", "x"));
        assertEquals(0, count("w"));
        assertEquals(0, count("w2"));
    }

    @Test
    void theRefusalOfATableWithoutRowidSaysSoAndNamesTheWayOut() {
        db.statement("create table w (code text primary key, a text) without rowid");

        DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                () -> insert("w", row("code", "c", "a", "x")));

        assertEquals(DiwanDatabaseErrorCode.ROW_KEY_MISSING, error.errorCode());
        assertEquals(Collections.singletonMap("table", "w"), error.context());
        assertTrue(error.getMessage().contains("without rowid"), error.getMessage());
        assertTrue(error.getMessage().contains("onRowsChangedExcept"), error.getMessage());
    }

    @Test
    void aTableWithAColumnNamedRowidIsRefused() {
        db.statement("create table t (id integer primary key, \"RowId\" text)");

        assertRefused("t", row("RowId", "x"));
        assertEquals(0, count("t"));
    }

    @Test
    void aViewAndAVirtualTableWithoutAKeyAreRefused() {
        db.statement("create table base (id integer primary key, a text)");
        db.statement("create view shown as select * from base");
        db.statement("create virtual table search using fts5(a)");

        assertRefused("shown", row("a", "x"));
        assertRefused("search", row("a", "x"));
        assertEquals(0, count("search"));
    }

    @Test
    void aMixedCaseTableIsFoundByAnyCase() {
        db.statement("create table \"Orders\" (\"Id\" integer primary key, status text)");

        insert("orders", row("status", "new"));

        assertEquals("orders", changes.get(0).table());
        assertEquals(Collections.singletonList(row("Id", 1)), lastKeys());
    }

    @Test
    void theTablePrefixIsPartOfTheNameReadAndNotOfTheNameReported() {
        db.statement("create table app_orders (id integer primary key, status text)");
        db = connection("app_");

        insert("orders", row("status", "new"));
        SQLiteQuery.of(db).table("orders as o").where("o.id", 1).update(row("status", "paid"));

        assertEquals("orders", changes.get(1).table());
        assertEquals(Collections.singletonList(row("id", 1)), lastKeys());
    }

    @Test
    void anAttachedSchemaIsReadForItsOwnKey() {
        db.statement("create table orders (a text)");

        db.session(held -> {
            held.statement("attach database '" + folder.resolve("other.db") + "' as other");
            held.statement("create table other.orders (code text not null primary key, a text)");
            SQLiteQuery.of(held).table("other.orders").insert(row("code", "c", "a", "x"));
            SQLiteQuery.of(held).table("other.orders").where("code", "c").delete();
            return null;
        });

        assertEquals("other.orders", changes.get(0).table());
        assertEquals(Collections.singletonList(row("code", "c")), changes.get(0).keys());
        assertEquals(Collections.singletonList(row("code", "c")), changes.get(1).keys());
    }

    @Test
    void aTemporaryTableHidesTheOtherOneAsItDoesForTheWrite() {
        db.statement("create table t (a text)");

        db.session(held -> {
            held.statement("create temp table t (id integer primary key, a text)");
            SQLiteQuery.of(held).table("t").insert(row("a", "x"));
            return null;
        });

        assertEquals(Collections.singletonList(row("id", 1)), lastKeys());
    }

    @Test
    void theNextWriteReadsTheKeyAgainAfterAMigration() {
        db.statement("create table t (id integer primary key, a text)");
        insert("t", row("a", "x"));
        db.statement("drop table t");
        db.statement("create table t (a text not null primary key)");

        insert("t", row("a", "y"));

        assertEquals(Collections.singletonList(row("a", "y")), lastKeys());
    }
}
