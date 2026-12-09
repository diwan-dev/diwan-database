// --- about start ---
// desc: Tests that a table-change event keeps its tables in change order, looks tables up by
//   name without regard to case, and does not change after it is built.
// outline: TablesChangedTest
// --- about end ---
package org.aristonis.diwan.database.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.Test;

class TablesChangedTest {

    private static Map<String, Set<TableChangeKind>> sample() {
        Map<String, Set<TableChangeKind>> map = new LinkedHashMap<>();
        map.put("bookings", EnumSet.of(TableChangeKind.INSERTED));
        map.put("items", EnumSet.of(TableChangeKind.UPDATED, TableChangeKind.DELETED));
        return map;
    }

    @Test
    void tablesKeepTheOrderOfTheMapAndAreUnmodifiable() {
        TablesChanged event = new TablesChanged("main", sample());

        assertEquals("main", event.connectionName());
        assertEquals(Arrays.asList("bookings", "items"), List.copyOf(event.tables()));
        assertThrows(UnsupportedOperationException.class, () -> event.tables().add("x"));
    }

    @Test
    void kindsReturnsTheKindsOfATableIgnoringCase() {
        TablesChanged event = new TablesChanged("main", sample());

        assertEquals(EnumSet.of(TableChangeKind.INSERTED), event.kinds("BOOKINGS"));
        assertEquals(EnumSet.of(TableChangeKind.UPDATED, TableChangeKind.DELETED), event.kinds("items"));
    }

    @Test
    void kindsIsEmptyForATableTheEventDoesNotTouch() {
        TablesChanged event = new TablesChanged("main", sample());

        assertTrue(event.kinds("other").isEmpty());
    }

    @Test
    void touchesIgnoresCase() {
        TablesChanged event = new TablesChanged("main", sample());

        assertTrue(event.touches("BOOKINGS"));
        assertTrue(event.touches("bookings"));
        assertFalse(event.touches("other"));
    }

    @Test
    void touchesAnyIsTrueWhenOneTableMatches() {
        TablesChanged event = new TablesChanged("main", sample());

        assertTrue(event.touchesAny(Arrays.asList("other", "ITEMS")));
        assertFalse(event.touchesAny(Arrays.asList("other", "more")));
        assertFalse(event.touchesAny(Collections.<String>emptyList()));
    }

    @Test
    void theEventDoesNotChangeWhenTheCallersMapOrSetsChangeLater() {
        Map<String, Set<TableChangeKind>> map = sample();
        TablesChanged event = new TablesChanged("main", map);

        map.get("bookings").add(TableChangeKind.DELETED);
        map.put("late", EnumSet.of(TableChangeKind.INSERTED));

        assertEquals(EnumSet.of(TableChangeKind.INSERTED), event.kinds("bookings"));
        assertFalse(event.touches("late"));
        assertEquals(2, event.tables().size());
    }

    @Test
    void nullArgumentsAreRefused() {
        assertThrows(NullPointerException.class, () -> new TablesChanged(null, sample()));
        assertThrows(NullPointerException.class, () -> new TablesChanged("main", null));
        Map<String, Set<TableChangeKind>> nullKinds = new LinkedHashMap<>();
        nullKinds.put("bookings", null);
        assertThrows(NullPointerException.class, () -> new TablesChanged("main", nullKinds));
        TablesChanged event = new TablesChanged("main", sample());
        assertThrows(NullPointerException.class, () -> event.kinds(null));
        assertThrows(NullPointerException.class, () -> event.touches(null));
        assertThrows(NullPointerException.class, () -> event.touchesAny(null));
    }

    @Test
    void aBlankTableNameIsRefusedWithTheInvalidTableNameCode() {
        Map<String, Set<TableChangeKind>> map = new LinkedHashMap<>();
        map.put("  ", EnumSet.of(TableChangeKind.INSERTED));

        assertEquals(DiwanDatabaseErrorCode.INVALID_TABLE_NAME,
                assertThrows(DiwanDatabaseException.class, () -> new TablesChanged("main", map)).errorCode());
    }

    @Test
    void toStringListsTheConnectionAndEveryTableWithItsKinds() {
        TablesChanged event = new TablesChanged("main", sample());

        assertEquals("TablesChanged{connection=main, tables={bookings=[INSERTED], "
                + "items=[UPDATED, DELETED]}}", event.toString());
    }
}
