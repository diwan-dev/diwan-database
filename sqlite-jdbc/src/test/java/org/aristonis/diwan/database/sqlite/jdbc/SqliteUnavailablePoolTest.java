// --- about start ---
// desc: Tests that an exhausted pool is told apart from a pool whose own connection attempt fails.
// outline: SqliteUnavailablePoolTest
// --- about end ---
package org.aristonis.diwan.database.sqlite.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DiwanDatabaseDriverErrorCode;
import org.aristonis.diwan.database.exception.DriverException;
import org.aristonis.diwan.database.exception.QueryException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** An exhausted pool against a pool whose own connection attempt fails. */
class SqliteUnavailablePoolTest {

    // The shortest wait HikariCP accepts.
    private static final long EXHAUSTED_TIMEOUT_MILLIS = 250;
    // Long enough for the pool's own attempt to fail, so that its failure is attached.
    private static final long FAILING_TIMEOUT_MILLIS = 1_000;
    private static final long SLOW_LOGIN_MILLIS = 700;
    private static final long RECORD_MILLIS = 50;
    private static final long BORROW_SECONDS = 10;

    @TempDir
    Path folder;

    private final List<HikariDataSource> pools = new ArrayList<>();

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

    private HikariDataSource poolOfOne(Path file, long timeoutMillis) {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl("jdbc:sqlite:" + file);
        return poolOfOne(config, timeoutMillis);
    }

    private HikariDataSource poolOfOne(HikariConfig config, long timeoutMillis) {
        config.setMaximumPoolSize(1);
        config.setConnectionTimeout(timeoutMillis);
        config.setInitializationFailTimeout(-1);
        HikariDataSource pool = new HikariDataSource(config);
        pools.add(pool);
        return pool;
    }

    @Test
    void anExhaustedPoolIsUnavailable() throws SQLException {
        HikariDataSource pool = poolOfOne(folder.resolve("full.db"), EXHAUSTED_TIMEOUT_MILLIS);
        Connection db = Connection.builder().name("pool").dataSource(pool).build();

        try (java.sql.Connection held = borrow(pool)) {
            assertFalse(held.isClosed());
            QueryException failure = assertThrows(QueryException.class, () -> db.scalar("select 1"));

            assertEquals(DiwanDatabaseDriverErrorCode.CONNECTION_UNAVAILABLE, failure.errorCode());
        }
    }

    @Test
    void aBadPathThroughAPoolIsNotUnavailable() {
        HikariDataSource pool = poolOfOne(folder.resolve("missing").resolve("a.db"), FAILING_TIMEOUT_MILLIS);
        Connection db = Connection.builder().name("pool").dataSource(pool).build();

        QueryException failure = assertThrows(QueryException.class, () -> db.scalar("select 1"));

        DriverException cause = (DriverException) failure.getCause();
        assertFalse(cause.kinds().contains(DriverFailureKind.CONNECTION_UNAVAILABLE), failure.getMessage());
    }

    // A database that takes longer than the pool waits, then refuses the login.
    private static DataSource slowRefusal(CountDownLatch refused) {
        return (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(),
                new Class<?>[] {DataSource.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getConnection")) {
                        Thread.sleep(SLOW_LOGIN_MILLIS);
                        refused.countDown();
                        throw new SQLException("refused", "28P01");
                    }
                    return method.getReturnType() == int.class ? 0 : null;
                });
    }

    @Test
    void aSlowRefusalLooksUnavailableUntilThePoolHasSeenIt() throws InterruptedException {
        CountDownLatch refused = new CountDownLatch(1);
        HikariConfig config = new HikariConfig();
        config.setDataSource(slowRefusal(refused));
        Connection db = Connection.builder().name("pool")
                .dataSource(poolOfOne(config, EXHAUSTED_TIMEOUT_MILLIS)).build();

        QueryException first = assertThrows(QueryException.class, () -> db.scalar("select 1"));
        assertTrue(refused.await(BORROW_SECONDS, TimeUnit.SECONDS));
        // The pool records the failure just after the data source throws it.
        Thread.sleep(RECORD_MILLIS);
        QueryException later = assertThrows(QueryException.class, () -> db.scalar("select 1"));

        assertEquals(DiwanDatabaseDriverErrorCode.CONNECTION_UNAVAILABLE, first.errorCode());
        DriverException cause = (DriverException) later.getCause();
        assertFalse(cause.kinds().contains(DriverFailureKind.CONNECTION_UNAVAILABLE), later.getMessage());
        assertEquals("28P01", cause.sqlState().orElseThrow());
    }
}
