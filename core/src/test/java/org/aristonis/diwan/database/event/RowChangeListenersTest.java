// --- about start ---
// desc: Tests the registration, skip lists and off switch of row hooks, and which hooks run.
// outline: RowChangeListenersTest
// --- about end ---
package org.aristonis.diwan.database.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.Test;

class RowChangeListenersTest {

    private final ConnectionEvents events = new ConnectionEvents(5, Collections.<ConnectionListener>emptyList());
    private final List<String> seen = new ArrayList<>();

    private RowChangeListener recording(String name) {
        return (tx, change) -> seen.add(name + ":" + change.table());
    }

    private void fire(String table) {
        events.fireRowsChanged(null, new RowsChanged("main", table, RowChangeKind.INSERTED,
                Collections.<Map<String, Object>>emptyList(), Collections.<String>emptyList(), false));
    }

    @Test
    void runsHooksInRegistrationOrder() {
        events.onRowsChanged(recording("first"));
        events.onRowsChanged(recording("second"));

        fire("orders");

        assertEquals(Arrays.asList("first:orders", "second:orders"), seen);
    }

    @Test
    void skipsTheListedTablesIgnoringCase() {
        events.onRowsChangedExcept(Arrays.asList("Audit"), recording("hook"));

        fire("AUDIT");
        fire("orders");

        assertEquals(Collections.singletonList("hook:orders"), seen);
        assertFalse(events.watchesRows("audit"));
    }

    @Test
    void comparesTheWholeTableText() {
        events.onRowsChangedExcept(Arrays.asList("orders", "public.users"), recording("hook"));

        fire("public.orders");
        fire("users");

        assertEquals(Arrays.asList("hook:public.orders", "hook:users"), seen);
    }

    @Test
    void eachHookFollowsItsOwnSkipList() {
        events.onRowsChangedExcept(Arrays.asList("orders"), recording("a"));
        events.onRowsChangedExcept(Arrays.asList("users"), recording("b"));

        fire("orders");
        fire("users");

        assertEquals(Arrays.asList("b:orders", "a:users"), seen);
    }

    @Test
    void anEmptySkipListSkipsNothingAndTheListIsCopied() {
        List<String> skipped = new ArrayList<>();
        events.onRowsChangedExcept(skipped, recording("hook"));
        skipped.add("orders");

        fire("orders");

        assertEquals(Collections.singletonList("hook:orders"), seen);
    }

    @Test
    void refusesABlankSkippedName() {
        DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                () -> events.onRowsChangedExcept(Arrays.asList(" "), recording("hook")));

        assertEquals(DiwanDatabaseErrorCode.INVALID_TABLE_NAME, error.errorCode());
        assertFalse(events.hasRowHooks());
    }

    @Test
    void refusesNulls() {
        assertThrows(NullPointerException.class, () -> events.onRowsChanged(null));
        assertThrows(NullPointerException.class, () -> events.onRowsChangedExcept(null, recording("hook")));
        assertThrows(NullPointerException.class,
                () -> events.onRowsChangedExcept(Arrays.asList((String) null), recording("hook")));
    }

    @Test
    void removingTheRegistrationRemovesTheHook() {
        Registration registration = events.onRowsChanged(recording("hook"));

        registration.remove();
        registration.remove();
        fire("orders");

        assertTrue(seen.isEmpty());
        assertFalse(events.watchesRows("orders"));
    }

    @Test
    void aRowHookDoesNotMakeTheEventsActive() {
        events.onRowsChanged(recording("hook"));

        assertFalse(events.isActive());
        assertFalse(events.hasListeners());
    }

    @Test
    void theFirstFailureIsThrownAsItIsAndLaterHooksDoNotRun() {
        IllegalStateException failure = new IllegalStateException("no");
        events.onRowsChanged((tx, change) -> {
            throw failure;
        });
        events.onRowsChanged(recording("later"));

        IllegalStateException thrown = assertThrows(IllegalStateException.class, () -> fire("orders"));

        assertSame(failure, thrown);
        assertTrue(seen.isEmpty());
        assertTrue(events.watchesRows("orders"));
    }

    @Test
    void nothingIsWatchedWhileARowHookRuns() {
        AtomicBoolean isWatchedInside = new AtomicBoolean(true);
        events.onRowsChanged((tx, change) -> {
            seen.add(change.table());
            isWatchedInside.set(events.watchesRows("audit"));
            fire("audit");
        });

        fire("orders");

        assertEquals(Collections.singletonList("orders"), seen);
        assertFalse(isWatchedInside.get());
        assertTrue(events.watchesRows("audit"));
    }

    @Test
    void theOffSwitchNestsAndReturnsTheResult() {
        events.onRowsChanged(recording("hook"));

        String result = events.withoutRowChanges(() -> {
            events.withoutRowChanges(() -> fire("inner"));
            fire("outer");
            return "done";
        });
        fire("after");

        assertEquals("done", result);
        assertEquals(Collections.singletonList("hook:after"), seen);
    }

    @Test
    void theOffSwitchIsRestoredAfterAFailure() {
        events.onRowsChanged(recording("hook"));

        assertThrows(IllegalStateException.class, () -> events.withoutRowChanges((Runnable) () -> {
            throw new IllegalStateException("no");
        }));

        assertTrue(events.watchesRows("orders"));
    }

    @Test
    void theOffSwitchDoesNotReachAnotherThread() throws InterruptedException {
        events.onRowsChanged(recording("hook"));
        AtomicBoolean isWatchedElsewhere = new AtomicBoolean();
        Thread other = new Thread(() -> isWatchedElsewhere.set(events.watchesRows("orders")));

        events.withoutRowChanges(() -> other.start());
        other.join();

        assertTrue(isWatchedElsewhere.get());
    }
}
