// --- about start ---
// desc: Tests what a full PostgreSQL server or HikariCP pool is reported as, and what is not.
// outline: PostgresNoFreeConnectionTest
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.aristonis.diwan.contracts.error.ErrorKind;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DiwanDatabaseDriverErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.exception.DriverException;
import org.aristonis.diwan.database.exception.QueryException;
import org.aristonis.diwan.database.migrations.Migration;
import org.aristonis.diwan.database.migrations.Migrator;
import org.aristonis.diwan.database.pgsql.fixtures.PostgresServer;
import org.aristonis.diwan.database.schema.Schema;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;

/** What a PostgreSQL server or a pool that hands out no connection is reported as. */
class PostgresNoFreeConnectionTest {

    // The shortest wait HikariCP accepts.
    private static final long EXHAUSTED_TIMEOUT_MILLIS = 250;
    // Long enough for the pool's own attempt to fail, so that its failure is attached.
    private static final long FAILING_TIMEOUT_MILLIS = 1_500;
    private static final long BORROW_SECONDS = 10;
    private static final String POOL_HINT =
            "The migration lock holds one session of this data source; if this is a pool, it may need at least two";

    private final List<HikariDataSource> pools = new ArrayList<>();

    private static final class Noop extends Migration {
        @Override
        public String name() {
            return "2026_01_noop";
        }

        @Override
        public void up(Schema schema) {
            schema.create("noop", t -> t.id());
        }

        @Override
        public void down(Schema schema) {
            schema.drop("noop");
        }
    }

    @AfterEach
    void closePools() {
        pools.forEach(HikariDataSource::close);
    }

    // The first real connection can take longer than the short wait of the pool, and HikariCP reads a
    // lowered wait only at its next housekeeping run, so the borrow is repeated instead.
    private static java.sql.Connection borrow(HikariDataSource pool) throws SQLException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(BORROW_SECONDS);
        while (true) {
            try {
                return pool.getConnection();
            } catch (SQLTransientConnectionException e) {
                if (System.nanoTime() - deadline >= 0) {
                    throw e;
                }
            }
        }
    }

    private HikariDataSource poolOfOne(DataSource source, long timeoutMillis) {
        HikariConfig config = new HikariConfig();
        config.setDataSource(source);
        config.setMaximumPoolSize(1);
        config.setConnectionTimeout(timeoutMillis);
        config.setInitializationFailTimeout(-1);
        HikariDataSource pool = new HikariDataSource(config);
        pools.add(pool);
        return pool;
    }

    private static Connection connectionOver(DataSource source) {
        return Connection.builder().name("pgsql").dataSource(source).build();
    }

    private static QueryException queryFailure(Connection db) {
        return assertThrows(QueryException.class, () -> db.scalar("select 1"));
    }

    private static DriverException causeOf(QueryException failure) {
        return (DriverException) failure.getCause();
    }

    private static void assertUnavailable(QueryException failure) {
        assertEquals(DiwanDatabaseDriverErrorCode.CONNECTION_UNAVAILABLE, failure.errorCode(), failure.getMessage());
        assertEquals(ErrorKind.TRANSIENT, failure.errorCode().kind());
    }

    private static void assertRefusedWithState(String state, QueryException failure) {
        assertFalse(causeOf(failure).kinds().contains(DriverFailureKind.CONNECTION_UNAVAILABLE),
                failure.getMessage());
        assertEquals(state, causeOf(failure).sqlState().orElseThrow());
    }

    // Roles belong to the whole cluster, so the database name keeps this one apart. A superuser is
    // exempt from connection limits, hence a role of its own.
    private static PGSimpleDataSource asRole(Connection admin, String database, String options) {
        String role = "limited_" + database;
        admin.statement("create role " + role + " " + options);
        PGSimpleDataSource source = PostgresServer.dataSource(database);
        source.setUser(role);
        return source;
    }

    private static void dropRole(Connection admin, String database) {
        admin.statement("drop role limited_" + database);
    }

    @Test
    void anExhaustedPoolIsUnavailableOnTheFirstConnect() throws SQLException {
        HikariDataSource pool = poolOfOne(PostgresServer.dataSource(PostgresServer.newDatabaseName()),
                EXHAUSTED_TIMEOUT_MILLIS);
        Connection db = connectionOver(pool);

        try (java.sql.Connection held = borrow(pool)) {
            assertFalse(held.isClosed());
            assertUnavailable(queryFailure(db));
            assertUnavailable(assertThrows(QueryException.class, db::getDriverInfo));
        }
    }

    @Test
    void anExhaustedPoolIsUnavailableOnALaterConnect() throws SQLException {
        HikariDataSource pool = poolOfOne(PostgresServer.dataSource(PostgresServer.newDatabaseName()),
                EXHAUSTED_TIMEOUT_MILLIS);
        Connection db = connectionOver(pool);
        borrow(pool).close();
        db.scalar("select 1");

        try (java.sql.Connection held = borrow(pool)) {
            assertFalse(held.isClosed());
            assertUnavailable(queryFailure(db));
        }
        assertDoesNotThrow(() -> db.scalar("select 1"));
    }

    @Test
    void aRoleWithNoFreeConnectionIsUnavailable() {
        String database = PostgresServer.newDatabaseName();
        Connection admin = connectionOver(PostgresServer.dataSource(database));
        PGSimpleDataSource limited = asRole(admin, database, "login connection limit 0");
        try {
            assertUnavailable(queryFailure(connectionOver(limited)));
        } finally {
            dropRole(admin, database);
        }
    }

    @Test
    void aRoleThatRunsOutAfterTheDialectIsKnownCarriesBothKinds() {
        String database = PostgresServer.newDatabaseName();
        Connection admin = connectionOver(PostgresServer.dataSource(database));
        Connection db = connectionOver(asRole(admin, database, "login"));
        try {
            db.scalar("select 1");
            admin.statement("alter role limited_" + database + " connection limit 0");

            QueryException failure = queryFailure(db);

            assertUnavailable(failure);
            assertTrue(causeOf(failure).kinds().contains(DriverFailureKind.INSUFFICIENT_RESOURCES));
        } finally {
            dropRole(admin, database);
        }
    }

    @Test
    void anUnknownDatabaseThroughAPoolStaysAsItIs() {
        HikariDataSource pool = poolOfOne(PostgresServer.dataSource("no_such_database"), FAILING_TIMEOUT_MILLIS);

        assertRefusedWithState("3D000", queryFailure(connectionOver(pool)));
    }

    @Test
    void theMigrationLockReportsAFullPool() throws SQLException {
        HikariDataSource pool = poolOfOne(PostgresServer.dataSource(PostgresServer.newDatabaseName()),
                EXHAUSTED_TIMEOUT_MILLIS);
        PostgresMigrationLock lock = new PostgresMigrationLock(pool);

        try (java.sql.Connection held = borrow(pool)) {
            assertFalse(held.isClosed());
            DriverException failure = assertThrows(DriverException.class, lock::acquire);

            assertEquals(DiwanDatabaseDriverErrorCode.CONNECTION_UNAVAILABLE, failure.errorCode());
        }
        assertDoesNotThrow(lock::acquire);
        lock.release();
    }

    @Test
    void thePoolHintSurvivesASanitizedDriverCause() throws SQLException {
        HikariDataSource pool = poolOfOne(PostgresServer.dataSource(PostgresServer.newDatabaseName()),
                EXHAUSTED_TIMEOUT_MILLIS);
        borrow(pool).close();
        Connection db = Connection.builder().name("pgsql").dataSource(pool).sanitizeDriverCause(true).build();
        Migrator migrator = Migrator.builder(PostgresSchema.of(db))
                .migrations(Arrays.asList(new Noop())).lock(new PostgresMigrationLock(pool)).build();

        RuntimeException failure = assertThrows(RuntimeException.class, migrator::run);

        assertTrue(Arrays.stream(failure.getSuppressed())
                        .anyMatch(s -> s instanceof DiwanDatabaseException && s.getMessage().endsWith(POOL_HINT)),
                "suppressed: " + Arrays.toString(failure.getSuppressed()));
    }
}
