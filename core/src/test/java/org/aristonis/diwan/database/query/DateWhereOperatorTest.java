// --- about start ---
// desc: Tests that an unsupported operator on a date where is refused before anything is added.
// --- about end ---
package org.aristonis.diwan.database.query;

import static org.aristonis.diwan.database.query.ErrorAsserts.assertCode;
import static org.aristonis.diwan.database.query.TestQueries.db;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/** An unsupported operator on a date-based where is refused before anything is added. */
class DateWhereOperatorTest {

    private static final String INJECTION = "? OR 1=1";

    @Test
    void anUnknownOperatorOnEveryDateWhereIsRefusedAndNothingIsAdded() {
        Builder query = db().table("posts");

        assertRefused(() -> query.whereDate("created_at", INJECTION, "2018-01-02"));
        assertRefused(() -> query.orWhereDate("created_at", INJECTION, "2018-01-02"));
        assertRefused(() -> query.whereTime("created_at", INJECTION, "10:00:00"));
        assertRefused(() -> query.orWhereTime("created_at", INJECTION, "10:00:00"));
        assertRefused(() -> query.whereYear("created_at", INJECTION, 2018));
        assertRefused(() -> query.orWhereYear("created_at", INJECTION, 2018));
        assertRefused(() -> query.whereDay("created_at", INJECTION, 2));
        assertRefused(() -> query.orWhereDay("created_at", INJECTION, 2));
        assertRefused(() -> query.whereMonth("created_at", INJECTION, 1));
        assertRefused(() -> query.orWhereMonth("created_at", INJECTION, 1));
        assertTrue(query.getWheres().isEmpty());
        assertTrue(query.getBindings().isEmpty());
    }

    @Test
    void aKnownOperatorOnAWhereDateIsWrittenAsTheGrammarSpellsIt() {
        Builder query = db().table("posts").whereDate("created_at", ">=", "2018-01-02");

        assertEquals("select * from \"posts\" where date(\"created_at\") >= ?", query.toSql());
        assertEquals(List.of("2018-01-02"), query.getBindings());
    }

    private static void assertRefused(Executable call) {
        assertCode(DiwanDatabaseErrorCode.INVALID_WHERE_OPERATOR, call);
    }
}
