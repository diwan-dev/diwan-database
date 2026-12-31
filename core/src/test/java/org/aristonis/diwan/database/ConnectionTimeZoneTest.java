// --- about start ---
// desc: Tests that a connection built with a time zone reports it, also through transaction,
//   pretend, write-side and session views.
// --- about end ---
package org.aristonis.diwan.database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.ZoneId;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class ConnectionTimeZoneTest {

    private static final ZoneId DUBAI = ZoneId.of("Asia/Dubai");

    private static Connection withZone() {
        return Connection.builder().name("main").driver(new FakeDriver()).timeZone(DUBAI).build();
    }

    @Test
    void reportsTheZoneItWasBuiltWith() {
        Connection db = withZone();

        assertEquals(Optional.of(DUBAI), db.getTimeZone());
    }

    @Test
    void reportsNoZoneWhenNoneWasSet() {
        Connection db = Connection.builder().name("main").driver(new FakeDriver()).build();

        assertEquals(Optional.empty(), db.getTimeZone());
    }

    @Test
    void refusesANullZoneNamingTheArgument() {
        ConnectionBuilder builder = Connection.builder();

        NullPointerException refused = assertThrows(NullPointerException.class, () -> builder.timeZone(null));

        assertEquals("zone", refused.getMessage());
    }

    @Test
    void aTransactionScopeSeesTheSameZone() {
        Connection db = withZone();

        try (TransactionScope scope = db.beginTransaction()) {
            assertEquals(Optional.of(DUBAI), scope.getTimeZone());
            scope.commit();
        }
    }

    @Test
    void aTransactionCallbackConnectionSeesTheSameZone() {
        Connection db = withZone();

        Optional<ZoneId> seen = db.transaction(tx -> tx.getTimeZone());

        assertEquals(Optional.of(DUBAI), seen);
    }

    @Test
    void aPretendCallbackConnectionSeesTheSameZone() {
        Connection db = withZone();
        AtomicReference<Optional<ZoneId>> seen = new AtomicReference<>();

        db.pretend(p -> seen.set(p.getTimeZone()));

        assertEquals(Optional.of(DUBAI), seen.get());
    }

    @Test
    void theWriteSideSeesTheSameZone() {
        Connection db = withZone();

        assertEquals(Optional.of(DUBAI), db.writeSide().getTimeZone());
    }

    @Test
    void aSessionConnectionSeesTheSameZone() {
        Connection db = withZone();

        Optional<ZoneId> seen = db.session(session -> session.getTimeZone());

        assertTrue(seen.isPresent());
        assertEquals(DUBAI, seen.get());
    }
}
