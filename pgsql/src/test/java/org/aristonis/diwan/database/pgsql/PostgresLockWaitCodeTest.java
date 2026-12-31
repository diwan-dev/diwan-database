// --- about start ---
// desc: On a live PostgreSQL server, a row lock that times out reports a lock wait timeout.
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.aristonis.diwan.database.exception.QueryException;
import org.aristonis.diwan.database.pgsql.fixtures.PostgresServer;
import org.junit.jupiter.api.Test;

class PostgresLockWaitCodeTest {

    private static final int WAIT_SECONDS = 10;

    @Test
    void aRowLockThatTimesOutIsALockWaitTimeoutAndAConcurrencyFailure() throws Exception {
        Connection db = PostgresServer.newDatabase();
        db.statement("create table t (id int primary key)");
        db.insert("insert into t values (1)");
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(1);
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<?> holder = pool.submit(() -> db.transaction(tx -> {
                tx.select("select * from t where id = 1 for update");
                locked.countDown();
                try {
                    done.await(WAIT_SECONDS, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return null;
            }));
            assertTrue(locked.await(WAIT_SECONDS, TimeUnit.SECONDS));

            QueryException error = assertThrows(QueryException.class, () -> db.session(s -> {
                s.statement("set lock_timeout = 50");
                return s.select("select * from t where id = 1 for update");
            }));

            done.countDown();
            holder.get(WAIT_SECONDS, TimeUnit.SECONDS);
            DriverException cause = (DriverException) error.getCause();
            assertEquals("DWN-TXN-0002", cause.error().code());
            assertTrue(cause.getMessage().startsWith("diwan.database.LOCK_WAIT_TIMEOUT: "), cause.getMessage());
            assertTrue(cause.kinds().contains(DriverFailureKind.LOCK_WAIT_TIMEOUT));
            assertTrue(cause.isConcurrencyFailure());
            assertTrue(error.isConcurrencyFailure());
        } finally {
            done.countDown();
            pool.shutdownNow();
        }
    }
}
