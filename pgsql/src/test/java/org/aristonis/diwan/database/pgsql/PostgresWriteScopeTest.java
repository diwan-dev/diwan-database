// --- about start ---
// desc: Tests against real PostgreSQL that key conditions and writes change only the rows the
//   query matches.
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.Row;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.pgsql.fixtures.PostgresServer;
import org.aristonis.diwan.database.query.Builder;
import org.junit.jupiter.api.Test;

/** Rows 1, 2 and 4 match {@code a = 1 or b = 1}; skipped when PostgreSQL is not installed. */
class PostgresWriteScopeTest {

    private static Connection seeded() {
        Connection db = PostgresServer.newDatabase();
        db.statement("create table t (id int primary key, a int, b int)");
        db.statement("insert into t values (1, 1, 0), (2, 0, 1), (3, 0, 0), (4, 1, 0)");
        return db;
    }

    private static Builder table(Connection db) {
        return PostgresQuery.of(db).table("t");
    }

    private static Builder either(Connection db) {
        return table(db).where("a", 1).orWhere("b", 1);
    }

    private static List<Integer> ids(Iterable<Row> rows) {
        List<Integer> ids = new ArrayList<>();
        for (Row row : rows) {
            ids.add(((Number) row.get("id")).intValue());
        }
        return ids;
    }

    private static List<Integer> stored(Connection db) {
        return ids(table(db).orderBy("id").get());
    }

    @Test
    void keyConditionsKeepTheEarlierOr() {
        Connection db = seeded();

        assertEquals(0, either(db).delete(3));
        assertTrue(either(db).find(3).isEmpty());
        assertEquals(Arrays.asList(1, 2, 4), ids(either(db).lazyById(1)));
        assertEquals(1, either(db).delete(2));
        assertEquals(Arrays.asList(1, 3, 4), stored(db));
    }

    @Test
    void chunkByIdOverAnOrEnds() {
        List<Integer> seen = new ArrayList<>();

        either(seeded()).chunkById(1, rows -> {
            seen.addAll(ids(rows));
            return seen.size() < 10;
        });

        assertEquals(Arrays.asList(1, 2, 4), seen);
    }

    private static void assertRefused(Connection db, String clause, Consumer<Builder> shape) {
        Builder update = table(db);
        shape.accept(update);
        Builder delete = table(db);
        shape.accept(delete);

        for (DiwanDatabaseException error : Arrays.asList(
                assertThrows(DiwanDatabaseException.class,
                        () -> update.update(Collections.singletonMap("a", 5))),
                assertThrows(DiwanDatabaseException.class, delete::delete))) {
            assertEquals(DiwanDatabaseErrorCode.UNSUPPORTED_WRITE_CLAUSE, error.errorCode());
            assertEquals(clause, error.context().get("clause"));
        }
        assertEquals(Arrays.asList(1, 2, 3, 4), stored(db));
        assertEquals(0, table(db).where("a", 5).count());
    }

    @Test
    void aClauseTheWriteCannotCarryChangesNoRow() {
        Connection db = seeded();

        assertRefused(db, "offset", query -> query.orderBy("id").offset(2));
        assertRefused(db, "groupBy", query -> query.groupBy("a"));
        assertRefused(db, "having", query -> query.having("a", 1));
        assertRefused(db, "union", query -> query.union(table(db)));
    }

    @Test
    void aLimitStillHonoursTheOffset() {
        Connection db = seeded();

        assertEquals(1, table(db).orderBy("id").offset(1).limit(1).delete());
        assertEquals(Arrays.asList(1, 3, 4), stored(db));
    }
}
