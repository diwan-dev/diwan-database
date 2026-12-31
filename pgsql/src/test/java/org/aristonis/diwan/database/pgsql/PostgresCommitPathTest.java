// --- about start ---
// desc: Tests, against a recording connection and no server, that a PostgreSQL transaction ends
//   with commit and then autocommit back on, and that a lost-connection state on a commit keeps
//   its kind.
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import javax.sql.DataSource;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.aristonis.diwan.database.exception.QueryException;
import org.junit.jupiter.api.Test;

class PostgresCommitPathTest {

    private final List<String> events = Collections.synchronizedList(new ArrayList<String>());
    private boolean isAutoCommit = true;
    private SQLException commitFailure;

    private DatabaseMetaData metaData() {
        return (DatabaseMetaData) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {DatabaseMetaData.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getDatabaseProductName":
                            return "PostgreSQL";
                        case "getDatabaseProductVersion":
                            return "16";
                        default:
                            return null;
                    }
                });
    }

    private java.sql.Connection recordingConnection() {
        return (java.sql.Connection) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {java.sql.Connection.class}, (proxy, method, args) -> {
                    String name = method.getName();
                    switch (name) {
                        case "setAutoCommit":
                            events.add(name + " " + Arrays.toString(args));
                            isAutoCommit = (Boolean) args[0];
                            return null;
                        case "commit":
                            events.add(name);
                            if (commitFailure != null) {
                                throw commitFailure;
                            }
                            return null;
                        case "rollback":
                            events.add(name);
                            return null;
                        case "getAutoCommit":
                            return isAutoCommit;
                        case "getMetaData":
                            return metaData();
                        case "isClosed":
                        case "isWrapperFor":
                            return Boolean.FALSE;
                        default:
                            return null;
                    }
                });
    }

    private Connection database() {
        DataSource source = (DataSource) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {DataSource.class}, (proxy, method, args) ->
                        method.getName().equals("getConnection") ? recordingConnection() : null);
        return Connection.builder().name("recorded").dataSource(source).dialect(PostgresDialect.INSTANCE).build();
    }

    private List<String> transactionEvents() {
        List<String> kept = new ArrayList<>();
        for (String event : events) {
            if (event.startsWith("setAutoCommit") || event.equals("commit") || event.equals("rollback")) {
                kept.add(event);
            }
        }
        return kept;
    }

    @Test
    void aCommitCallsCommitThenSwitchesAutoCommitBackOn() {
        Connection db = database();

        db.transaction(tx -> 1);

        assertEquals(Arrays.asList("setAutoCommit [false]", "commit", "setAutoCommit [true]"), transactionEvents());
    }

    @Test
    void aCommitFailureWithAShutdownStateKeepsTheLostConnectionKind() {
        commitFailure = new SQLException("the database system is shutting down", "57P01");
        Connection db = database();

        QueryException thrown = assertThrows(QueryException.class, () -> db.transaction(tx -> 1));

        DriverException failure = assertInstanceOf(DriverException.class, thrown.getCause());
        assertTrue(failure.kinds().contains(DriverFailureKind.CONNECTION_LOST), failure.kinds().toString());
    }
}
