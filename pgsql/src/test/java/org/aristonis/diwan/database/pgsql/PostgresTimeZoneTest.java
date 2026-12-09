// --- about start ---
// desc: Tests that the PostgreSQL timezone option sets the session zone and the connection zone.
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.time.ZoneId;
import java.util.Optional;
import javax.sql.DataSource;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.exception.DatabaseConfigException;
import org.aristonis.diwan.database.manager.ConnectionConfig;
import org.aristonis.diwan.database.pgsql.fixtures.PostgresServer;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;

class PostgresTimeZoneTest {

    private static final String MOMENT_TEXT = "select '2026-01-01 12:00:00+00'::timestamptz::text";

    private static ConnectionConfig.Builder pg() {
        return ConnectionConfig.builder("main").driver("pgsql");
    }

    private static Connection live(String database, String... options) {
        PGSimpleDataSource server = PostgresServer.dataSource(database);
        ConnectionConfig.Builder builder = pg().host(server.getServerNames()[0]).port(server.getPortNumbers()[0])
                .database(database).username("postgres");
        for (int i = 0; i < options.length; i += 2) {
            builder.option(options[i], options[i + 1]);
        }
        return new PostgresConnector().connect(builder.build(), null);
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
                .connect(pg().host("h").database("d").option("timezone", "Mars/Olympus").build(), null));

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
        Connection db = new PostgresConnector().connect(pg().option("timezone", "+03:00").build(), manualCommit);

        assertThrows(IllegalStateException.class, () -> db.transaction(inner -> {
            throw new IllegalStateException("roll back");
        }));

        assertEquals("2026-01-01 15:00:00+03", db.scalar(MOMENT_TEXT).get());
    }
}
