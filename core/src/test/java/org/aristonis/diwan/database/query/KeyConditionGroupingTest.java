// --- about start ---
// desc: Tests that the key conditions a method adds itself limit the "or" written before them.
// --- about end ---
package org.aristonis.diwan.database.query;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** An {@code or} the caller wrote must not widen a key condition added after it. */
class KeyConditionGroupingTest {

    private static final String GROUPED = "where (\"a\" = ? or \"b\" = ?) and ";

    private final RecordingConnection recorder = new RecordingConnection();

    private Builder either() {
        return recorder.db().table("t").where("a", 1).orWhere("b", 2);
    }

    private static void assertHas(String sql, String part) {
        assertTrue(sql.contains(part), sql);
    }

    @Test
    void deleteByIdBracketsTheEarlierOr() {
        either().delete(7);

        assertEquals("delete from \"t\" " + GROUPED + "\"t\".\"id\" = ?", recorder.last().sql());
        assertEquals(Arrays.<Object>asList(1, 2, 7), recorder.last().bindings());
    }

    @Test
    void deleteByIdWithoutAnOrStaysFlat() {
        recorder.db().table("t").where("a", 1).delete(7);

        assertEquals("delete from \"t\" where \"a\" = ? and \"t\".\"id\" = ?",
                recorder.last().sql());
    }

    @Test
    void findBracketsTheEarlierOr() {
        either().find(7);

        assertHas(recorder.last().sql(), GROUPED + "\"id\" = ?");
        assertEquals(Arrays.<Object>asList(1, 2, 7), recorder.last().bindings());
    }

    @Test
    void forPageByIdBracketsTheEarlierOr() {
        assertHas(either().forPageAfterId(5, 7).toSql(), GROUPED + "\"id\" > ?");
        assertHas(either().forPageBeforeId(5, null).toSql(), GROUPED + "\"id\" is not null");
    }

    @Test
    void chunkByIdOverSeveralColumnsBracketsTheEarlierOr() {
        either().chunkById(2, rows -> true, Arrays.asList("x", "y"));

        assertHas(recorder.last().sql(), GROUPED + "\"x\" is not null and \"y\" is not null");
    }

    @Test
    void cursorPaginateBracketsTheEarlierOrInBothDirections() {
        either().orderBy("id")
                .cursorPaginate(2, new Cursor(Collections.singletonMap("id", 5), true));

        assertHas(recorder.last().sql(), GROUPED + "(\"id\" > ?)");
        assertEquals(Arrays.<Object>asList(1, 2, 5L), recorder.last().bindings());

        either().orderBy("id")
                .cursorPaginate(2, new Cursor(Collections.singletonMap("id", 5), false));

        assertHas(recorder.last().sql(), GROUPED + "(\"id\" < ?)");
    }

    @Test
    void cursorPaginateBracketsTheOrOfAUnionPart() {
        Builder part = recorder.db().table("u").where("c", 3).orWhere("d", 4);

        either().union(part).orderBy("id")
                .cursorPaginate(2, new Cursor(Collections.singletonMap("id", 5), true));

        assertHas(recorder.last().sql(), "where (\"c\" = ? or \"d\" = ?) and (\"id\" > ?)");
        assertEquals(Arrays.<Object>asList(1, 2, 5L, 3, 4, 5L), recorder.last().bindings());
    }

    @Test
    void updateOrInsertBracketsTheEarlierOr() {
        Map<String, Object> attributes = Collections.singletonMap("k", 9);

        either().updateOrInsert(attributes);

        assertHas(recorder.calls.get(0).sql(), GROUPED);
    }
}
