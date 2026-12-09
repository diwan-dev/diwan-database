// --- about start ---
// desc: Tests that table-change listeners on the connection events receive the events they ask
//   for, can be removed, and have their failures reported after every listener has run.
// outline: TableChangeListenersTest
// --- about end ---
package org.aristonis.diwan.database.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.exception.ListenerFailedException;
import org.junit.jupiter.api.Test;

class TableChangeListenersTest {

    private static ConnectionEvents events(ConnectionListener... listeners) {
        return new ConnectionEvents(5, Arrays.asList(listeners));
    }

    private static TablesChanged change(String... tables) {
        Map<String, Set<TableChangeKind>> map = new LinkedHashMap<>();
        for (String table : tables) {
            map.put(table, EnumSet.of(TableChangeKind.INSERTED));
        }
        return new TablesChanged("main", map);
    }

    @Test
    void onTablesChangedReceivesEveryEvent() {
        ConnectionEvents events = events();
        List<TablesChanged> seen = new ArrayList<>();
        events.onTablesChanged(seen::add);
        TablesChanged first = change("bookings");
        TablesChanged second = change("items");

        events.tablesChanged(first);
        events.tablesChanged(second);

        assertEquals(2, seen.size());
        assertSame(first, seen.get(0));
        assertSame(second, seen.get(1));
    }

    @Test
    void onTablesChangedWithTablesReceivesOnlyEventsTouchingOneOfThemIgnoringCase() {
        ConnectionEvents events = events();
        List<TablesChanged> seen = new ArrayList<>();
        events.onTablesChanged(Arrays.asList("BOOKINGS", "rooms"), seen::add);
        TablesChanged match = change("items", "bookings");

        events.tablesChanged(change("items"));
        events.tablesChanged(match);

        assertEquals(1, seen.size());
        assertSame(match, seen.get(0));
    }

    @Test
    void removingTheRegistrationStopsDeliveryAndRemovingTwiceIsSafe() {
        ConnectionEvents events = events();
        List<TablesChanged> seen = new ArrayList<>();
        Registration registration = events.onTablesChanged(seen::add);

        events.tablesChanged(change("bookings"));
        registration.remove();
        registration.remove();
        events.tablesChanged(change("bookings"));

        assertEquals(1, seen.size());
    }

    @Test
    void removingAFilteredRegistrationStopsDelivery() {
        ConnectionEvents events = events();
        List<TablesChanged> seen = new ArrayList<>();
        Registration registration = events.onTablesChanged(Arrays.asList("bookings"), seen::add);

        registration.remove();
        events.tablesChanged(change("bookings"));

        assertTrue(seen.isEmpty());
    }

    @Test
    void aConnectionListenerThatOverridesTablesChangedReceivesTheEvent() {
        List<TablesChanged> seen = new ArrayList<>();
        ConnectionEvents events = events();
        events.addListener(new ConnectionListener() {
            @Override
            public void tablesChanged(TablesChanged event) {
                seen.add(event);
            }
        });
        TablesChanged event = change("bookings");

        events.tablesChanged(event);

        assertEquals(1, seen.size());
        assertSame(event, seen.get(0));
    }

    @Test
    void whenTwoListenersFailBothRunAndAListenerFailedExceptionIsThrown() {
        IllegalStateException first = new IllegalStateException("first");
        IllegalArgumentException second = new IllegalArgumentException("second");
        List<String> ran = new ArrayList<>();
        ConnectionEvents events = events();
        events.onTablesChanged(e -> {
            ran.add("one");
            throw first;
        });
        events.onTablesChanged(e -> {
            ran.add("two");
            throw second;
        });

        ListenerFailedException thrown = assertThrows(ListenerFailedException.class,
                () -> events.tablesChanged(change("bookings")));

        assertEquals(Arrays.asList("one", "two"), ran);
        assertSame(first, thrown.getCause());
        assertEquals(Arrays.asList(second), Arrays.asList(first.getSuppressed()));
        assertFalse(events.isDispatching());
    }

    @Test
    void theEventsReportDispatchingInsideTheConsumer() {
        ConnectionEvents events = events();
        List<Boolean> dispatching = new ArrayList<>();
        events.onTablesChanged(e -> dispatching.add(events.isDispatching()));

        events.tablesChanged(change("bookings"));

        assertEquals(Collections.singletonList(true), dispatching);
        assertFalse(events.isDispatching());
    }

    @Test
    void nullArgumentsAreRefused() {
        ConnectionEvents events = events();

        assertThrows(NullPointerException.class, () -> events.onTablesChanged(null));
        assertThrows(NullPointerException.class,
                () -> events.onTablesChanged(Arrays.asList("bookings"), null));
        assertThrows(NullPointerException.class, () -> events.onTablesChanged(null, e -> { }));
    }

    @Test
    void anEmptyTableCollectionIsRefusedWithTheInvalidTableNameCode() {
        ConnectionEvents events = events();
        Collection<String> none = Collections.emptyList();

        DiwanDatabaseException thrown = assertThrows(DiwanDatabaseException.class,
                () -> events.onTablesChanged(none, e -> { }));

        assertEquals(DiwanDatabaseErrorCode.INVALID_TABLE_NAME, thrown.errorCode());
        assertTrue(thrown.getMessage().contains("at least one table"));
    }

    @Test
    void aBlankNameInTheCollectionIsRefusedWithTheInvalidTableNameCode() {
        ConnectionEvents events = events();

        assertEquals(DiwanDatabaseErrorCode.INVALID_TABLE_NAME, assertThrows(DiwanDatabaseException.class,
                () -> events.onTablesChanged(Arrays.asList("bookings", " "), e -> { })).errorCode());
    }

    @Test
    void hasListenersBecomesTrueAfterOnTablesChanged() {
        ConnectionEvents events = events();
        assertFalse(events.hasListeners());

        events.onTablesChanged(e -> { });

        assertTrue(events.hasListeners());
    }
}
