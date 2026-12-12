// --- about start ---
// desc: Tests the cleaning of the key, table and column names given to the shared factory.
// --- about end ---
package org.aristonis.diwan.database.driver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class ConstraintDetailsTest {

    @Test
    void ofKeepsAGoodKeyTableAndColumns() {
        ConstraintDetails details = ConstraintDetails.of("users_email_unique", "users", Arrays.asList("email"));

        assertEquals("users_email_unique", details.key().orElseThrow());
        assertEquals("users", details.table().orElseThrow());
        assertEquals(Arrays.asList("email"), details.columns());
    }

    @Test
    void ofDropsAKeyLongerThan128Characters() {
        String longKey = new String(new char[129]).replace('\0', 'k');
        String limitKey = new String(new char[128]).replace('\0', 'k');

        assertTrue(ConstraintDetails.of(longKey, "users", null).key().isEmpty());
        assertEquals(limitKey, ConstraintDetails.of(limitKey, "users", null).key().orElseThrow());
    }

    @Test
    void ofDropsAKeyWithAControlCharacter() {
        assertTrue(ConstraintDetails.of("bad\nkey", "users", null).key().isEmpty());
        assertTrue(ConstraintDetails.of("bad\u0000key", "users", null).key().isEmpty());
    }

    @Test
    void ofDropsAnEmptyKeyAndAnEmptyTable() {
        ConstraintDetails details = ConstraintDetails.of("", "", null);

        assertTrue(details.key().isEmpty());
        assertTrue(details.table().isEmpty());
    }

    @Test
    void ofKeepsOnlyTheGoodColumnsOfAListWithABadName() {
        List<String> columns = Arrays.asList("a", "bad\tname", "", null, "b");

        assertEquals(Arrays.asList("a", "b"), ConstraintDetails.of(null, null, columns).columns());
    }

    @Test
    void ofGivesAnEmptyListForNullColumnsAndForColumnsThatAllFail() {
        assertTrue(ConstraintDetails.of("k", "t", null).columns().isEmpty());
        assertTrue(ConstraintDetails.of("k", "t", Arrays.asList("", "x\ny")).columns().isEmpty());
    }
}
