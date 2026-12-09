// --- about start ---
// desc: Tests that eager loading matches date-time keys across a moment and wall-time text in a
//   connection time zone.
// outline: EagerTimeZoneKeysTest
// --- about end ---
package org.aristonis.diwan.database.eloquent.relations;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.eloquent.EloquentBuilder;
import org.aristonis.diwan.database.eloquent.Model;
import org.aristonis.diwan.database.eloquent.ModelQuery;
import org.aristonis.diwan.database.eloquent.casts.Cast;
import org.aristonis.diwan.database.eloquent.casts.Casts;
import org.aristonis.diwan.database.jdbc.JdbcConnectionProvider;
import org.aristonis.diwan.database.query.QueryFactory;
import org.aristonis.diwan.database.sqlite.SQLiteQuery;
import org.aristonis.diwan.database.sqlite.SQLiteSchema;
import org.junit.jupiter.api.Test;

/**
 * Eager loading when the key is a date-time stored as wall text in the connection zone: the
 * parent reads it as a moment through a cast, the child holds the raw wall text, and they still
 * match.
 */
class EagerTimeZoneKeysTest {

    private static final ZoneId DUBAI = ZoneId.of("Asia/Dubai");
    private static final String WALL = "2026-12-09 14:30:00";
    private static final Consumer<EloquentBuilder<?>> NONE = q -> {
    };

    /** An event whose key is its start, cast to a moment. */
    static final class Event extends Model {
        static final ModelQuery<Event> QUERY = ModelQuery.of(Event.class, Event::new);

        @Override
        protected String table() {
            return "events";
        }

        @Override
        protected String primaryKey() {
            return "starts_at";
        }

        @Override
        protected boolean incrementing() {
            return false;
        }

        @Override
        protected String keyType() {
            return "string";
        }

        @Override
        protected boolean timestamps() {
            return false;
        }

        @Override
        protected Map<String, Cast<?>> casts() {
            return Collections.<String, Cast<?>>singletonMap("starts_at", Casts.instant());
        }

        @Override
        protected RelationMap<?> relations() {
            return RelationMap.of(Event.class).add("tickets", Event::tickets);
        }

        public HasMany<Ticket> tickets() {
            return hasMany(Ticket.class, "event_start", "starts_at");
        }
    }

    /** A ticket holding the raw wall text of its event's start. */
    static final class Ticket extends Model {
        static final ModelQuery<Ticket> QUERY = ModelQuery.of(Ticket.class, Ticket::new);

        @Override
        protected String table() {
            return "tickets";
        }

        @Override
        protected boolean timestamps() {
            return false;
        }

        @Override
        protected RelationMap<?> relations() {
            return RelationMap.of(Ticket.class).add("event", Ticket::event);
        }

        public BelongsTo<Event> event() {
            return belongsTo(Event.class, "event_start", "starts_at");
        }
    }

    private static final class Single implements JdbcConnectionProvider {
        private final java.sql.Connection connection;

        Single(java.sql.Connection connection) {
            this.connection = connection;
        }

        @Override
        public java.sql.Connection acquire() {
            return connection;
        }

        @Override
        public void release(java.sql.Connection released) {
            // Closed by the test.
        }
    }

    private static Connection connect(java.sql.Connection jdbc) {
        Connection connection = Connection.builder().name("sqlite")
                .connectionProvider(new Single(jdbc)).timeZone(DUBAI).build();
        SQLiteSchema.of(connection).create("events", t -> t.string("starts_at"));
        SQLiteSchema.of(connection).create("tickets", t -> {
            t.string("event_start");
            t.string("seat");
        });
        return connection;
    }

    @Test
    void belongsToMatchesAMomentParentToWallTextChild() throws SQLException {
        try (java.sql.Connection jdbc = DriverManager.getConnection("jdbc:sqlite::memory:")) {
            QueryFactory db = SQLiteQuery.of(connect(jdbc));
            db.table("events").insert(Map.of("starts_at", WALL));
            db.table("tickets").insert(Map.of("event_start", WALL, "seat", "A1"));
            List<Ticket> tickets = Ticket.QUERY.on(db).all();
            Event event = Event.QUERY.on(db).all().get(0);

            assertEquals(Instant.parse("2026-12-09T10:30:00Z"), event.getAttribute("starts_at"));
            new RelationAccessImpl().load(tickets, Collections.singletonMap("event", NONE));

            assertNotNull(tickets.get(0).related("event"));
        }
    }

    @Test
    void hasManyMatchesAMomentParentToWallTextChildren() throws SQLException {
        try (java.sql.Connection jdbc = DriverManager.getConnection("jdbc:sqlite::memory:")) {
            QueryFactory db = SQLiteQuery.of(connect(jdbc));
            db.table("events").insert(Map.of("starts_at", WALL));
            db.table("tickets").insert(Map.of("event_start", WALL, "seat", "A1"));
            db.table("tickets").insert(Map.of("event_start", WALL, "seat", "A2"));
            db.table("tickets").insert(Map.of("event_start", "2026-12-10 09:00:00", "seat", "B1"));
            List<Event> events = Event.QUERY.on(db).all();

            new RelationAccessImpl().load(events, Collections.singletonMap("tickets", NONE));

            List<Ticket> tickets = events.get(0).relatedMany("tickets");
            assertEquals(2, tickets.size());
            assertTrue(tickets.stream().allMatch(t -> WALL.equals(t.getAttribute("event_start"))));
        }
    }
}
