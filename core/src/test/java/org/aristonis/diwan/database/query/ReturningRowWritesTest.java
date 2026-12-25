// --- about start ---
// desc: Tests the statements a returning database sends for each write and how it reads the keys.
// outline: ReturningRowWritesTest
// --- about end ---
package org.aristonis.diwan.database.query;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.Test;

class ReturningRowWritesTest {

    private static final List<String> ID = Collections.singletonList("id");

    private final RecordingConnection recording = new RecordingConnection();
    private final RowWrites writes = new ReturningRowWrites() {
        @Override
        public List<String> keyColumns(Builder query) {
            return ID;
        }
    };

    private Builder users() {
        return recording.db().table("users");
    }

    private static Map<String, Object> row(Object... pairs) {
        return RecordingConnection.row(pairs);
    }

    @Test
    void anInsertAddsTheReturningListOnANewLine() {
        String sql = "insert into \"users\" (\"name\") values (?)\nreturning \"id\"";
        recording.returns(sql, Collections.singletonList(row("id", 5)));

        RowWrites.Written written = writes.insert(users(), Collections.singletonList(row("name", "a")), ID);

        assertEquals("select", recording.last().method());
        assertEquals(sql, recording.last().sql());
        assertEquals(Collections.singletonList("a"), recording.last().bindings());
        assertEquals(1, written.count());
        assertEquals(Collections.singletonList(row("id", 5)), written.keys());
    }

    @Test
    void theCountIsTheNumberOfReturnedRows() {
        String sql = "update \"users\" set \"name\" = ? where \"age\" = ?\nreturning \"id\"";
        recording.returns(sql, Arrays.asList(row("id", 1), row("id", 2)));

        RowWrites.Written written = writes.update(users().where("age", 3), row("name", "b"), ID);

        assertEquals(2, written.count());
        assertEquals(Arrays.asList("b", 3), recording.last().bindings());
    }

    @Test
    void aDeleteOfNoRowHasNoKeys() {
        RowWrites.Written written = writes.delete(users().where("id", 1), ID);

        assertEquals("delete from \"users\" where \"id\" = ?\nreturning \"id\"", recording.last().sql());
        assertEquals(0, written.count());
        assertEquals(Collections.emptyList(), written.keys());
    }

    @Test
    void aCompositeKeyKeepsItsOrder() {
        List<String> key = Arrays.asList("b", "a");
        recording.returns("delete from \"users\"\nreturning \"b\", \"a\"",
                Collections.singletonList(row("a", 1, "b", 2)));

        RowWrites.Written written = writes.delete(users(), key);

        assertEquals(key, new ArrayList<>(written.keys().get(0).keySet()));
    }

    @Test
    void insertGetIdReturnsTheSequenceWithTheKeyAsALong() {
        String sql = "insert into \"users\" (\"name\") values (?)\nreturning \"id\", \"number\"";
        recording.returns(sql, Collections.singletonList(row("id", 5, "number", 9)));

        RowWrites.Written written = writes.insertGetId(users(), row("name", "a"), "number", ID);

        assertEquals(Long.valueOf(9), written.id());
        assertEquals(Collections.singletonList(row("id", 5)), written.keys());
    }

    @Test
    void insertGetIdNamesAKeySequenceOnce() {
        String sql = "insert into \"users\" (\"name\") values (?)\nreturning \"id\"";
        recording.returns(sql, Collections.singletonList(row("id", 5)));

        assertEquals(Long.valueOf(5), writes.insertGetId(users(), row("name", "a"), "id", ID).id());
    }

    @Test
    void anInsertGetIdWithoutAReturnedRowFails() {
        DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                () -> writes.insertGetId(users(), row("name", "a"), "id", ID));

        assertEquals(DiwanDatabaseErrorCode.ROW_CHANGE_UNSUPPORTED, error.errorCode());
    }

    @Test
    void aMissingKeyColumnInTheResultFails() {
        recording.returns("delete from \"users\"\nreturning \"id\"",
                Collections.singletonList(row("other", 1)));

        DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                () -> writes.delete(users(), ID));

        assertEquals(DiwanDatabaseErrorCode.ROW_CHANGE_UNSUPPORTED, error.errorCode());
    }

    @Test
    void aSubqueryInsertPassesItsBindingsThrough() {
        String sql = "insert into \"users\" (\"name\") select ?\nreturning \"id\"";
        recording.returns(sql, Collections.singletonList(row("id", 1)));

        writes.insertUsing(users(), Collections.singletonList("name"), "select ?",
                Collections.<Object>singletonList("a"), false, ID);

        assertEquals(sql, recording.last().sql());
        assertEquals(Collections.singletonList("a"), recording.last().bindings());
    }

    @Test
    void conflictFormsUseTheGrammarsStatement() {
        QueryFactory db = recording.db(new UpsertStubGrammar());

        writes.insertOrIgnore(db.table("users"), Collections.singletonList(row("id", 1)), ID);
        writes.upsert(db.table("users"), Collections.singletonList(row("id", 1)), ID,
                Collections.<String>emptyList(), row("name", "z"), ID);

        assertEquals("insert into \"users\" (\"id\") values (?) on conflict do nothing\nreturning \"id\"",
                recording.calls.get(0).sql());
        assertEquals("insert into \"users\" (\"id\") values (?) on conflict (\"id\") do update set "
                + "\"name\" = ?\nreturning \"id\"", recording.calls.get(1).sql());
        assertEquals(Arrays.asList(1, "z"), recording.calls.get(1).bindings());
    }
}
