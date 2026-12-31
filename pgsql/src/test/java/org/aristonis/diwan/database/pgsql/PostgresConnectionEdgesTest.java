// --- about start ---
// desc: Tests connector search path, duplicate column labels and deadlock retry on PostgreSQL.
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.aristonis.diwan.database.manager.DatabaseConfig;
import org.aristonis.diwan.database.manager.DatabaseManager;
import org.aristonis.diwan.database.pgsql.fixtures.PostgresServer;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;

/** Connector options and failure handling against a real PostgreSQL; skipped when it is not installed. */
class PostgresConnectionEdgesTest {

    private static final int WAIT_SECONDS = 30;
    private static final int ATTEMPTS = 5;

    // Keys are relative to the connection "main"; the option pairs are key, value, key, value.
    private static DatabaseManager manager(Map<String, String> keys) {
        DatabaseConfig all = TestConfigs.connections("main", Map.of("main", keys));
        return DatabaseManager.builder().config(all).connector(new PostgresConnector()).build();
    }

    private static Map<String, String> over(PGSimpleDataSource server, String database, String... options) {
        Map<String, String> keys = TestConfigs.map("driver", "pgsql", "host", server.getServerNames()[0],
                "port", String.valueOf(server.getPortNumbers()[0]), "database", database, "username", "postgres");
        keys.putAll(TestConfigs.map(options));
        return keys;
    }

    @Test
    void duplicateColumnLabelsAreRefusedAndTheLabelIsNamed() {
        Connection db = PostgresServer.newDatabase();

        DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                () -> db.select("select 1 as a, 2 as a"));

        assertEquals(DiwanDatabaseErrorCode.DUPLICATE_COLUMN_LABEL, error.errorCode());
        assertTrue(error.getMessage().contains("'a'"));
    }

    @Test
    void theSearchPathOptionPicksTheSchemaTheConnectionStartsIn() {
        String database = PostgresServer.newDatabaseName();
        PGSimpleDataSource server = PostgresServer.dataSource(database);
        Connection.builder().name("admin").dataSource(server).build().statement("create schema tenant");

        try (DatabaseManager manager = manager(over(server, database, "search_path", "tenant"))) {
            assertEquals("tenant", manager.connection().scalar("select current_schema()").orElseThrow());
        }
    }

    @Test
    void theSchemaOptionIsAnAliasOfSearchPath() {
        String database = PostgresServer.newDatabaseName();
        PGSimpleDataSource server = PostgresServer.dataSource(database);
        Connection.builder().name("admin").dataSource(server).build().statement("create schema other");

        try (DatabaseManager manager = manager(over(server, database, "schema", "other"))) {
            assertEquals("other", manager.connection().scalar("select current_schema()").orElseThrow());
        }
    }

    @Test
    void withoutASearchPathTheConnectionStartsInPublic() {
        String database = PostgresServer.newDatabaseName();
        PGSimpleDataSource server = PostgresServer.dataSource(database);

        try (DatabaseManager manager = manager(over(server, database))) {
            assertEquals("public", manager.connection().scalar("select current_schema()").orElseThrow());
        }
    }

    @Test
    void driverParametersInAnExplicitUrlReachTheServer() {
        String database = PostgresServer.newDatabaseName();
        PGSimpleDataSource server = PostgresServer.dataSource(database);
        String url = "jdbc:postgresql://" + server.getServerNames()[0] + ":" + server.getPortNumbers()[0] + "/"
                + database + "?ApplicationName=diwan-test&tcpKeepAlive=true";

        try (DatabaseManager manager = manager(
                TestConfigs.map("driver", "pgsql", "url", url, "username", "postgres"))) {
            assertEquals("diwan-test", manager.connection().scalar("show application_name").orElseThrow());
        }
    }

    @Test
    void aRealDeadlockOnTwoThreadsIsRetriedAndBothTransactionsCommit() throws Exception {
        Connection db = PostgresServer.newDatabase();
        db.statement("create table counters (id integer primary key, v integer not null)");
        db.insert("insert into counters values (1, 0), (2, 0)");
        CyclicBarrier bothHoldTheirFirstRow = new CyclicBarrier(2);
        AtomicInteger attempts = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> left = pool.submit(() -> crossUpdate(db, bothHoldTheirFirstRow, attempts, 1, 2));
            Future<?> right = pool.submit(() -> crossUpdate(db, bothHoldTheirFirstRow, attempts, 2, 1));
            left.get(WAIT_SECONDS, TimeUnit.SECONDS);
            right.get(WAIT_SECONDS, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        assertTrue(attempts.get() >= 3, "the deadlock loser ran again");
        assertEquals(2, ((Number) db.scalar("select v from counters where id = 1").orElseThrow()).intValue());
        assertEquals(2, ((Number) db.scalar("select v from counters where id = 2").orElseThrow()).intValue());
    }

    private static void crossUpdate(Connection db, CyclicBarrier barrier, AtomicInteger attempts, int first,
            int second) {
        AtomicInteger mine = new AtomicInteger();
        db.transaction(tx -> {
            attempts.incrementAndGet();
            tx.update("update counters set v = v + 1 where id = ?", first);
            if (mine.incrementAndGet() == 1) {
                awaitQuietly(barrier);
            }
            return tx.update("update counters set v = v + 1 where id = ?", second);
        }, ATTEMPTS);
    }

    private static void awaitQuietly(CyclicBarrier barrier) {
        try {
            barrier.await(WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        } catch (java.util.concurrent.BrokenBarrierException | java.util.concurrent.TimeoutException e) {
            throw new IllegalStateException(e);
        }
    }
}
