// --- about start ---
// desc: Tests that SQLite sets no identifier limit and counts a name in code points.
// --- about end ---
package org.aristonis.diwan.database.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SQLiteIdentifierLengthTest {

    private final SQLiteSchemaGrammar grammar = new SQLiteSchemaGrammar();

    @Test
    void theLimitIsUnbounded() {
        assertEquals(Integer.MAX_VALUE, grammar.maxIdentifierLength());
    }

    @Test
    void aSupplementaryCharacterCountsAsOne() {
        assertEquals(1, grammar.identifierLength("😀"));
        assertEquals(3, grammar.identifierLength("a😀b"));
    }

    @Test
    void aMultiByteLetterCountsAsOne() {
        assertEquals(2, grammar.identifierLength("عر"));
    }
}
