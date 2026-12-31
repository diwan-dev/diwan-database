// --- about start ---
// desc: Tests, against recording connections and no server, that a plain data source on PostgreSQL
//   finds the PostgreSQL dialect from the product name on the write side and on the read side.
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import javax.sql.DataSource;
import org.aristonis.diwan.database.Connection;
import org.junit.jupiter.api.Test;

class PostgresDialectLookupTest {

    private final List<String> events = Collections.synchronizedList(new ArrayList<String>());

    // Answers every call no test cares about with the return type's zero value, so a primitive
    // return never unboxes a null.
    private static Object zeroOf(Method method) {
        Class<?> type = method.getReturnType();
        if (type == boolean.class) {
            return Boolean.FALSE;
        }
        if (type == int.class) {
            return 0;
        }
        if (type == long.class) {
            return 0L;
        }
        return null;
    }

    private <T> T proxy(Class<T> type, String side, String... recorded) {
        List<String> names = Arrays.asList(recorded);
        return type.cast(Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {type},
                (proxy, method, args) -> {
                    if (names.contains(method.getName())) {
                        events.add(side + ":" + method.getName() + " " + Arrays.toString(args));
                    }
                    return answer(side, method);
                }));
    }

    private Object answer(String side, Method method) {
        switch (method.getName()) {
            case "getConnection":
                return proxy(java.sql.Connection.class, side);
            case "getMetaData":
                return method.getReturnType() == DatabaseMetaData.class
                        ? metaData() : proxy(ResultSetMetaData.class, side);
            case "getAutoCommit":
                return Boolean.TRUE;
            case "prepareStatement":
                return proxy(PreparedStatement.class, side, "setNull", "setObject");
            case "executeQuery":
                return proxy(ResultSet.class, side);
            default:
                return zeroOf(method);
        }
    }

    private DatabaseMetaData metaData() {
        return (DatabaseMetaData) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {DatabaseMetaData.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getDatabaseProductName":
                            return "PostgreSQL";
                        case "getDatabaseProductVersion":
                            return "16";
                        default:
                            return zeroOf(method);
                    }
                });
    }

    private Connection database() {
        return Connection.builder().name("main")
                .dataSource(proxy(DataSource.class, "write"))
                .readDataSource(proxy(DataSource.class, "read")).build();
    }

    @Test
    void theReadSideFindsThePostgresDialectWithoutAnExplicitOne() {
        Connection db = database();

        db.select("select ?", Collections.singletonList(null));

        assertTrue(events.contains("read:setNull [1, " + Types.OTHER + "]"), events.toString());
    }

    @Test
    void theWriteSideFindsThePostgresDialectWithoutAnExplicitOne() {
        Connection db = database();

        assertEquals("postgresql", db.getDriverInfo().dialect());
    }
}
