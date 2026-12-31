// --- about start ---
// desc: Tests on a real SQLite file that key conditions and writes change only the rows the query
//   matches.
// --- about end ---
package org.aristonis.diwan.database.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.Row;
import org.aristonis.diwan.database.event.RowsChanged;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.query.Builder;
import org.aristonis.diwan.database.query.CursorPage;
import org.aristonis.diwan.database.query.QueryFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

/** Rows 1, 2 and 4 match {@code a = 1 or b = 1}; row 3 does not. */
class SQLiteWriteScopeTest {

    @TempDir
    Path folder;

    private final List<RowsChanged> changes = new ArrayList<>();
    private Connection connection;
    private QueryFactory db;

    @BeforeEach
    void open() {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + folder.resolve("scope.db"));
        connection = Connection.builder().name("sqlite").dataSource(dataSource).build();
        connection.statement("create table t (id integer primary key, a int, b int)");
        connection.insert("insert into t values (1, 1, 0), (2, 0, 1), (3, 0, 0), (4, 1, 0)");
        db = SQLiteQuery.of(connection);
    }

    private Builder either() {
        return db.table("t").where("a", 1).orWhere("b", 1);
    }

    private List<Long> ids(Iterable<Row> rows) {
        List<Long> ids = new ArrayList<>();
        for (Row row : rows) {
            ids.add(((Number) row.get("id")).longValue());
        }
        return ids;
    }

    private List<Long> stored() {
        return ids(db.table("t").orderBy("id").get());
    }

    @Test
    void deleteByIdAndFindKeepTheEarlierConditions() {
        assertEquals(0, either().delete(3));
        assertTrue(either().find(3).isEmpty());
        assertTrue(either().find(2).isPresent());
        assertEquals(1, either().delete(2));
        assertEquals(Arrays.asList(1L, 3L, 4L), stored());
    }

    @Test
    void chunkByIdAndLazyByIdOverAnOrEnd() {
        List<Long> seen = new ArrayList<>();

        either().chunkById(1, rows -> {
            seen.addAll(ids(rows));
            return seen.size() < 10;
        });

        assertEquals(Arrays.asList(1L, 2L, 4L), seen);
        assertEquals(Arrays.asList(1L, 2L, 4L), ids(either().lazyById(1)));
    }

    @Test
    void chunkByIdOverSeveralColumnsAfterAnOrEnds() {
        List<Long> seen = new ArrayList<>();

        either().chunkById(1, rows -> {
            seen.addAll(ids(rows));
            return seen.size() < 10;
        }, Arrays.asList("a", "id"));

        assertEquals(Arrays.asList(2L, 1L, 4L), seen);
    }

    @Test
    void compositeLazyByIdOverAnOrEnds() {
        assertEquals(Arrays.asList(2L, 1L, 4L),
                ids(either().lazyById(1, Arrays.asList("a", "id"))));
    }

    @Test
    void cursorPaginateByTwoColumnsKeepsTheOrOnEveryPage() {
        Builder ordered = either().orderBy("a").orderBy("id");

        CursorPage first = ordered.cursorPaginate(2);
        CursorPage second = ordered.cursorPaginate(2, first.nextCursor().orElseThrow());

        assertEquals(Arrays.asList(2L, 1L), ids(first.items()));
        assertEquals(Arrays.asList(4L), ids(second.items()));
        assertTrue(second.nextCursor().isEmpty());
    }

    @Test
    void updateOrInsertDoesNotTouchARowTheQueryExcludes() {
        either().updateOrInsert(
                Collections.singletonMap("id", 9), Collections.singletonMap("a", 1));

        assertEquals(Arrays.asList(1L, 2L, 3L, 4L, 9L), stored());
    }

    private void assertRefused(String clause, Consumer<Builder> shape) {
        Map<String, Object> values = Collections.singletonMap("a", 5);
        Builder update = db.table("t");
        shape.accept(update);
        Builder delete = db.table("t");
        shape.accept(delete);

        for (DiwanDatabaseException error : Arrays.asList(
                assertThrows(DiwanDatabaseException.class, () -> update.update(values)),
                assertThrows(DiwanDatabaseException.class, delete::delete))) {
            assertEquals(DiwanDatabaseErrorCode.UNSUPPORTED_WRITE_CLAUSE, error.errorCode());
            assertEquals(clause, error.context().get("clause"));
        }
        assertEquals(Arrays.asList(1L, 2L, 3L, 4L), stored());
        assertEquals(0, db.table("t").where("a", 5).count());
    }

    private void assertEveryClauseRefused() {
        assertRefused("offset", query -> query.orderBy("id").offset(2));
        assertRefused("groupBy", query -> query.groupBy("a"));
        assertRefused("having", query -> query.having("a", 1));
        assertRefused("union", query -> query.union(db.table("t")));
    }

    @Test
    void aClauseTheWriteCannotCarryChangesNoRow() {
        assertEveryClauseRefused();
    }

    @Test
    void aWatchedTableRefusesTheSameClauses() {
        connection.events().onRowsChanged((tx, change) -> changes.add(change));

        assertEveryClauseRefused();

        assertTrue(changes.isEmpty(), () -> "changes: " + changes);
    }

    @Test
    void aJoinStillCarriesTheOffsetAndTheGroup() {
        String offset = sqlOfDelete(db.table("t").join("u", "u.ref", "=", "t.id").offset(1));
        String grouped = sqlOfDelete(db.table("t").join("u", "u.ref", "=", "t.id").groupBy("t.a"));

        assertTrue(offset.contains("offset 1"), offset);
        assertTrue(grouped.contains("group by"), grouped);
    }

    private static String sqlOfDelete(Builder query) {
        return query.getGrammar().compileDelete(query);
    }

    @Test
    void aLimitStillHonoursTheOffset() {
        assertEquals(1, db.table("t").orderBy("id").offset(1).limit(1).delete());
        assertEquals(Arrays.asList(1L, 3L, 4L), stored());
    }
}
