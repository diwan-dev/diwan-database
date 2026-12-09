// --- about start ---
// desc: Tests that a model reads and writes wall-time text in its own zone, with casts and DST.
// outline: ModelTimeZoneTest
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.aristonis.diwan.database.eloquent.ErrorAsserts.assertCode;
import static org.aristonis.diwan.database.eloquent.FakeDb.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.ConnectionBuilder;
import org.aristonis.diwan.database.eloquent.SQLiteModelTest.SingleConnection;
import org.aristonis.diwan.database.eloquent.casts.Cast;
import org.aristonis.diwan.database.eloquent.casts.Casts;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.query.QueryFactory;
import org.aristonis.diwan.database.sqlite.SQLiteQuery;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A model turns moments into wall-time text, and back, in the zone of its hook, connection or UTC. */
class ModelTimeZoneTest {

    private static final ZoneId DUBAI = ZoneId.of("Asia/Dubai");
    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");
    private static final Instant NOW = Instant.parse("2026-12-09T10:30:00Z");
    private static final ModelClock CLOCK = ModelClock.fixed(NOW);

    /** A model with timestamps and a datetime, a date, a timestamp and a custom-format datetime column. */
    static class Stamp extends Model {
        static final ModelQuery<Stamp> QUERY = ModelQuery.of(Stamp.class, Stamp::new);

        @Override
        protected String table() {
            return "stamps";
        }

        @Override
        protected java.util.List<String> guarded() {
            return Collections.emptyList();
        }

        @Override
        protected Map<String, Cast<?>> casts() {
            Map<String, Cast<?>> casts = new LinkedHashMap<>();
            casts.put("at", Casts.of("datetime"));
            casts.put("d", Casts.of("date"));
            casts.put("ts", Casts.of("timestamp"));
            casts.put("fmt", Casts.of("datetime:yyyy/MM/dd HH:mm"));
            return casts;
        }
    }

    /** A stamp that pins UTC whatever its connection says. */
    static final class UtcStamp extends Stamp {
        static final ModelQuery<UtcStamp> QUERY = ModelQuery.of(UtcStamp.class, UtcStamp::new);

        @Override
        protected ZoneId timeZone() {
            return ZoneOffset.UTC;
        }
    }

    /** A stamp that pins Tokyo whatever its connection says. */
    static final class TokyoStamp extends Stamp {
        static final ModelQuery<TokyoStamp> QUERY = ModelQuery.of(TokyoStamp.class, TokyoStamp::new);

        @Override
        protected ZoneId timeZone() {
            return ZoneId.of("Asia/Tokyo");
        }
    }

    /** A soft-deleting stamp. */
    static final class TrashStamp extends Stamp {
        static final ModelQuery<TrashStamp> QUERY = ModelQuery.of(TrashStamp.class, TrashStamp::new);

        @Override
        protected boolean softDeletes() {
            return true;
        }
    }

    /** A stamp on a connection name no resolver knows. */
    static final class GhostStamp extends Stamp {
        @Override
        protected String connectionName() {
            return "ghost";
        }
    }

    /** A stamp whose zone hook answers nothing. */
    static final class NullZoneStamp extends Stamp {
        @Override
        protected ZoneId timeZone() {
            return null;
        }
    }

    /** A model with plain columns only, on a connection name no resolver knows. */
    static final class PlainGhost extends Model {
        @Override
        protected String table() {
            return "plain";
        }

        @Override
        protected java.util.List<String> guarded() {
            return Collections.emptyList();
        }

        @Override
        protected String connectionName() {
            return "ghost";
        }
    }

    private java.sql.Connection jdbc;
    private Connection connection;
    private QueryFactory db;

    @BeforeEach
    void clearDefault() {
        ConnectionResolver.resetDefault();
    }

    @AfterEach
    void close() throws SQLException {
        ConnectionResolver.resetDefault();
        if (jdbc != null) {
            jdbc.close();
        }
    }

    private void open(ZoneId zone) throws SQLException {
        jdbc = DriverManager.getConnection("jdbc:sqlite::memory:");
        ConnectionBuilder builder = Connection.builder().name("sqlite").connectionProvider(new SingleConnection(jdbc));
        if (zone != null) {
            builder.timeZone(zone);
        }
        connection = builder.build();
        db = SQLiteQuery.of(connection);
        try (Statement statement = jdbc.createStatement()) {
            statement.execute("create table stamps (id integer primary key autoincrement, name text, "
                    + "created_at text, updated_at text, deleted_at text, at text, d text, ts text, fmt text)");
        }
    }

    private void insertRaw(String column, String value) throws SQLException {
        try (Statement statement = jdbc.createStatement()) {
            statement.execute("insert into stamps (id, " + column + ") values (1, '" + value + "')");
        }
    }

    private Object raw(String column, Object id) {
        return connection.select("select " + column + " as v from stamps where id = " + id,
                Collections.emptyList()).get(0).get("v");
    }

    @Test
    void noZoneAnywhereKeepsUtcTimestamps() throws SQLException {
        open(null);

        Stamp created = Stamp.QUERY.on(db).withClock(CLOCK).create(row("name", "a"));

        assertEquals("2026-12-09 10:30:00", raw("created_at", created.getKey()));
        assertEquals("2026-12-09 10:30:00", raw("updated_at", created.getKey()));
        assertEquals(ZoneOffset.UTC, created.getTimeZone());
    }

    @Test
    void connectionZoneWritesTimestampsAsWallText() throws SQLException {
        open(DUBAI);

        Stamp created = Stamp.QUERY.on(db).withClock(CLOCK).create(row("name", "a"));
        Stamp found = Stamp.QUERY.on(db).findOrFail(created.getKey());

        assertEquals("2026-12-09 14:30:00", raw("created_at", created.getKey()));
        assertEquals("2026-12-09 14:30:00", raw("updated_at", created.getKey()));
        assertEquals(NOW, found.getInstant("created_at"));
        assertEquals(DUBAI, found.getTimeZone());
    }

    @Test
    void rawWallTextReadsAsAMomentInTheConnectionZone() throws SQLException {
        open(DUBAI);
        try (Statement statement = jdbc.createStatement()) {
            statement.execute("insert into stamps (id, created_at, at) "
                    + "values (1, '2026-12-09 14:30:00', '2026-12-09 14:30:00')");
        }

        Stamp found = Stamp.QUERY.on(db).findOrFail(1);

        assertEquals(NOW, found.getInstant("created_at"));
        assertEquals(NOW, found.getAttribute("at"));
    }

    @Test
    void hookZoneBeatsTheConnectionZone() throws SQLException {
        open(DUBAI);

        UtcStamp created = UtcStamp.QUERY.on(db).withClock(CLOCK).create(row("name", "a"));

        assertEquals("2026-12-09 10:30:00", raw("created_at", created.getKey()));
        assertEquals(ZoneOffset.UTC, created.getTimeZone());
    }

    @Test
    void hookZoneAppliesOnAConnectionWithoutZone() throws SQLException {
        open(null);

        TokyoStamp created = TokyoStamp.QUERY.on(db).withClock(CLOCK).create(row("name", "a"));

        assertEquals("2026-12-09 19:30:00", raw("created_at", created.getKey()));
        assertEquals(ZoneId.of("Asia/Tokyo"), created.getTimeZone());
    }

    @Test
    void datetimeCastStoresWallTextAndReadsTheSameMoment() throws SQLException {
        open(DUBAI);

        Stamp created = Stamp.QUERY.on(db).withClock(CLOCK).create(row("at", NOW));
        Stamp found = Stamp.QUERY.on(db).findOrFail(created.getKey());

        assertEquals("2026-12-09 14:30:00", raw("at", created.getKey()));
        assertEquals(NOW, found.getAttribute("at"));
    }

    @Test
    void datetimeCastWithFormatStoresTheDateFormatAndSerializesTheFormatInUtc() throws SQLException {
        open(DUBAI);

        Stamp created = Stamp.QUERY.on(db).withClock(CLOCK).create(row("fmt", NOW));

        assertEquals("2026-12-09 14:30:00", raw("fmt", created.getKey()));
        assertEquals("2026/12/09 10:30", created.toMap().get("fmt"));
    }

    @Test
    void timestampCastStoresWallTextAndReadsEpochSeconds() throws SQLException {
        open(DUBAI);

        Stamp created = Stamp.QUERY.on(db).withClock(CLOCK).create(row("ts", NOW));
        Stamp found = Stamp.QUERY.on(db).findOrFail(created.getKey());

        assertEquals(NOW.getEpochSecond(), found.getAttribute("ts"));
        assertEquals("2026-12-09 14:30:00", raw("ts", created.getKey()));
    }

    @Test
    void dateCastTakesTheDateInTheZone() throws SQLException {
        open(DUBAI);
        Instant lateEvening = Instant.parse("2026-12-09T21:30:00Z");

        Stamp created = Stamp.QUERY.on(db).withClock(CLOCK).create(row("d", lateEvening));

        assertEquals("2026-12-10", raw("d", created.getKey()));
    }

    @Test
    void dateCastReadsWallTextAsADateInTheZone() throws SQLException {
        open(DUBAI);
        insertRaw("d", "2026-12-10 01:00:00");

        Stamp found = Stamp.QUERY.on(db).findOrFail(1);

        assertEquals(LocalDate.of(2026, 12, 10), found.getAttribute("d"));
    }

    @Test
    void localDateTimeIsReadAsWallTimeInTheZone() throws SQLException {
        open(DUBAI);
        Stamp stamp = Stamp.QUERY.on(db).newModel();

        stamp.setAttribute("at", LocalDateTime.of(2026, 12, 9, 14, 30));

        assertEquals(NOW, stamp.getAttribute("at"));
    }

    @Test
    void sameMomentInAnotherFormIsNotDirty() throws SQLException {
        open(DUBAI);
        insertRaw("at", "2026-12-09 14:30:00");
        Stamp found = Stamp.QUERY.on(db).findOrFail(1);

        found.setAttribute("at", Instant.parse("2026-12-09T10:30:00Z"));
        assertFalse(found.isDirty("at"));
        found.setAttribute("at", OffsetDateTime.of(2026, 12, 9, 14, 30, 0, 0, ZoneOffset.ofHours(4)));
        assertFalse(found.isDirty("at"));
    }

    @Test
    void differentMomentIsDirty() throws SQLException {
        open(DUBAI);
        insertRaw("at", "2026-12-09 14:30:00");
        Stamp found = Stamp.QUERY.on(db).findOrFail(1);

        found.setAttribute("at", Instant.parse("2026-12-09T14:30:00Z"));

        assertTrue(found.isDirty("at"));
    }

    @Test
    void overlapStoresTheSameWallTextForBothMoments() throws SQLException {
        open(BERLIN);
        Stamp first = Stamp.QUERY.on(db).newModel();
        Stamp second = Stamp.QUERY.on(db).newModel();

        first.setAttribute("at", Instant.parse("2026-10-25T00:30:00Z"));
        second.setAttribute("at", Instant.parse("2026-10-25T01:30:00Z"));

        assertEquals("2026-10-25 02:30:00", first.getAttributes().get("at"));
        assertEquals("2026-10-25 02:30:00", second.getAttributes().get("at"));
    }

    @Test
    void overlapWallTextReadsAsTheEarlierOffset() throws SQLException {
        open(BERLIN);
        insertRaw("at", "2026-10-25 02:30:00");

        Stamp found = Stamp.QUERY.on(db).findOrFail(1);

        assertEquals(Instant.parse("2026-10-25T00:30:00Z"), found.getAttribute("at"));
    }

    @Test
    void gapWallTextMovesForwardOneHour() throws SQLException {
        open(BERLIN);
        insertRaw("at", "2026-03-29 02:30:00");

        Stamp found = Stamp.QUERY.on(db).findOrFail(1);

        assertEquals(Instant.parse("2026-03-29T01:30:00Z"), found.getAttribute("at"));
    }

    @Test
    void modelWithoutAnyConnectionUsesUtc() {
        Stamp stamp = new Stamp();

        stamp.setAttribute("at", NOW);

        assertEquals(ZoneOffset.UTC, stamp.getTimeZone());
        assertEquals("2026-12-09 10:30:00", stamp.getAttributes().get("at"));
    }

    @Test
    void unknownConnectionNameFailsWhenAZoneIsNeeded() {
        ConnectionResolver.Installation installed = ConnectionResolver.setDefault(new ConnectionResolver());
        try {
            Stamp stamp = new GhostStamp();

            assertCode(DiwanDatabaseErrorCode.UNKNOWN_CONNECTION, () -> stamp.fromDateTime(NOW));
        } finally {
            installed.close();
        }
    }

    @Test
    void softDeleteWritesDeletedAtAsWallText() throws SQLException {
        open(DUBAI);
        TrashStamp created = TrashStamp.QUERY.on(db).withClock(CLOCK).create(row("name", "a"));

        created.delete();

        assertTrue(created.trashed());
        assertEquals("2026-12-09 14:30:00", raw("deleted_at", created.getKey()));
    }

    @Test
    void aNullZoneHookFailsFast() {
        assertThrows(NullPointerException.class, () -> new NullZoneStamp().getTimeZone());
    }

    @Test
    void aDateOnADayWithoutMidnightStoresTheFirstValidMoment() throws SQLException {
        ZoneId zone = ZoneId.of("America/Santiago");
        LocalDate day = gapDayStartingAtMidnight(zone);
        assertTrue(zone.getRules().getValidOffsets(day.atStartOfDay()).isEmpty());
        open(zone);
        Stamp stamp = Stamp.QUERY.on(db).newModel();

        stamp.setAttribute("at", day);

        assertEquals(day.atStartOfDay(zone).toInstant(), stamp.getAttribute("at"));
    }

    private static LocalDate gapDayStartingAtMidnight(ZoneId zone) {
        return zone.getRules().getTransitions().stream()
                .filter(t -> t.isGap() && t.getDateTimeBefore().toLocalTime().equals(java.time.LocalTime.MIDNIGHT))
                .filter(t -> t.getDateTimeBefore().getYear() >= 2000)
                .map(t -> t.getDateTimeBefore().toLocalDate())
                .findFirst().orElseThrow();
    }

    @Test
    void aModelWithoutDateAttributesNeedsNoZone() {
        ConnectionResolver.Installation installed = ConnectionResolver.setDefault(new ConnectionResolver());
        try {
            PlainGhost model = new PlainGhost();
            model.setAttribute("name", "a");
            model.syncOriginal();

            model.setAttribute("name", "a");

            assertEquals("a", model.toMap().get("name"));
            assertFalse(model.isDirty());
        } finally {
            installed.close();
        }
    }
}
