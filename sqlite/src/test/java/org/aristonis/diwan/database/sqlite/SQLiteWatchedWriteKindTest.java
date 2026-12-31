// --- about start ---
// desc: Tests that a watched write reports the same query kind as the unwatched one, with the
//   SQLite row writes and with the returning ones.
// outline: aWriteKeepsItsKind, aFailedWriteKeepsItsKind
// --- about end ---
package org.aristonis.diwan.database.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.QueryKind;
import org.aristonis.diwan.database.event.ConnectionListener;
import org.aristonis.diwan.database.event.QueryExecuted;
import org.aristonis.diwan.database.event.QueryFailed;
import org.aristonis.diwan.database.exception.QueryException;
import org.aristonis.diwan.database.query.Builder;
import org.aristonis.diwan.database.query.QueryFactory;
import org.aristonis.diwan.database.query.ReturningRowWrites;
import org.aristonis.diwan.database.query.RowWrites;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.sqlite.SQLiteDataSource;

class SQLiteWatchedWriteKindTest {

    /** Each write of the builder, on a row named by {@code name}. */
    enum Write {
        INSERT((db, name) -> db.table("t").insert(row("name", name))),
        INSERT_GET_ID((db, name) -> db.table("t").insertGetId(row("name", name))),
        INSERT_OR_IGNORE((db, name) -> db.table("t").insertOrIgnore(row("name", name))),
        INSERT_USING((db, name) -> db.table("t").insertUsing(List.of("name"),
                sub -> sub.from("source").select("name").where("name", name))),
        UPSERT((db, name) -> db.table("t").upsert(List.of(row("id", 9, "name", name)),
                List.of("id"))),
        UPDATE((db, name) -> db.table("t").where("kept", 1).update(row("name", name))),
        UPDATE_NOTHING((db, name) -> db.table("t").where("id", 99).update(row("name", name))),
        DELETE((db, name) -> db.table("t").where("kept", 1).delete()),
        DELETE_NOTHING((db, name) -> db.table("t").where("id", 99).delete());

        private final Consumer2 run;

        Write(Consumer2 run) {
            this.run = run;
        }
    }

    private interface Consumer2 {
        void accept(QueryFactory db, String name);
    }

    @TempDir
    Path folder;

    private int files;

    private static Map<String, Object> row(Object... pairs) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            row.put((String) pairs[i], pairs[i + 1]);
        }
        return row;
    }

    // The kinds of the events of the write statements, the reads around them left out.
    private List<QueryKind> kinds(Write write, String name, boolean isWatched,
            boolean isReturning, boolean isFailing) {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + folder.resolve("kind" + files++ + ".db"));
        Connection db = Connection.builder().name("sqlite").dataSource(dataSource).build();
        db.statement("create table t (id integer primary key, name text, kept int default 0)");
        db.statement("create table source (name text)");
        db.insert("insert into source values (?)", name);
        db.insert("insert into t (name, kept) values (?, 1)", isFailing ? "boom" : "old");
        for (String event : List.of("insert", "update")) {
            db.statement("create trigger no_" + event + " before " + event + " on t"
                    + " when new.name = 'boom' begin select raise(abort, 'no'); end");
        }
        db.statement("create trigger no_delete before delete on t when old.name = 'boom'"
                + " begin select raise(abort, 'no'); end");
        if (isWatched) {
            db.events().onRowsChanged((tx, change) -> { });
        }
        List<QueryKind> kinds = new ArrayList<>();
        db.events().addListener(new ConnectionListener() {
            @Override
            public void queryExecuted(QueryExecuted event) {
                keep(kinds, event.sql(), event.kind());
            }

            @Override
            public void queryFailed(QueryFailed event) {
                keep(kinds, event.sql(), event.kind());
            }
        });
        QueryFactory factory = isReturning ? returning(db) : SQLiteQuery.of(db);
        if (isFailing) {
            assertThrows(QueryException.class, () -> write.run.accept(factory, name));
        } else {
            write.run.accept(factory, name);
        }
        return kinds;
    }

    private static void keep(List<QueryKind> kinds, String sql, QueryKind kind) {
        boolean isWrite = sql.startsWith("insert") || sql.startsWith("update")
                || sql.startsWith("delete");
        if (isWrite && !sql.endsWith("where 0")) {
            kinds.add(kind);
        }
    }

    private static QueryFactory returning(Connection db) {
        SQLiteQueryGrammar grammar = new SQLiteQueryGrammar("") {
            @Override
            public RowWrites rowWrites() {
                return new ReturningRowWrites() {
                    @Override
                    public List<String> keyColumns(Builder query) {
                        return Collections.singletonList("id");
                    }
                };
            }
        };
        return QueryFactory.of(db, grammar, new SQLiteProcessor());
    }

    private void assertSameKinds(Write write, String name, boolean isFailing) {
        List<QueryKind> unwatched = kinds(write, name, false, false, isFailing);
        assertFalse(unwatched.isEmpty());
        assertEquals(unwatched, kinds(write, name, true, false, isFailing), "rowid writes");
        assertEquals(unwatched, kinds(write, name, true, true, isFailing), "returning writes");
    }

    @ParameterizedTest
    @EnumSource(Write.class)
    void aWriteKeepsItsKind(Write write) {
        assertSameKinds(write, "new", false);
    }

    @ParameterizedTest
    @EnumSource(value = Write.class, names = {"UPDATE_NOTHING", "DELETE_NOTHING"},
            mode = EnumSource.Mode.EXCLUDE)
    void aFailedWriteKeepsItsKind(Write write) {
        assertSameKinds(write, "boom", true);
    }
}
