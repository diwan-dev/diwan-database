// --- about start ---
// desc: Tests the reflective read of the PostgreSQL driver's transaction state: a failing driver
//   is translated, and the lookup uses the connection's own class loader.
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** How the reflective transaction-state read behaves when the driver fails or comes from another loader. */
class PostgresTransactionStateTest {

    private static final String STAND_IN_CONNECTION = "org.postgresql.core.BaseConnection";
    private static final String STAND_IN_STATE = "org.postgresql.core.TransactionState";

    @TempDir
    Path directory;

    private URLClassLoader isolated;

    @AfterEach
    void closeTheLoader() throws IOException {
        if (isolated != null) {
            isolated.close();
        }
    }

    private static Connection failingWith(SQLException failure) {
        return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                new Class<?>[] {Connection.class}, (proxy, method, args) -> {
                    if (method.getName().equals("isWrapperFor")) {
                        throw failure;
                    }
                    return null;
                });
    }

    // Compiles stand-ins of the driver's connection interface and state enum, and loads them in a
    // loader whose parent holds no driver class, so only this loader can see them.
    private URLClassLoader loaderWithStandIns() throws IOException {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        assumeTrue(compiler != null, "no system Java compiler");
        Path sources = Files.createDirectories(directory.resolve("src/org/postgresql/core"));
        Path classes = Files.createDirectories(directory.resolve("classes"));
        Path state = sources.resolve("TransactionState.java");
        Path base = sources.resolve("BaseConnection.java");
        Files.write(state, ("package org.postgresql.core;\n"
                + "public enum TransactionState { IDLE, OPEN, FAILED }\n").getBytes(StandardCharsets.UTF_8));
        Files.write(base, ("package org.postgresql.core;\n"
                + "public interface BaseConnection extends java.sql.Connection {\n"
                + "    TransactionState getTransactionState();\n"
                + "}\n").getBytes(StandardCharsets.UTF_8));
        int result = compiler.run(null, null, null, "-d", classes.toString(), state.toString(), base.toString());
        assertEquals(0, result, "the stand-in driver classes must compile");
        isolated = new URLClassLoader(new URL[] {classes.toUri().toURL()}, ClassLoader.getPlatformClassLoader());
        return isolated;
    }

    // A connection of the stand-in interface, answering the wrapper calls and the state read.
    private static Connection standInConnection(ClassLoader loader, String stateName, RuntimeException failure)
            throws ClassNotFoundException {
        Class<?> connectionType = loader.loadClass(STAND_IN_CONNECTION);
        Class<?> stateType = loader.loadClass(STAND_IN_STATE);
        return (Connection) Proxy.newProxyInstance(loader, new Class<?>[] {connectionType},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "isWrapperFor":
                            return ((Class<?>) args[0]).isInstance(proxy);
                        case "unwrap":
                            return ((Class<?>) args[0]).cast(proxy);
                        case "getTransactionState":
                            if (failure != null) {
                                throw failure;
                            }
                            return stateOf(stateType, stateName);
                        default:
                            return null;
                    }
                });
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object stateOf(Class<?> stateType, String name) {
        return Enum.valueOf((Class<? extends Enum>) stateType, name);
    }

    @Test
    void anSqlFailureIsTranslatedWithItsKindsAndKeptAsCause() {
        SQLException lost = new SQLException("connection closed", "08006");

        DriverException failure = assertThrows(DriverException.class,
                () -> PostgresTransactionState.isActive(failingWith(lost)));

        assertTrue(failure.kinds().contains(DriverFailureKind.CONNECTION_LOST), failure.kinds().toString());
        assertInstanceOf(SQLException.class, failure.getCause());
        assertEquals(lost, failure.getCause());
    }

    @Test
    void aShutdownStateFromTheDriverIsTranslatedByThePostgresRules() {
        SQLException starting = new SQLException("the database system is starting up", "57P03");

        DriverException failure = assertThrows(DriverException.class,
                () -> PostgresTransactionState.isActive(failingWith(starting)));

        assertTrue(failure.kinds().contains(DriverFailureKind.CONNECTION_LOST), failure.kinds().toString());
    }

    @Test
    void anOpenTransactionOfADriverFromAnotherLoaderIsActive() throws Exception {
        Connection connection = standInConnection(loaderWithStandIns(), "OPEN", null);

        assertTrue(PostgresTransactionState.isActive(connection));
    }

    @Test
    void aFailedTransactionOfADriverFromAnotherLoaderIsActive() throws Exception {
        Connection connection = standInConnection(loaderWithStandIns(), "FAILED", null);

        assertTrue(PostgresTransactionState.isActive(connection));
    }

    @Test
    void anIdleStateOfADriverFromAnotherLoaderIsNotActive() throws Exception {
        Connection connection = standInConnection(loaderWithStandIns(), "IDLE", null);

        assertFalse(PostgresTransactionState.isActive(connection));
    }

    @Test
    void aFailingStateReadIsReportedWithNoKindAndTheReflectiveCause() throws Exception {
        Connection connection = standInConnection(loaderWithStandIns(), "OPEN", new IllegalStateException("closed"));

        DriverException failure = assertThrows(DriverException.class, () -> PostgresTransactionState.isActive(connection));

        assertTrue(failure.kinds().isEmpty(), failure.kinds().toString());
        assertInstanceOf(InvocationTargetException.class, failure.getCause());
    }

    @Test
    void aConnectionWhoseLoaderHasNoDriverClassIsNotActive() throws Exception {
        isolated = new URLClassLoader(new URL[0], ClassLoader.getPlatformClassLoader());
        Connection connection = (Connection) Proxy.newProxyInstance(isolated, new Class<?>[] {Connection.class},
                (proxy, method, args) -> method.getName().equals("isWrapperFor") ? Boolean.FALSE : null);

        assertFalse(PostgresTransactionState.isActive(connection));
    }

    @Test
    void aConnectionThatDoesNotWrapTheDriverClassIsNotActive() {
        Connection connection = (Connection) Proxy.newProxyInstance(PostgresTransactionStateTest.class.getClassLoader(),
                new Class<?>[] {Connection.class},
                (proxy, method, args) -> method.getName().equals("isWrapperFor") ? Boolean.FALSE : null);

        assertFalse(PostgresTransactionState.isActive(connection));
    }
}
