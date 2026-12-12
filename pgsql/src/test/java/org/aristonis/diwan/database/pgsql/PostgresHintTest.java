// --- about start ---
// desc: Tests the hint the PostgreSQL translator gives for a statement that cannot run inside a
//   transaction, and that other states and null get none.
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PostgresHintTest {

    private static final String EXPECTED =
            " The statement cannot run inside a transaction; in a migration, make withinTransaction() return false.";

    private final PostgresFailureTranslator translator = new PostgresFailureTranslator();

    @Test
    void stateTwentyFiveZeroZeroOneGivesTheMigrationHint() {
        assertEquals(Optional.of(EXPECTED), translator.hint("25001"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"25000", "25P01", "23505", "40P01", "", "2500"})
    void otherStatesGiveNoHint(String state) {
        assertTrue(translator.hint(state).isEmpty());
    }

    @Test
    void aNullStateGivesNoHint() {
        assertTrue(translator.hint(null).isEmpty());
    }
}
