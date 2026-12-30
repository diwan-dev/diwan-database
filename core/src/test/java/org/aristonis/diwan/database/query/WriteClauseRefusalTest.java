// --- about start ---
// desc: Tests that delete and update refuse the clauses their statement cannot carry.
// --- about end ---
package org.aristonis.diwan.database.query;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.Map;
import java.util.function.Consumer;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.Test;

/** Without a limit or a join a write holds only the table and the wheres. */
class WriteClauseRefusalTest {

    private static final Map<String, Object> VALUES = Collections.singletonMap("a", 1);

    private final RecordingConnection recorder = new RecordingConnection();

    private void assertRefused(String clause, Consumer<Builder> shape) {
        Builder update = recorder.db().table("t");
        shape.accept(update);
        Builder delete = recorder.db().table("t");
        shape.accept(delete);

        assertClause(clause,
                assertThrows(DiwanDatabaseException.class, () -> update.update(VALUES)));
        assertClause(clause, assertThrows(DiwanDatabaseException.class, delete::delete));
        assertTrue(recorder.calls.isEmpty(), () -> "statements ran: " + recorder.calls);
    }

    private static void assertClause(String clause, DiwanDatabaseException error) {
        assertEquals(DiwanDatabaseErrorCode.UNSUPPORTED_WRITE_CLAUSE, error.errorCode());
        assertEquals(clause, error.context().get("clause"));
    }

    @Test
    void anOffsetIsRefused() {
        assertRefused("offset", query -> query.offset(1));
    }

    @Test
    void aGroupIsRefused() {
        assertRefused("groupBy", query -> query.groupBy("a"));
    }

    @Test
    void aHavingIsRefused() {
        assertRefused("having", query -> query.having("a", 1));
    }

    @Test
    void aUnionIsRefused() {
        assertRefused("union", query -> query.union(recorder.db().table("u")));
    }

    @Test
    void theFirstClauseInCheckOrderIsNamed() {
        assertRefused("offset", query -> query.groupBy("a").offset(1));
    }

    @Test
    void anOrderAndAZeroOffsetAreAllowed() {
        recorder.db().table("t").orderBy("a").offset(0).delete();

        assertEquals("delete from \"t\"", recorder.last().sql());
    }
}
