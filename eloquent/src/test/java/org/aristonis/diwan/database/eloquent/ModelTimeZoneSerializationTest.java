// --- about start ---
// desc: Tests that a model on a zoned connection reads stored wall time in that zone and
// serializes it as UTC, and compares moments in where clauses as the same moment.
// outline: ZonedEvent, storedWallTextSerializesAsUtcIsoForTimestampAndDatetimeCast,
// instantInWhereComparesAsTheSameMomentAsTheDubaiWallText
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.eloquent.casts.Cast;
import org.aristonis.diwan.database.eloquent.casts.Casts;
import org.aristonis.diwan.database.sqlite.SQLiteQuery;
import org.aristonis.diwan.database.sqlite.SQLiteSchema;
import org.junit.jupiter.api.Test;

/** Serialization and where-clause behaviour of a model whose connection has a time zone. */
class ModelTimeZoneSerializationTest {

    private static final ZoneId DUBAI = ZoneId.of("Asia/Dubai");
    private static final String WALL = "2026-12-09 14:30:00";
    private static final String UTC_ISO = "2026-12-09T10:30:00.000000Z";

    /** A model with a datetime cast next to the default timestamps. */
    static final class ZonedEvent extends Model {
        static final ModelQuery<ZonedEvent> QUERY = ModelQuery.of(ZonedEvent.class, ZonedEvent::new);

        @Override
        protected Map<String, Cast<?>> casts() {
            Map<String, Cast<?>> casts = new LinkedHashMap<>();
            casts.put("seen_at", Casts.datetime());
            return casts;
        }
    }

    /** Runs the body against an in-memory SQLite connection that carries the Dubai zone. */
    private interface Body {
        void run(Connection connection, ModelQuery<ZonedEvent> events);
    }

    private static void withDubaiEvents(Body body) {
        try (java.sql.Connection jdbc = DriverManager.getConnection("jdbc:sqlite::memory:")) {
            Connection connection = Connection.builder().name("sqlite").timeZone(DUBAI)
                    .connectionProvider(new SQLiteModelTest.SingleConnection(jdbc)).build();
            SQLiteSchema.of(connection).create("zoned_events", t -> {
                t.id();
                t.string("seen_at").nullable();
                t.string("created_at").nullable();
                t.string("updated_at").nullable();
            });
            body.run(connection, ZonedEvent.QUERY.on(SQLiteQuery.of(connection)));
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ZonedEvent insertWall(Connection connection, ModelQuery<ZonedEvent> events) {
        connection.statement("insert into zoned_events (id, seen_at, created_at, updated_at)"
                + " values (1, ?, ?, ?)", WALL, WALL, WALL);
        return events.findOrFail(1);
    }

    @Test
    void storedWallTextSerializesAsUtcIsoForTimestampAndDatetimeCast() {
        withDubaiEvents((connection, events) -> {
            ZonedEvent event = insertWall(connection, events);

            assertEquals(UTC_ISO, event.toMap().get("created_at"));
            assertEquals(UTC_ISO, event.toMap().get("seen_at"));
            assertTrue(event.toJson().contains("\"created_at\":\"" + UTC_ISO + "\""), event.toJson());
            assertTrue(event.toJson().contains("\"seen_at\":\"" + UTC_ISO + "\""), event.toJson());
        });
    }

    @Test
    void rawLocalDateTimeSerializesAsTheUtcMoment() {
        withDubaiEvents((connection, events) -> {
            ZonedEvent event = insertWall(connection, events);
            Map<String, Object> raw = new LinkedHashMap<>(event.getAttributes());
            raw.put("created_at", LocalDateTime.of(2026, 12, 9, 14, 30));
            event.setRawAttributes(raw);

            assertEquals(UTC_ISO, event.toMap().get("created_at"));
        });
    }

    @Test
    void rawInstantSerializesUnchanged() {
        withDubaiEvents((connection, events) -> {
            ZonedEvent event = insertWall(connection, events);
            Map<String, Object> raw = new LinkedHashMap<>(event.getAttributes());
            raw.put("created_at", Instant.parse("2026-12-09T10:30:00Z"));
            event.setRawAttributes(raw);

            assertEquals(UTC_ISO, event.toMap().get("created_at"));
        });
    }

    // The row's wall text 14:30:00 in Dubai is 10:30:00Z, so an Instant compares as that moment.
    @Test
    void instantInWhereComparesAsTheSameMomentAsTheDubaiWallText() {
        withDubaiEvents((connection, events) -> {
            ZonedEvent event = insertWall(connection, events);

            List<ZonedEvent> later = events.where("created_at", ">=", Instant.parse("2026-12-09T12:00:00Z")).get();
            List<ZonedEvent> earlier = events.where("created_at", ">=", Instant.parse("2026-12-09T10:00:00Z")).get();

            assertEquals(0, later.size());
            assertEquals(1, earlier.size());
            assertEquals(event.getKey(), earlier.get(0).getKey());
        });
    }

    @Test
    void storedFormOfALaterMomentMatchesNothingAndAnEarlierOneMatches() {
        withDubaiEvents((connection, events) -> {
            ZonedEvent event = insertWall(connection, events);

            Object later = event.fromDateTime(Instant.parse("2026-12-09T12:00:00Z"));
            Object earlier = event.fromDateTime(Instant.parse("2026-12-09T10:00:00Z"));

            assertEquals(0, events.where("created_at", ">=", later).get().size());
            assertEquals(1, events.where("created_at", ">=", earlier).get().size());
        });
    }
}
