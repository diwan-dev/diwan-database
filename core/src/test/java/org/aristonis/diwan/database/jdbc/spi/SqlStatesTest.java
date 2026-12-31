// --- about start ---
// desc: Tests the SQL state class helpers and the ASCII-only product name fold.
// --- about end ---
package org.aristonis.diwan.database.jdbc.spi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Locale;
import org.junit.jupiter.api.Test;

class SqlStatesTest {

    @Test
    void stateClassIsTheFirstTwoCharactersOfAFiveCharacterState() {
        assertEquals("23", SqlStates.stateClass("23505"));
        assertEquals("08", SqlStates.stateClass("08006"));
    }

    @Test
    void stateClassIsNullForNullOrAWrongLength() {
        assertNull(SqlStates.stateClass(null));
        assertNull(SqlStates.stateClass("2350"));
        assertNull(SqlStates.stateClass("235055"));
    }

    @Test
    void foldLowersAsciiLettersOnly() {
        assertEquals("postgresql", SqlStates.fold("PostgreSQL"));
        assertEquals("sqlite 3", SqlStates.fold("SQLite 3"));
        assertEquals("h2", SqlStates.fold("H2"));
    }

    @Test
    void foldLeavesNonAsciiLettersUnchanged() {
        assertEquals("ſ", SqlStates.fold("ſ"));
        assertEquals("ı", SqlStates.fold("ı"));
        assertEquals("K", SqlStates.fold("K"));
        assertEquals("İ", SqlStates.fold("İ"));
    }

    @Test
    void foldOfNullIsEmpty() {
        assertEquals("", SqlStates.fold(null));
    }

    @Test
    void foldDoesNotDependOnTheDefaultLocale() {
        Locale saved = Locale.getDefault();
        try {
            Locale.setDefault(new Locale("tr", "TR"));

            assertEquals("title", SqlStates.fold("TITLE"));
            assertEquals("i", SqlStates.fold("I"));
        } finally {
            Locale.setDefault(saved);
        }
    }
}
