// --- about start ---
// desc: Tests that bulk writes, lookup creators and set timestamp attributes store a moment the
//   way a save stores it.
// outline: ModelBulkWriteMomentsTest
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.aristonis.diwan.database.eloquent.ErrorAsserts.assertCode;
import static org.aristonis.diwan.database.eloquent.FakeDb.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.eloquent.SQLiteModelTest.SingleConnection;
import org.aristonis.diwan.database.eloquent.casts.Cast;
import org.aristonis.diwan.database.eloquent.casts.Casts;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.query.QueryFactory;
import org.aristonis.diwan.database.sqlite.SQLiteQuery;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Update, increment, upsert, the lookup creators and setAttribute store moments as save does. */
class ModelBulkWriteMomentsTest {

    private static final ZoneId DUBAI = ZoneId.of("Asia/Dubai");
    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");
    private static final Instant NOW = Instant.parse("2026-12-09T10:30:00Z");
    private static final String NOW_WALL = "2026-12-09 14:30:00";
    private static final Instant EARLIER = Instant.parse("2026-12-08T06:00:00Z");
    private static final String EARLIER_WALL = "2026-12-08 10:00:00";
    private static final ModelClock CLOCK = ModelClock.fixed(NOW);

    /** A model with plain timestamps and a datetime and a date cast. */
    static class Stamp extends Model {
        static final ModelQuery<Stamp> QUERY = ModelQuery.of(Stamp.class, Stamp::new);

        @Override
        protected String table() {
            return "stamps";
        }

        @Override
        protected List<String> guarded() {
            return Collections.emptyList();
        }

        @Override
        protected Map<String, Cast<?>> casts() {
            Map<String, Cast<?>> casts = new LinkedHashMap<>();
            casts.put("at", Casts.of("datetime"));
            casts.put("d", Casts.of("date"));
            return casts;
        }
    }

    /** A stamp that soft deletes. */
    static final class TrashStamp extends Stamp {
        static final ModelQuery<TrashStamp> QUERY = ModelQuery.of(TrashStamp.class, TrashStamp::new);

        @Override
        protected boolean softDeletes() {
            return true;
        }
    }

    /** A soft-deleting stamp whose deleted_at carries a date cast. */
    static final class DateTrashStamp extends Model {
        static final ModelQuery<DateTrashStamp> QUERY = ModelQuery.of(DateTrashStamp.class, DateTrashStamp::new);

        @Override
        protected String table() {
            return "stamps";
        }

        @Override
        protected List<String> guarded() {
            return Collections.emptyList();
        }

        @Override
        protected boolean softDeletes() {
            return true;
        }

        @Override
        protected Map<String, Cast<?>> casts() {
            Map<String, Cast<?>> casts = new LinkedHashMap<>();
            casts.put("deleted_at", Casts.of("date"));
            return casts;
        }
    }

    /** A model that stores moments as instants. */
    static final class InstantStamp extends Model {
        static final ModelQuery<InstantStamp> QUERY = ModelQuery.of(InstantStamp.class, InstantStamp::new);

        @Override
        protected String table() {
            return "moments";
        }

        @Override
        protected List<String> guarded() {
            return Collections.emptyList();
        }

        @Override
        protected boolean softDeletes() {
            return true;
        }

        @Override
        protected TimestampFormat timestampFormat() {
            return TimestampFormat.INSTANT;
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
        connection = Connection.builder().name("sqlite").timeZone(zone)
                .connectionProvider(new SingleConnection(jdbc)).build();
        db = SQLiteQuery.of(connection);
        try (Statement statement = jdbc.createStatement()) {
            statement.execute("create table stamps (id integer primary key autoincrement, name text unique, "
                    + "created_at text, updated_at text, deleted_at text, at text, d text, hits integer default 0)");
            statement.execute("create table moments (id integer primary key autoincrement, name text, "
                    + "created_at, updated_at, deleted_at)");
        }
    }

    private Object raw(String table, String column, long id) {
        return connection.select("select " + column + " as v from " + table + " where id = " + id,
                Collections.emptyList()).get(0).get("v");
    }

    private Object type(String table, String column, long id) {
        return connection.select("select typeof(" + column + ") as v from " + table + " where id = " + id,
                Collections.emptyList()).get(0).get("v");
    }

    private Object count(String table) {
        return connection.select("select count(*) as v from " + table, Collections.emptyList()).get(0).get("v");
    }

    private Stamp seed(String name) {
        return Stamp.QUERY.on(db).withClock(CLOCK).create(row("name", name));
    }

    // ---- bulk writes ----

    @Test
    void updateStoresAMomentOnATimestampColumnAsDubaiWallText() throws SQLException {
        open(DUBAI);
        Stamp seeded = seed("a");

        Stamp.QUERY.on(db).withClock(CLOCK).query().update(row("created_at", EARLIER));

        assertEquals(EARLIER_WALL, raw("stamps", "created_at", (Long) seeded.getKey()));
        assertEquals("text", type("stamps", "created_at", (Long) seeded.getKey()));
    }

    @Test
    void updatedMomentsOrderByTheirInstant() throws SQLException {
        open(DUBAI);
        Stamp first = seed("a");
        Stamp second = seed("b");

        Stamp.QUERY.on(db).where("id", first.getKey()).update(row("created_at", NOW));
        Stamp.QUERY.on(db).where("id", second.getKey()).update(row("created_at", EARLIER));
        List<Stamp> ordered = Stamp.QUERY.on(db).query().orderBy("created_at").get();

        assertEquals("b", ordered.get(0).getAttribute("name"));
        assertEquals("a", ordered.get(1).getAttribute("name"));
    }

    @Test
    void updateDoesNotChangeTheCallerMap() throws SQLException {
        open(DUBAI);
        seed("a");
        Map<String, Object> values = row("created_at", EARLIER);

        Stamp.QUERY.on(db).query().update(values);

        assertEquals(Map.of("created_at", EARLIER), values);
    }

    @Test
    void updateKeepsAStringAsWritten() throws SQLException {
        open(DUBAI);
        Stamp seeded = seed("a");

        Stamp.QUERY.on(db).query().update(row("created_at", "2020-01-02 03:04:05"));

        assertEquals("2020-01-02 03:04:05", raw("stamps", "created_at", (Long) seeded.getKey()));
    }

    @Test
    void updateStoresADateCastColumnAsAnIsoDate() throws SQLException {
        open(DUBAI);
        Stamp seeded = seed("a");

        Stamp.QUERY.on(db).query().update(row("d", Instant.parse("2026-12-09T21:30:00Z")));

        assertEquals("2026-12-10", raw("stamps", "d", (Long) seeded.getKey()));
    }

    @Test
    void updateRefusesANumberOnADatetimeColumn() throws SQLException {
        open(DUBAI);
        seed("a");

        assertCode(DiwanDatabaseErrorCode.DATE_VALUE_NOT_STORABLE,
                () -> Stamp.QUERY.on(db).query().update(row("at", 1_765_000_000L)));
    }

    @Test
    void incrementWithExtraStoresAMomentAsWallText() throws SQLException {
        open(DUBAI);
        Stamp seeded = seed("a");

        Stamp.QUERY.on(db).query().increment("hits", 2, row("created_at", EARLIER));

        assertEquals(EARLIER_WALL, raw("stamps", "created_at", (Long) seeded.getKey()));
        assertEquals(2, raw("stamps", "hits", (Long) seeded.getKey()));
    }

    @Test
    void decrementWithExtraStoresAMomentAsWallText() throws SQLException {
        open(DUBAI);
        Stamp seeded = seed("a");

        Stamp.QUERY.on(db).query().decrement("hits", 1, row("created_at", EARLIER));

        assertEquals(EARLIER_WALL, raw("stamps", "created_at", (Long) seeded.getKey()));
    }

    @Test
    void upsertStoresMomentsOfBothTheInsertedAndTheUpdatedRow() throws SQLException {
        open(DUBAI);

        Stamp.QUERY.on(db).withClock(CLOCK).query().upsert(
                List.of(row("name", "a", "created_at", EARLIER, "updated_at", EARLIER)), List.of("name"));
        assertEquals(EARLIER_WALL, raw("stamps", "created_at", 1));
        assertEquals("text", type("stamps", "created_at", 1));

        Stamp.QUERY.on(db).withClock(CLOCK).query().upsert(
                List.of(row("name", "a", "updated_at", NOW)), List.of("name"), List.of("updated_at"));
        assertEquals(NOW_WALL, raw("stamps", "updated_at", 1));
    }

    @Test
    void upsertOnAnInstantModelStoresIntegerMicros() throws SQLException {
        open(DUBAI);

        InstantStamp.QUERY.on(db).withClock(CLOCK).query().upsert(
                List.of(row("name", "a", "created_at", EARLIER)), List.of("id"));

        assertEquals("integer", type("moments", "created_at", 1));
        assertEquals(EARLIER.getEpochSecond() * 1_000_000L, raw("moments", "created_at", 1));
    }

    @Test
    void upsertDoesNotChangeTheCallerRows() throws SQLException {
        open(DUBAI);
        Map<String, Object> input = row("name", "a", "created_at", EARLIER);
        List<Map<String, Object>> rows = List.of(input);

        Stamp.QUERY.on(db).query().upsert(rows, List.of("name"));

        assertEquals(Map.of("name", "a", "created_at", EARLIER), input);
    }

    @Test
    void softDeleteOnAnInstantModelStillStoresIntegerMicros() throws SQLException {
        open(DUBAI);
        InstantStamp created = InstantStamp.QUERY.on(db).withClock(CLOCK).create(row("name", "a"));

        InstantStamp.QUERY.on(db).withClock(CLOCK).where("id", created.getKey()).delete();

        assertEquals("integer", type("moments", "deleted_at", (Long) created.getKey()));
    }

    @Test
    void softDeleteWithADateCastOnDeletedAtStillDeletes() throws SQLException {
        open(DUBAI);
        Stamp seeded = seed("a");

        DateTrashStamp.QUERY.on(db).withClock(CLOCK).where("id", seeded.getKey()).delete();

        assertEquals("2026-12-09 14:30:00", raw("stamps", "deleted_at", (Long) seeded.getKey()));
    }

    // ---- lookup creators ----

    @Test
    void firstOrCreateWithANanosInstantFindsTheRowItCreated() throws SQLException {
        open(DUBAI);
        Instant fine = NOW.plusNanos(123_456_789);

        Stamp first = Stamp.QUERY.on(db).withClock(CLOCK).firstOrCreate(row("at", fine));
        Stamp second = Stamp.QUERY.on(db).withClock(CLOCK).firstOrCreate(row("at", fine));

        assertEquals(1, count("stamps"));
        assertEquals(((Number) first.getKey()).longValue(), ((Number) second.getKey()).longValue());
    }

    @Test
    void updateOrCreateWithANanosInstantUpdatesTheRowItCreated() throws SQLException {
        open(DUBAI);
        Instant fine = NOW.plusNanos(123_456_789);

        Stamp.QUERY.on(db).withClock(CLOCK).updateOrCreate(row("at", fine), row("name", "a"));
        Stamp again = Stamp.QUERY.on(db).withClock(CLOCK).updateOrCreate(row("at", fine), row("name", "b"));

        assertEquals(1, count("stamps"));
        assertEquals("b", again.getAttribute("name"));
    }

    @Test
    void lookupCreatorsDoNotChangeTheCallerMaps() throws SQLException {
        open(DUBAI);
        Map<String, Object> attributes = new LinkedHashMap<>();
        attributes.put("at", NOW);
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("created_at", EARLIER);
        Map<String, Object> updateAttributes = new LinkedHashMap<>();
        updateAttributes.put("at", EARLIER);
        Map<String, Object> updateValues = new LinkedHashMap<>();
        updateValues.put("created_at", NOW);

        Stamp.QUERY.on(db).withClock(CLOCK).firstOrCreate(attributes, values);
        Stamp.QUERY.on(db).withClock(CLOCK).updateOrCreate(updateAttributes, updateValues);

        assertSame(NOW, attributes.get("at"));
        assertSame(EARLIER, values.get("created_at"));
        assertSame(EARLIER, updateAttributes.get("at"));
        assertSame(NOW, updateValues.get("created_at"));
    }

    @Test
    void firstOrCreateMatchesAnyValueInTheSameStoredSecond() throws SQLException {
        open(DUBAI);

        Stamp.QUERY.on(db).withClock(CLOCK).firstOrCreate(row("at", NOW.plusNanos(1)));
        Stamp.QUERY.on(db).withClock(CLOCK).firstOrCreate(row("at", NOW.plusNanos(999)));

        assertEquals(1, count("stamps"));
    }

    // ---- setAttribute on timestamp columns ----

    @Test
    void settingAMomentOnACreatedAtWithoutACastSavesWallText() throws SQLException {
        open(DUBAI);
        Stamp model = seed("a");

        model.setAttribute("created_at", EARLIER);
        model.save();

        assertEquals(EARLIER_WALL, raw("stamps", "created_at", (Long) model.getKey()));
        assertEquals(EARLIER_WALL, model.getRawAttribute("created_at"));
    }

    @Test
    void settingAMomentOnAnInstantModelKeepsTheInstant() throws SQLException {
        open(DUBAI);
        InstantStamp model = new InstantStamp();

        model.setAttribute("created_at", EARLIER);

        assertEquals(EARLIER, model.getRawAttribute("created_at"));
    }

    @Test
    void settingAStringOnACreatedAtKeepsTheString() throws SQLException {
        open(DUBAI);
        Stamp model = seed("a");

        model.setAttribute("created_at", "2020-01-02 03:04:05");

        assertEquals("2020-01-02 03:04:05", model.getRawAttribute("created_at"));
    }

    @Test
    void plainSaveStillWritesWallTextForBothTimestamps() throws SQLException {
        open(DUBAI);

        Stamp created = Stamp.QUERY.on(db).withClock(CLOCK).create(row("name", "a"));

        assertEquals(NOW_WALL, raw("stamps", "created_at", (Long) created.getKey()));
        assertEquals(NOW_WALL, raw("stamps", "updated_at", (Long) created.getKey()));
        assertEquals(NOW, Stamp.QUERY.on(db).findOrFail(created.getKey()).getInstant("created_at"));
    }

    // ---- DST gap ----

    @Test
    void aWallTimeInABerlinGapStoresTheSameTextByUpdateAndBySave() throws SQLException {
        open(BERLIN);
        Stamp viaSave = seed("a");
        Stamp viaUpdate = seed("b");
        LocalDateTime gap = LocalDateTime.of(2026, 3, 29, 2, 30);

        viaSave.setAttribute("created_at", gap);
        viaSave.save();
        Stamp.QUERY.on(db).where("id", viaUpdate.getKey()).update(row("created_at", gap));

        String saved = (String) raw("stamps", "created_at", (Long) viaSave.getKey());
        assertEquals(saved, raw("stamps", "created_at", (Long) viaUpdate.getKey()));
        assertEquals("2026-03-29 03:30:00", saved);
    }
}
