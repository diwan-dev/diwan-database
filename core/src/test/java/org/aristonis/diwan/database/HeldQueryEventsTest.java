// --- about start ---
// desc: Tests that query events held back during a piece of work are sent after it, in order.
// outline: HeldQueryEventsTest
// --- about end ---
package org.aristonis.diwan.database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.aristonis.diwan.database.exception.ListenerFailedException;
import org.junit.jupiter.api.Test;

class HeldQueryEventsTest {

    private final List<String> heard = new ArrayList<>();
    private final Connection db = Connection.builder().name("main").driver(new FakeDriver()).build();

    private void listen() {
        db.events().listen(query -> heard.add(query.sql()));
    }

    private void failOnEveryQuery() {
        db.events().listen(query -> {
            throw new IllegalStateException("listener");
        });
    }

    @Test
    void sendsTheEventsAfterTheWorkInOrderAndCallsNest() {
        listen();

        String result = db.events().holdQueryEvents(() -> {
            db.statement("first");
            db.events().holdQueryEvents(() -> db.statement("second"));
            db.statement("third");
            assertTrue(heard.isEmpty());
            return "done";
        });
        db.statement("fourth");

        assertEquals("done", result);
        assertEquals(Arrays.asList("first", "second", "third", "fourth"), heard);
    }

    @Test
    void aListenerFailureIsThrownAfterEveryEventWasSent() {
        listen();
        failOnEveryQuery();

        assertThrows(ListenerFailedException.class, () -> db.events().holdQueryEvents(() -> {
            db.statement("first");
            db.statement("second");
            return null;
        }));

        assertEquals(Arrays.asList("first", "second"), heard);
    }

    @Test
    void aFailedWorkStillSendsTheEventsAndKeepsItsOwnFailure() {
        listen();
        failOnEveryQuery();
        IllegalStateException failure = new IllegalStateException("work");

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> db.events().holdQueryEvents(() -> {
                    db.statement("first");
                    throw failure;
                }));

        assertSame(failure, thrown);
        assertTrue(thrown.getSuppressed()[0] instanceof ListenerFailedException);
        assertEquals(Arrays.asList("first"), heard);
    }
}
