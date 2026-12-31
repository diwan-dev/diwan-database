// --- about start ---
// desc: Tests which statements can skip the probe for a placeholder left without a value.
// --- about end ---
package org.aristonis.diwan.database.android;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Once every value was bound, only a text that could hold more placeholders needs the probe. */
public class AndroidBindingsTest {

    @Test
    public void ordinarySqlNeedsNoProbe() {
        assertFalse(AndroidBindings.mayHaveMorePlaceholders("select 1", 0));
        assertFalse(AndroidBindings.mayHaveMorePlaceholders("update t set a = ? where id = ?", 2));
        assertFalse(AndroidBindings.mayHaveMorePlaceholders("select :a, @b, $c, #d", 4));
        assertFalse(AndroidBindings.mayHaveMorePlaceholders("insert into t values (?,?,?)", 3));
        assertFalse(AndroidBindings.mayHaveMorePlaceholders("select ? where a = '?'", 2));
    }

    @Test
    public void moreMarkersThanValuesNeedTheProbe() {
        assertTrue(AndroidBindings.mayHaveMorePlaceholders("select ?", 0));
        assertTrue(AndroidBindings.mayHaveMorePlaceholders("select ?, ?", 1));
        assertTrue(AndroidBindings.mayHaveMorePlaceholders("select '10:00', ?", 1));
        assertTrue(AndroidBindings.mayHaveMorePlaceholders("select ? -- why?", 1));
    }

    @Test
    public void aNumberedPlaceholderAlwaysNeedsTheProbe() {
        assertTrue(AndroidBindings.mayHaveMorePlaceholders("select ?5", 1));
        assertTrue(AndroidBindings.mayHaveMorePlaceholders("select ?, ?100", 2));
    }
}
