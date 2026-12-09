// --- about start ---
// desc: Tests the set-once holder: the value is returned, a second set and null are refused.
// --- about end ---
package org.aristonis.diwan.database.eloquent.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.Test;

class AccessTest {

    @Test
    void setValueIsReturned() {
        Access.Holder<String> holder = new Access.Holder<>("sample");
        String value = "bridge";

        holder.set(value);

        assertSame(value, holder.get());
        assertTrue(holder.isSet());
    }

    @Test
    void secondSetThrows() {
        Access.Holder<String> holder = new Access.Holder<>("sample");
        holder.set("first");

        DiwanDatabaseException e = assertThrows(DiwanDatabaseException.class, () -> holder.set("second"));
        assertEquals(DiwanDatabaseErrorCode.INVARIANT_BROKEN, e.errorCode());

        assertEquals("diwan.database.INVARIANT_BROKEN: Internal access [sample] is already set", e.getMessage());
        assertEquals("first", holder.get());
    }

    @Test
    void unsetHolderThrows() {
        Access.Holder<String> holder = new Access.Holder<>("sample");

        DiwanDatabaseException e = assertThrows(DiwanDatabaseException.class, holder::get);
        assertEquals(DiwanDatabaseErrorCode.INVARIANT_BROKEN, e.errorCode());

        assertFalse(holder.isSet());
        assertTrue(e.getMessage().startsWith("diwan.database.INVARIANT_BROKEN: Internal access [sample] is not set"));
    }

    @Test
    void nullValueIsRefused() {
        Access.Holder<String> holder = new Access.Holder<>("sample");

        assertThrows(NullPointerException.class, () -> holder.set(null));
        assertFalse(holder.isSet());
    }
}
