// --- about start ---
// desc: Tests that models write and read wall time in the connection zone on PostgreSQL.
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

/** Model timestamps against a real session zone; skipped when no PostgreSQL server is available. */
class PostgresModelTimeZoneTest {

    private static final Instant NOW = Instant.parse("2026-12-09T10:30:00Z");
    private static final Duration TOLERANCE = Duration.ofSeconds(30);

    private static Connection open(String zone) {
        String database = PostgresServer.newDatabaseName();
        ConnectionConfig config = TestConfigs.connection("main", TestConfigs.map(
                "driver", "pgsql", "database", database, "timezone", zone));
        Connection connection = new PostgresConnector().connect(config, PostgresServer.dataSource(database));
        connection.unprepared("create table stamps (id serial primary key, name text, "
                + "created_at timestamp, updated_at timestamp, seen_at timestamp default CURRENT_TIMESTAMP)");
        return connection;
    }

    private static <T extends Model> ModelQuery<T> bound(ModelQuery<T> query, Connection connection) {
        return query.on(PostgresQuery.of(connection)).withClock(ModelClock.fixed(NOW));
    }

    private static String createdText(Connection connection, Object id) {
        return connection.scalar("select created_at::text from stamps where id = ?", id).get().toString();
    }

    private static void assertNearNow(Instant seen) {
        assertTrue(Duration.between(seen, Instant.now()).abs().compareTo(TOLERANCE) < 0, "seen: " + seen);
    }

    @Test
    void aModelWritesWallTimeInTheConnectionZoneAndReadsTheSameMoment() {
        Connection connection = open("Asia/Dubai");
        Stamp saved = bound(Stamp.QUERY, connection).make(Map.of("name", "a"));

        assertTrue(saved.save());

        assertEquals("2026-12-09 14:30:00", createdText(connection, saved.getKey()));
        Stamp found = bound(Stamp.QUERY, connection).find(saved.getKey()).get();
        assertEquals(NOW, found.getInstant("created_at"));
    }

    @Test
    void aDatabaseDefaultWrittenInTheSessionZoneReadsAsTheCurrentMoment() {
        Connection connection = open("Asia/Dubai");
        connection.statement("insert into stamps (name) values (?)", "d");
        Object id = connection.scalar("select id from stamps where name = ?", "d").get();

        Stamp found = bound(Stamp.QUERY, connection).find(id).get();

        assertNearNow(found.getInstant("seen_at"));
    }

    @Test
    void aModelZoneHookWinsOverTheConnectionZone() {
        Connection connection = open("Asia/Dubai");
        UtcStamp saved = bound(UtcStamp.QUERY, connection).make(Map.of("name", "u"));

        assertTrue(saved.save());

        assertEquals("2026-12-09 10:30:00", createdText(connection, saved.getKey()));
    }

    @Test
    void aFixedOffsetConnectionZoneAgreesWithTheSessionZone() {
        Connection connection = open("+03:00");
        Stamp saved = bound(Stamp.QUERY, connection).make(Map.of("name", "o"));
        connection.statement("insert into stamps (name) values (?)", "d");
        Object defaulted = connection.scalar("select id from stamps where name = ?", "d").get();

        assertTrue(saved.save());

        assertEquals("2026-12-09 13:30:00", createdText(connection, saved.getKey()));
        assertNearNow(bound(Stamp.QUERY, connection).find(defaulted).get().getInstant("seen_at"));
    }

    /** A model with timestamps that takes its zone from the connection. */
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

    /** The same table with a zone fixed to UTC by the model. */
    static final class UtcStamp extends Model {
        static final ModelQuery<UtcStamp> QUERY = ModelQuery.of(UtcStamp.class, UtcStamp::new);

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
            return ZoneId.of("UTC");
        }
    }
}
