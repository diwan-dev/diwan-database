// --- about start ---
// desc: Tests that the handle of a single shared connection passes each call on while it is open
//   and refuses it once closed.
// --- about end ---
package org.aristonis.diwan.database.sqlite.jdbc;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.Savepoint;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class SingleConnectionHandleTest {

    private static final long TIMEOUT_MILLIS = 100;
    // JDBC lets a closed connection answer these instead of failing.
    private static final Set<String> ALLOWED_WHEN_CLOSED = Set.of("close", "isClosed", "isValid", "abort");
    // The handle answers these itself, so nothing reaches the real connection.
    private static final Set<String> ANSWERED_BY_THE_HANDLE = Set.of(
            "setSchema", "getSchema", "setNetworkTimeout", "getNetworkTimeout");

    private final RecordingConnection real = new RecordingConnection();
    private final SingleConnectionDataSource source =
            new SingleConnectionDataSource("mem", real.connection(), TIMEOUT_MILLIS);

    static Stream<Method> callsThatFailWhenClosed() {
        // unwrap and isWrapperFor answer for the handle's own type even when it is closed; the
        // sample argument is another type, so they go to the real connection like the rest.
        return Arrays.stream(Connection.class.getMethods())
                .filter(method -> Modifier.isAbstract(method.getModifiers()))
                .filter(method -> !ALLOWED_WHEN_CLOSED.contains(method.getName()));
    }

    static Stream<Method> forwardedCalls() {
        return callsThatFailWhenClosed()
                .filter(method -> !ANSWERED_BY_THE_HANDLE.contains(method.getName()));
    }

    @ParameterizedTest
    @MethodSource("forwardedCalls")
    void anOpenHandlePassesTheCallOnWithItsArguments(Method method) throws Exception {
        Connection handle = source.getConnection();
        Object[] arguments = argumentsOf(method);
        real.calls.clear();

        method.invoke(handle, arguments);

        assertEquals(1, real.calls.size());
        assertEquals(method, real.calls.get(0).method);
        assertArrayEquals(arguments, real.calls.get(0).arguments);
    }

    @ParameterizedTest
    @MethodSource("callsThatFailWhenClosed")
    void aClosedHandleRefusesTheCallAndNeverTouchesTheRealConnection(Method method) throws Exception {
        Connection handle = source.getConnection();
        Object[] arguments = argumentsOf(method);
        handle.close();
        real.calls.clear();

        InvocationTargetException thrown =
                assertThrows(InvocationTargetException.class, () -> method.invoke(handle, arguments));

        SQLException error = assertInstanceOf(SQLException.class, thrown.getCause());
        assertEquals("The session on in-memory SQLite database [mem] is closed", error.getMessage());
        assertTrue(real.calls.isEmpty());
    }

    @Test
    void theHandleRefusesASchemaAndANetworkTimeout() throws SQLException {
        Connection handle = source.getConnection();

        assertThrows(SQLFeatureNotSupportedException.class, () -> handle.setSchema("main"));
        assertThrows(SQLFeatureNotSupportedException.class,
                () -> handle.setNetworkTimeout(Runnable::run, 1));
        assertNull(handle.getSchema());
        assertEquals(0, handle.getNetworkTimeout());
    }

    @Test
    void anOpenHandleGivesTheValidityOfTheRealConnection() throws SQLException {
        Connection handle = source.getConnection();

        assertTrue(handle.isValid(1));
    }

    @Test
    void theHandleUnwrapsToItself() throws SQLException {
        Connection handle = source.getConnection();

        assertSame(handle, handle.unwrap(Connection.class));
        assertTrue(handle.isWrapperFor(Connection.class));
    }

    @Test
    void abortingTheHandleGivesTheConnectionToTheNextSession() throws SQLException {
        Connection handle = source.getConnection();

        handle.abort(Runnable::run);

        assertTrue(handle.isClosed());
        assertFalse(handle.isValid(1));
        assertFalse(source.getConnection().isClosed());
    }

    @Test
    void theSourceHasNoLogWriterLoginTimeoutOrParentLogger() throws SQLException {
        assertNull(source.getLogWriter());
        assertEquals(0, source.getLoginTimeout());
        assertThrows(SQLFeatureNotSupportedException.class, () -> source.setLogWriter(null));
        assertThrows(SQLFeatureNotSupportedException.class, () -> source.setLoginTimeout(1));
        assertThrows(SQLFeatureNotSupportedException.class, source::getParentLogger);
    }

    @Test
    void theSourceUnwrapsOnlyToItsOwnTypes() throws SQLException {
        assertSame(source, source.unwrap(SingleConnectionDataSource.class));
        assertTrue(source.isWrapperFor(SingleConnectionDataSource.class));
        assertFalse(source.isWrapperFor(Connection.class));
        assertThrows(SQLException.class, () -> source.unwrap(Connection.class));
    }

    // Numbers count up, so two arguments passed on in the wrong order are seen.
    private static Object[] argumentsOf(Method method) {
        Class<?>[] types = method.getParameterTypes();
        Object[] arguments = new Object[types.length];
        for (int i = 0; i < types.length; i++) {
            arguments[i] = argument(types[i], i + 1);
        }
        return arguments;
    }

    private static Object argument(Class<?> type, int position) {
        if (type == int.class) {
            return position;
        }
        if (type == boolean.class) {
            return true;
        }
        if (type == String.class) {
            return "text" + position;
        }
        if (type == int[].class) {
            return new int[] {position};
        }
        if (type == String[].class || type == Object[].class) {
            return new String[] {"item" + position};
        }
        if (type == Map.class) {
            return Map.of();
        }
        if (type == Properties.class) {
            return new Properties();
        }
        if (type == Class.class) {
            return Runnable.class;
        }
        if (type == Executor.class) {
            return (Executor) Runnable::run;
        }
        if (type == Savepoint.class) {
            return Proxy.newProxyInstance(Savepoint.class.getClassLoader(), new Class<?>[] {Savepoint.class},
                    (proxy, method, arguments) -> method.getName().equals("equals")
                            ? (Object) (proxy == arguments[0]) : null);
        }
        throw new IllegalArgumentException("No sample argument for " + type);
    }

    /** A connection that records each call and returns an empty answer. */
    private static final class RecordingConnection {

        private final List<Call> calls = new ArrayList<>();

        Connection connection() {
            return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                    new Class<?>[] {Connection.class}, (proxy, method, arguments) -> {
                        calls.add(new Call(method, arguments == null ? new Object[0] : arguments));
                        return answer(method);
                    });
        }

        private static Object answer(Method method) {
            if (method.getReturnType() == boolean.class) {
                // Auto-commit is on, so closing the handle has no transaction to undo.
                return method.getName().equals("getAutoCommit") || method.getName().equals("isValid");
            }
            return method.getReturnType() == int.class ? (Object) 0 : null;
        }
    }

    private static final class Call {
        private final Method method;
        private final Object[] arguments;

        Call(Method method, Object[] arguments) {
            this.method = method;
            this.arguments = arguments;
        }
    }
}
