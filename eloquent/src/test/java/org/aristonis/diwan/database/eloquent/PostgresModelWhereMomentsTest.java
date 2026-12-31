// --- about start ---
// desc: Tests that model wheres and bulk updates convert moments on date columns against
//   PostgreSQL.
// outline: PostgresModelWhereMomentsTest
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.aristonis.diwan.database.manager.ConnectionConfig;
import org.aristonis.diwan.database.pgsql.PostgresConnector;
import org.aristonis.diwan.database.pgsql.PostgresQuery;
import org.aristonis.diwan.database.pgsql.fixtures.PostgresServer;
import org.junit.jupiter.api.Test;

/** Moments bound against model date columns on a real session zone; skipped when no PostgreSQL server is available. */
class PostgresModelWhereMomentsTest {

    private static final Instant NOW = Instant.parse("2026-12-09T10:30:00Z");
    private static final Duration HOUR = Duration.ofHours(1);

    private static Connection open(String zone) {
        String database = PostgresServer.newDatabaseName();
        ConnectionConfig config = TestConfigs.connection("main", TestConfigs.map(
                "driver", "pgsql", "database", database, "timezone", zone));
        Connection connection = new PostgresConnector().connect(config, PostgresServer.dataSource(database));
        connection.unprepared("create table stamps (id serial primary key, name text, "
                + "created_at timestamp, updated_at timestamp)");
        connection.unprepared("create table moments (id serial primary key, name text, "
                + "created_at timestamptz(6), updated_at timestamptz(6))");
        return connection;
    }

    private static <T extends Model> ModelQuery<T> bound(ModelQuery<T> query, Connection connection, Instant now) {
        return query.on(PostgresQuery.of(connection)).withClock(ModelClock.fixed(now));
    }

    private static <T extends Model> void saveAt(ModelQuery<T> query, Connection connection, Instant now,
            String name) {
        assertTrue(bound(query, connection, now).make(Map.of("name", name)).save());
    }

    @Test
    void aMomentBoundOnATimestampColumnComparesAsTheSameMomentInTheConnectionZone() {
        Connection connection = open("Asia/Dubai");
        saveAt(Stamp.QUERY, connection, NOW, "a");
        ModelQuery<Stamp> stamps = bound(Stamp.QUERY, connection, NOW);

        assertEquals(0, stamps.query().where("created_at", ">=", NOW.plus(HOUR)).count());
        assertEquals(1, stamps.query().where("created_at", ">=", NOW.minus(HOUR)).count());
        assertEquals(1, stamps.query().where("created_at", "=", NOW).count());
    }

    @Test
    void textTimestampColumnHandlesEveryComparisonAndBetween() {
        Connection connection = open("Asia/Dubai");
        Instant later = NOW.plus(Duration.ofHours(5));
        saveAt(Stamp.QUERY, connection, NOW, "early");
        saveAt(Stamp.QUERY, connection, later, "late");
        ModelQuery<Stamp> stamps = bound(Stamp.QUERY, connection, NOW);

        // Stored Dubai wall times: early 14:30:00, late 19:30:00.
        assertEquals(0, stamps.query().where("created_at", "<", NOW).count());
        assertEquals(1, stamps.query().where("created_at", "<", NOW.plus(HOUR)).count());
        assertEquals(2, stamps.query().where("created_at", "<", later.plus(HOUR)).count());
        assertEquals(1, stamps.query().where("created_at", "<=", NOW).count());
        assertEquals(2, stamps.query().where("created_at", "<=", later).count());
        assertEquals(1, stamps.query().where("created_at", ">", NOW).count());
        assertEquals(0, stamps.query().where("created_at", ">", later).count());
        assertEquals(1, stamps.query().where("created_at", "<>", NOW).count());
        assertEquals(2, stamps.query().where("created_at", "<>", NOW.plus(HOUR)).count());
        assertEquals(2, stamps.query().whereBetween("created_at", List.of(NOW, later)).count());
        assertEquals(1, stamps.query().whereBetween("created_at",
                List.of(NOW.minusNanos(123_456_789), NOW.plus(HOUR))).count());
        assertEquals(1, stamps.query().whereNotBetween("created_at",
                List.of(NOW.plus(HOUR), later.plus(HOUR))).count());
        assertEquals(0, stamps.query().whereNotBetween("created_at", List.of(NOW, later)).count());
    }

    @Test
    void aModelZoneHookDecidesTheWallTextWhileTheSessionZoneIsUtc() {
        Connection connection = open("UTC");
        saveAt(DubaiStamp.QUERY, connection, NOW, "a");
        ModelQuery<DubaiStamp> stamps = bound(DubaiStamp.QUERY, connection, NOW);

        assertEquals(1, stamps.query().where("created_at", "=", NOW).count());
        assertEquals(1, stamps.query().where("created_at", ">=", NOW.minus(HOUR)).count());
        assertEquals(0, stamps.query().where("created_at", ">=", NOW.plus(HOUR)).count());
        assertEquals(0, stamps.query().where("created_at", "<", NOW.minus(HOUR)).count());
    }

    @Test
    void aBulkUpdateStoresAMomentAsTheWallTextOfTheModelZone() {
        Connection connection = open("Asia/Dubai");
        saveAt(Stamp.QUERY, connection, NOW.minus(Duration.ofDays(2)), "a");
        ModelQuery<Stamp> stamps = bound(Stamp.QUERY, connection, NOW);

        stamps.query().where("name", "a").update(Map.of("created_at", NOW));

        Object text = connection.scalar("select created_at::text from stamps where name = ?", "a").get();
        assertEquals("2026-12-09 14:30:00", text.toString());
    }

    @Test
    void anInstantFormatModelFiltersATimestamptzColumnByMomentAndRange() {
        Connection connection = open("Asia/Dubai");
        saveAt(Moment.QUERY, connection, NOW, "early");
        saveAt(Moment.QUERY, connection, NOW.plus(Duration.ofHours(5)), "late");
        ModelQuery<Moment> moments = bound(Moment.QUERY, connection, NOW);

        assertEquals(1, moments.query().where("created_at", ">=", NOW.plus(HOUR)).count());
        assertEquals(1, moments.query().where("created_at", "=", NOW).count());
        assertEquals(1, moments.query().whereBetween("created_at", List.of(NOW.minus(HOUR), NOW.plus(HOUR))).count());
        assertEquals(2, moments.query().whereBetween("created_at", List.of(NOW.minus(HOUR), NOW.plus(HOUR.multipliedBy(6)))).count());
    }

    @Test
    void whereDateOnAnInstantColumnLetsTheServerSessionZoneDecideTheDatePartOfATimestamptz() {
        Connection connection = open("UTC");
        Instant late = Instant.parse("2026-12-09T22:00:00Z");
        saveAt(Moment.QUERY, connection, late, "late");
        ModelQuery<Moment> moments = bound(Moment.QUERY, connection, late);

        // Session zone and model zone give the same date: the row matches.
        assertEquals(1, moments.query().whereDate("created_at", Instant.parse("2026-12-09T08:00:00Z")).count());
        // The model zone (Dubai) turns 22:00Z into the next date, the session zone (UTC) keeps the row on the
        // 9th, so the converted bound misses it; the raw session-zone date text finds it.
        assertEquals(0, moments.query().whereDate("created_at", late).count());
        assertEquals(1, moments.query().whereDate("created_at", "2026-12-09").count());
    }

    /** A model with timestamps on a plain timestamp column, taking its zone from the connection. */
    static final class Stamp extends Model {
        static final ModelQuery<Stamp> QUERY = ModelQuery.of(Stamp.class, Stamp::new);

        @Override
        protected String table() {
            return "stamps";
        }

        @Override
        protected List<String> guarded() {
            return Collections.emptyList();
        }
    }

    /** The same table with the zone fixed to Dubai by the model. */
    static final class DubaiStamp extends Model {
        static final ModelQuery<DubaiStamp> QUERY = ModelQuery.of(DubaiStamp.class, DubaiStamp::new);

        @Override
        protected String table() {
            return "stamps";
        }

        @Override
        protected List<String> guarded() {
            return Collections.emptyList();
        }

        @Override
        protected ZoneId timeZone() {
            return ZoneId.of("Asia/Dubai");
        }
    }

    /** A model that writes timestamps as instants onto timestamptz columns, with a Dubai model zone. */
    static final class Moment extends Model {
        static final ModelQuery<Moment> QUERY = ModelQuery.of(Moment.class, Moment::new);

        @Override
        protected String table() {
            return "moments";
        }

        @Override
        protected List<String> guarded() {
            return Collections.emptyList();
        }

        @Override
        protected TimestampFormat timestampFormat() {
            return TimestampFormat.INSTANT;
        }

        @Override
        protected ZoneId timeZone() {
            return ZoneId.of("Asia/Dubai");
        }
    }
}
