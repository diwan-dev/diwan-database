// --- about start ---
// desc: Builds recording JDBC fakes that report a chosen database product name, for dialect tests.
// outline: dataSource, provider, connection
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.util.List;
import javax.sql.DataSource;

/** Builds JDBC fakes that answer the product name and record the calls a dialect test looks at. */
public final class FakeJdbcSource {

    private FakeJdbcSource() {
    }

    private static Object proxy(Class<?> type, java.lang.reflect.InvocationHandler handler) {
        return Proxy.newProxyInstance(FakeJdbcSource.class.getClassLoader(), new Class<?>[] {type}, handler);
    }

    private static Object defaultFor(Class<?> type) {
        if (type == boolean.class) {
            return Boolean.FALSE;
        }
        if (type == int.class) {
            return 0;
        }
        return type == long.class ? (Object) 0L : null;
    }

    /**
     * Makes a data source whose connections report a product name and record what they are asked.
     *
     * @param product the product name the metadata reports
     * @param tag the prefix of every recorded event
     * @param events the list that receives the events
     * @return the data source
     */
    public static DataSource dataSource(String product, String tag, List<String> events) {
        return (DataSource) proxy(DataSource.class, (p, method, args) -> {
            if (method.getName().equals("getConnection")) {
                return connection(product, tag, events);
            }
            return defaultFor(method.getReturnType());
        });
    }

    /**
     * Makes a provider over such connections that counts the releases.
     *
     * @param product the product name the metadata reports
     * @param events the list that receives the events
     * @return the provider
     */
    public static JdbcConnectionProvider provider(String product, List<String> events) {
        Connection connection = connection(product, "p", events);
        return new JdbcConnectionProvider() {
            @Override
            public Connection acquire() {
                return connection;
            }

            @Override
            public void release(Connection released) {
                events.add("release");
            }
        };
    }

    /**
     * Makes a connection that reports a product name.
     *
     * @param product the product name the metadata reports
     * @param tag the prefix of every recorded event
     * @param events the list that receives the events
     * @return the connection
     */
    public static Connection connection(String product, String tag, List<String> events) {
        DatabaseMetaData metaData = (DatabaseMetaData) proxy(DatabaseMetaData.class, (p, method, args) -> {
            switch (method.getName()) {
                case "getDatabaseProductName":
                    return product;
                case "getDatabaseProductVersion":
                    return "1";
                default:
                    return defaultFor(method.getReturnType());
            }
        });
        return (Connection) proxy(Connection.class, (p, method, args) -> {
            switch (method.getName()) {
                case "getMetaData":
                    return metaData;
                case "getAutoCommit":
                    return Boolean.TRUE;
                case "prepareStatement":
                    return statement(tag, events);
                default:
                    return defaultFor(method.getReturnType());
            }
        });
    }

    private static PreparedStatement statement(String tag, List<String> events) {
        ResultSetMetaData columns = (ResultSetMetaData) proxy(ResultSetMetaData.class,
                (p, method, args) -> defaultFor(method.getReturnType()));
        ResultSet rows = (ResultSet) proxy(ResultSet.class, (p, method, args) ->
                method.getName().equals("getMetaData") ? columns : defaultFor(method.getReturnType()));
        return (PreparedStatement) proxy(PreparedStatement.class, (p, method, args) -> {
            switch (method.getName()) {
                case "setNull":
                    events.add(tag + ":setNull " + args[1]);
                    return null;
                case "executeQuery":
                    return rows;
                default:
                    return defaultFor(method.getReturnType());
            }
        });
    }
}
