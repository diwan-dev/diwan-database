// --- about start ---
// desc: Tests exact where clauses on a moment in the local hour that occurs twice.
// outline: ModelRepeatedHourTest
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.aristonis.diwan.database.eloquent.ErrorAsserts.assertCode;
import static org.aristonis.diwan.database.eloquent.FakeDb.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;
import org.aristonis.diwan.database.eloquent.exception.EloquentErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** In Berlin, 2026-10-25 02:30 occurs at 00:30Z and again at 01:30Z. */
class ModelRepeatedHourTest {

    private static final Instant EARLIER = Instant.parse("2026-10-25T00:30:00Z");
    private static final Instant LATER = Instant.parse("2026-10-25T01:30:00Z");

    /** A model whose stored text has no offset. */
    static class WallEvent extends Model {
        static final ModelQuery<WallEvent> QUERY = ModelQuery.of(WallEvent.class, WallEvent::new);

        @Override
        protected String table() {
            return "events";
        }

        @Override
        protected List<String> guarded() {
            return Collections.emptyList();
        }

        @Override
        protected ZoneId timeZone() {
            return ZoneId.of("Europe/Berlin");
        }
    }

    /** The same table, with the offset in the stored text. */
    static final class OffsetEvent extends WallEvent {
        static final ModelQuery<OffsetEvent> QUERY = ModelQuery.of(OffsetEvent.class, OffsetEvent::new);

        @Override
        protected String dateFormat() {
            return "yyyy-MM-dd HH:mm:ssxxx";
        }
    }

    private SqliteModelDb database;

    @BeforeEach
    void open() throws SQLException {
        database = SqliteModelDb.open();
        database.sql("create table events (id integer primary key autoincrement, name text,"
                + " created_at text, updated_at text)");
    }

    @AfterEach
    void close() throws Exception {
        database.close();
    }

    private void store(ModelQuery<? extends WallEvent> events, String name, Instant moment) {
        WallEvent event = events.on(database.db).newModel();
        event.fill(row("name", name));
        event.setAttribute("created_at", event.fromDateTime(moment));
        event.save();
    }

    @Test
    void anOffsetFormatMatchesEachOfTheTwoMoments() {
        store(OffsetEvent.QUERY, "first", EARLIER);
        store(OffsetEvent.QUERY, "second", LATER);
        ModelQuery<OffsetEvent> events = OffsetEvent.QUERY.on(database.db);

        assertEquals(List.of("first"), events.query().where("created_at", EARLIER).pluck("name"));
        assertEquals(List.of("second"), events.query().where("created_at", LATER).pluck("name"));
        assertEquals(List.of("second"), events.query().whereIn("created_at", List.of(LATER)).pluck("name"));
        assertEquals(2, events.query().whereIn("created_at", List.of(EARLIER, LATER)).get().size());
    }

    @Test
    void aFormatWithoutOffsetRefusesTheSecondOccurrenceAndSaysWhy() {
        ModelQuery<WallEvent> events = WallEvent.QUERY.on(database.db);

        DiwanDatabaseException failure = assertCode(EloquentErrorCode.DATE_VALUE_NOT_STORABLE,
                () -> events.query().where("created_at", LATER));

        assertTrue(failure.getMessage().contains("occurs twice"), failure.getMessage());
        assertFalse(failure.getMessage().contains("finer"), failure.getMessage());
        assertFalse(failure.getMessage().contains("02:30"), failure.getMessage());
        assertCode(EloquentErrorCode.DATE_VALUE_NOT_STORABLE,
                () -> events.query().whereIn("created_at", List.of(LATER)));
    }

    @Test
    void aFormatWithoutOffsetStillMatchesTheFirstOccurrence() {
        store(WallEvent.QUERY, "first", EARLIER);

        assertEquals(List.of("first"),
                WallEvent.QUERY.on(database.db).query().where("created_at", EARLIER).pluck("name"));
    }

    @Test
    void aFractionInTheRepeatedHourIsStillReportedAsTooFine() {
        ModelQuery<WallEvent> events = WallEvent.QUERY.on(database.db);

        DiwanDatabaseException failure = assertCode(EloquentErrorCode.DATE_VALUE_NOT_STORABLE,
                () -> events.query().where("created_at", LATER.plusMillis(500)));

        assertTrue(failure.getMessage().contains("finer"), failure.getMessage());
    }
}
