// --- about start ---
// desc: Tests how the base grammar writes text literals, quotes and NUL characters.
// --- about end ---
package org.aristonis.diwan.database.schema.grammar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.Test;

class SchemaGrammarLiteralTest {

    private static final class BaseGrammar extends SchemaGrammar {
        String literalOf(Object value) {
            return literal(value);
        }
    }

    @Test
    void textLiteralsDoubleQuotesAndKeepBackslashes() {
        assertEquals("'it''s C:\\'", new BaseGrammar().literalOf("it's C:\\"));
    }

    @Test
    void textWithANulCharacterIsRefused() {
        DiwanDatabaseException failure =
                assertThrows(DiwanDatabaseException.class, () -> new BaseGrammar().literalOf("a\0b"));

        assertEquals(DiwanDatabaseErrorCode.NUL_IN_STRING, failure.errorCode());
    }
}
