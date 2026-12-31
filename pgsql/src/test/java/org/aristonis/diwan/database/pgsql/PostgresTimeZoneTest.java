// --- about start ---
// desc: Tests that the PostgreSQL timezone option sets the session zone and the connection zone.
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.time.ZoneId;
import java.util.Map;
import java.util.Optional;
import javax.sql.DataSource;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.exception.DatabaseConfigException;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.aristonis.diwan.database.manager.ConnectionConfig;
import org.aristonis.diwan.database.pgsql.fixtures.PostgresServer;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;

class PostgresTimeZoneTest {

    private static final String MOMENT_TEXT = "select '2026-01-01 12:00:00+00'::timestamptz::text";

    // Keys are relative to the connection "main"; pairs are key, value, key, value.
    private static ConnectionConfig pg(String... pairs) {
        Map<String, String> keys = TestConfigs.map("driver", "pgsql");
        keys.putAll(TestConfigs.map(pairs));
        return TestConfigs.connection("main", keys);
    }

    private static Connection live(String database, String... options) {
        PGSimpleDataSource server = PostgresServer.dataSource(database);
        Map<String, String> keys = TestConfigs.map("driver", "pgsql", "host", server.getServerNames()[0],
                "port", String.valueOf(server.getPortNumbers()[0]), "database", database, "username", "postgres");
        keys.putAll(TestConfigs.map(options));
        return new PostgresConnector().connect(TestConfigs.connection("main", keys), null);
    }

    private static Connection liveZone(String zone) {
        return live(PostgresServer.newDatabaseName(), "timezone", zone);
    }

    @Test
    void aPositiveOffsetOptionMakesTheSessionThatOffsetAheadOfUtc() {
        Connection db = liveZone("+03:00");

        assertEquals("2026-01-01 15:00:00+03", db.scalar(MOMENT_TEXT).get());
    }

    @Test
    void aNegativeOffsetWithMinutesMakesTheSessionThatOffsetBehindUtc() {
        Connection db = liveZone("-05:30");

        assertEquals("2026-01-01 06:30:00-05:30", db.scalar(MOMENT_TEXT).get());
    }

    @Test
    void anEtcGmtPlusZoneIsReadAsUtcMinusThree() {
        Connection db = liveZone("Etc/GMT+3");

        assertEquals("2026-01-01 09:00:00-03", db.scalar(MOMENT_TEXT).get());
    }

    @Test
    void aRegionZoneKeepsItsNameAndItsOffset() {
        Connection db = liveZone("Asia/Tokyo");

        assertEquals("Asia/Tokyo", db.scalar("show timezone").get());
        assertEquals("2026-01-01 21:00:00+09", db.scalar(MOMENT_TEXT).get());
    }

    @Test
    void theConnectionReportsItsZoneFromTheOption() {
        Connection db = liveZone("Asia/Dubai");

        assertEquals(Optional.of(ZoneId.of("Asia/Dubai")), db.getTimeZone());
    }

    @Test
    void noTimezoneOptionLeavesTheConnectionZoneEmpty() {
        Connection db = live(PostgresServer.newDatabaseName());

        assertEquals(Optional.empty(), db.getTimeZone());
    }

    @Test
    void aShortIdLikeEstIsAcceptedAndSetsTheSessionOffset() {
        Connection db = liveZone("EST");

        assertEquals("2026-01-01 07:00:00-05", db.scalar(MOMENT_TEXT).get());
    }

    @Test
    void anUnknownZoneIsRefusedAtBuildNamingTheOption() {
        DatabaseConfigException error = assertThrows(DatabaseConfigException.class, () -> new PostgresConnector()
                .connect(pg("host", "h", "database", "d", "timezone", "Mars/Olympus"), null));

        assertTrue(error.getMessage().contains("timezone"), error.getMessage());
    }

    @Test
    void anOffsetZoneSurvivesARollbackOnAConnectionThatComesWithAutoCommitOff() {
        PGSimpleDataSource server = PostgresServer.dataSource(PostgresServer.newDatabaseName());
        DataSource manualCommit = new PGSimpleDataSource() {
            private static final long serialVersionUID = 1L;

            @Override
            public java.sql.Connection getConnection() throws SQLException {
                java.sql.Connection connection = server.getConnection();
                connection.setAutoCommit(false);
                return connection;
            }
        };
        Connection db = new PostgresConnector().connect(pg("timezone", "+03:00"), manualCommit);

        assertThrows(IllegalStateException.class, () -> db.transaction(inner -> {
            throw new IllegalStateException("roll back");
        }));

        assertEquals("2026-01-01 15:00:00+03", db.scalar(MOMENT_TEXT).get());
    }
}
