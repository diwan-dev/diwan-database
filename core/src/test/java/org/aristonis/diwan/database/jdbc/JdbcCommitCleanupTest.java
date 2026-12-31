// --- about start ---
// desc: Tests that a failure to restore auto-commit after a commit reports the commit as done and
//   drops the session.
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.exception.DriverException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The database reports a name no dialect claims, so the commit is a real {@code commit()} followed
 * by the switch back to auto-commit, which then fails.
 */
class JdbcCommitCleanupTest {

    private static final String RESTORE_FAILURE = "auto-commit switch failed";

    @TempDir
    Path folder;

    private final List<Throwable> reported = new ArrayList<>();
    private final List<String> calls = new ArrayList<>();
    private DataSource real;
    private Connection db;
    private boolean isAbortRefused;

    @BeforeEach
    void createDatabase() {
        real = new CountingDataSource(folder.resolve("test.db").toString());
        Connection.builder().name("setup").dataSource(real).build()
                .statement("create table users (id integer primary key, email text)");
        DataSource failing = proxy(DataSource.class, real, (method, args, target) ->
                method.getName().equals("getConnection")
                        ? failingAfterCommit((java.sql.Connection) invoke(method, target, args))
                        : invoke(method, target, args));
        db = Connection.builder().name("other").dataSource(failing)
                .onCleanupFailure(reported::add).build();
    }

    private java.sql.Connection failingAfterCommit(java.sql.Connection connection) {
        boolean[] isCommitted = {false};
        return proxy(java.sql.Connection.class, connection, (method, args, target) -> {
            switch (method.getName()) {
                case "getMetaData":
                    return renamed((DatabaseMetaData) invoke(method, target, args));
                case "commit":
                    invoke(method, target, args);
                    isCommitted[0] = true;
                    calls.add("commit");
                    return null;
                case "setAutoCommit":
                    if (isCommitted[0] && (Boolean) args[0]) {
                        throw new SQLException(RESTORE_FAILURE);
                    }
                    return invoke(method, target, args);
                case "abort":
                    calls.add("abort");
                    if (isAbortRefused) {
                        throw new SQLException("abort refused");
                    }
                    connection.close();
                    return null;
                case "close":
                    calls.add("close");
                    return invoke(method, target, args);
                default:
                    return invoke(method, target, args);
            }
        });
    }

    private static DatabaseMetaData renamed(DatabaseMetaData metaData) {
        return proxy(DatabaseMetaData.class, metaData, (method, args, target) ->
                method.getName().equals("getDatabaseProductName")
                        ? "OtherDb" : invoke(method, target, args));
    }

    private int savedRows() {
        Connection plain = Connection.builder().name("plain").dataSource(real).build();
        return ((Number) plain.scalar("select count(*) from users").orElseThrow()).intValue();
    }

    @Test
    void reportsTheCommitAsDoneAndTheFailureToTheCleanupHandler() {
        List<String> outcome = new ArrayList<>();

        String result = db.transaction(tx -> {
            tx.insert("insert into users (email) values ('a@x')");
            tx.afterCommit(() -> outcome.add("committed"));
            tx.afterRollback(() -> outcome.add("rolled back"));
            return "done";
        });

        assertEquals("done", result);
        assertEquals(List.of("committed"), outcome);
        assertEquals(1, savedRows());
        assertEquals(1, reported.size());
        assertTrue(reported.get(0) instanceof DriverException, String.valueOf(reported.get(0)));
        assertEquals(RESTORE_FAILURE, reported.get(0).getCause().getMessage());
        assertEquals(List.of("commit", "abort", "close"), calls);
    }

    @Test
    void refusesFurtherStatementsOnAHeldSessionAndDropsIt() {
        db.session(session -> {
            session.transaction(tx -> tx.insert("insert into users (email) values ('a@x')"));

            DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                    () -> session.insert("insert into users (email) values ('b@x')"));
            assertEquals(DiwanDatabaseErrorCode.SESSION_CLOSED, error.errorCode());
            return null;
        });

        assertEquals(1, savedRows());
        assertEquals(1, reported.size());
        assertTrue(calls.contains("abort"), calls.toString());
    }

    // A pool that resets nothing: the same physical connection goes out again until it is closed.
    private DataSource plainPool() {
        java.sql.Connection[] held = {null};
        return proxy(DataSource.class, real, (method, args, target) -> {
            if (!method.getName().equals("getConnection")) {
                return invoke(method, target, args);
            }
            if (held[0] == null || held[0].isClosed()) {
                held[0] = (java.sql.Connection) invoke(method, target, args);
            }
            Handler keepsOpen = (call, values, physical) ->
                    call.getName().equals("close") ? null : invoke(call, physical, values);
            return failingAfterCommit(proxy(java.sql.Connection.class, held[0], keepsOpen));
        });
    }

    @Test
    void closesTheConnectionSoThePoolCannotReuseItWhenTheAbortFailsToo() throws SQLException {
        DataSource pool = plainPool();
        Connection pooled = Connection.builder().name("pooled").dataSource(pool)
                .onCleanupFailure(reported::add).build();
        isAbortRefused = true;

        pooled.transaction(tx -> tx.insert("insert into users (email) values ('a@x')"));

        try (java.sql.Connection next = pool.getConnection()) {
            assertTrue(next.getAutoCommit(), "the next borrower got auto-commit off");
        }
        assertEquals(1, savedRows());
        assertEquals(RESTORE_FAILURE, reported.get(0).getCause().getMessage());
    }

    private interface Handler {
        Object handle(Method method, Object[] args, Object target) throws Throwable;
    }

    private static <T> T proxy(Class<T> type, T target, Handler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
                (self, method, args) -> handler.handle(method, args, target)));
    }

    private static Object invoke(Method method, Object target, Object[] args) throws Throwable {
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }
}
