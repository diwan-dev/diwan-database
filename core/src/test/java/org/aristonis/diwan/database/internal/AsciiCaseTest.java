// --- about start ---
// desc: Tests that AsciiCase folds only the letters A to Z.
// --- about end ---
package org.aristonis.diwan.database.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AsciiCaseTest {

    private static final String KELVIN = "K";
    private static final String DOTTED_I = "İ";

    @Test
    void lowerFoldsAsciiLetters() {
        assertEquals("abc_xyz-09", AsciiCase.lower("ABC_Xyz-09"));
    }

    @Test
    void lowerLeavesOtherLettersAlone() {
        assertEquals(KELVIN + DOTTED_I + "É", AsciiCase.lower(KELVIN + DOTTED_I + "É"));
    }

    @Test
    void lowerOfAnEmptyTextIsEmpty() {
        assertEquals("", AsciiCase.lower(""));
    }

    @Test
    void equalsIgnoreCaseMatchesAsciiLookAlikes() {
        assertTrue(AsciiCase.equalsIgnoreCase("Email", "eMAIL"));
        assertFalse(AsciiCase.equalsIgnoreCase("email", "emails"));
    }

    @Test
    void theKelvinSignIsNotAPlainK() {
        assertFalse(AsciiCase.equalsIgnoreCase(KELVIN, "k"));
        assertFalse(AsciiCase.equalsIgnoreCase(KELVIN, "K"));
        assertFalse(AsciiCase.equalsIgnoreCase(DOTTED_I, "i"));
    }
}
