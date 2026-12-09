// --- about start ---
// desc: Tests the connection builder: defaults, required name and driver, and thread binding.
// --- about end ---
package org.aristonis.diwan.database;

import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.List;
import javax.sql.DataSource;
import org.aristonis.diwan.database.driver.Driver;
import org.aristonis.diwan.database.driver.DriverCapability;
import org.aristonis.diwan.database.driver.DriverInfo;
import org.aristonis.diwan.database.driver.DriverSession;
import org.junit.jupiter.api.Test;

class ConnectionBuilderTest {

    private static final Driver NO_SESSIONS = new Driver() {
        @Override
        public DriverSession open() {
            throw new AssertionError("a builder must not open a session");
        }

        @Override
        public DriverInfo info() {
            return new DriverInfo("none", "0", EnumSet.noneOf(DriverCapability.class));
        }
    };

    @Test
    void buildsAConnectionWithItsNameAndAnEmptyPrefixByDefault() {
        Connection connection = Connection.builder().name("main").driver(NO_SESSIONS).build();

        assertEquals("main", connection.getName());
        assertEquals("", connection.getTablePrefix());
        assertEquals(0, connection.transactionLevel());
    }

    @Test
    void keepsTheConfiguredTablePrefix() {
        Connection connection = Connection.builder().name("main").driver(NO_SESSIONS).tablePrefix("app_").build();

        assertEquals("app_", connection.getTablePrefix());
    }

    @Test
    void refusesToBuildWithoutAName() {
        ConnectionBuilder builder = Connection.builder().driver(NO_SESSIONS);

        assertEquals(DiwanDatabaseErrorCode.CONNECTION_NAME_REQUIRED, assertThrows(DiwanDatabaseException.class, builder::build).errorCode());
    }

    @Test
    void refusesToBuildWithoutADriver() {
        ConnectionBuilder builder = Connection.builder().name("main");

        assertEquals(DiwanDatabaseErrorCode.DRIVER_SOURCE_REQUIRED, assertThrows(DiwanDatabaseException.class, builder::build).errorCode());
    }

    @Test
    void refusesASecondDriverSource() {
        ConnectionBuilder builder = Connection.builder().name("main").driver(NO_SESSIONS);

        assertEquals(DiwanDatabaseErrorCode.DRIVER_SOURCE_ALREADY_SET, assertThrows(DiwanDatabaseException.class, () -> builder.driver(NO_SESSIONS)).errorCode());
    }

    @Test
    void refusesNullSettings() {
        ConnectionBuilder builder = Connection.builder();

        assertThrows(NullPointerException.class, () -> builder.name(null));
        assertThrows(NullPointerException.class, () -> builder.driver(null));
        assertThrows(NullPointerException.class, () -> builder.tablePrefix(null));
        assertThrows(NullPointerException.class, () -> builder.onCleanupFailure(null));
    }

    @Test
    void refusesABlankName() {
        assertEquals(DiwanDatabaseErrorCode.INVALID_CONNECTION_NAME, assertThrows(DiwanDatabaseException.class, () -> Connection.builder().name(" ")).errorCode());
    }

    @Test
    void returnsTheSameBuilderWhenSettingThreadBinding() {
        ConnectionBuilder builder = Connection.builder();

        assertSame(builder, builder.threadBoundTransactions(false));
        assertSame(builder, builder.threadBoundTransactions(true));
    }

    @Test
    void bindsTheCallingThreadToItsRootTransactionByDefault() {
        FakeDriver driver = new FakeDriver();
        Connection connection = Connection.builder().name("main").driver(driver).build();

        connection.transaction(tx -> connection.insert("insert into audit values (1)"));

        assertEquals(1, driver.sessionsOpened());
        assertEquals(0, driver.openSessions());
    }

    @Test
    void refusesARootCallInsideItsTransactionWhenThreadBindingIsSwitchedOff() {
        FakeDriver driver = new FakeDriver();
        Connection connection = Connection.builder().name("main").driver(driver)
                .threadBoundTransactions(false).build();

        assertEquals(DiwanDatabaseErrorCode.ROOT_CONNECTION_IN_TRANSACTION,
                assertThrows(DiwanDatabaseException.class, 
                () -> connection.transaction(tx -> connection.insert("insert into audit values (1)"))).errorCode());
        assertEquals(0, driver.openSessions());
    }

    @Test
    void refusesASecondReadDriverSource() {
        ConnectionBuilder builder = Connection.builder().name("main").readDriver(new FakeDriver());

        DiwanDatabaseException failure = assertThrows(DiwanDatabaseException.class,
                () -> builder.readDriver(new FakeDriver()));
        assertEquals(DiwanDatabaseErrorCode.DRIVER_SOURCE_ALREADY_SET, failure.errorCode());
        assertEquals("diwan.database.DRIVER_SOURCE_ALREADY_SET: a read driver source is already set",
                failure.getMessage());
    }

    @Test
    void refusesAReadDataSourceAfterAReadDriver() {
        ConnectionBuilder builder = Connection.builder().name("main").readDriver(new FakeDriver());

        DiwanDatabaseException failure = assertThrows(DiwanDatabaseException.class,
                () -> builder.readDataSource(unusedDataSource()));
        assertEquals(DiwanDatabaseErrorCode.DRIVER_SOURCE_ALREADY_SET, failure.errorCode());
        assertEquals("diwan.database.DRIVER_SOURCE_ALREADY_SET: a read driver source is already set",
                failure.getMessage());
    }

    @Test
    void refusesToBuildWithOnlyAReadDriver() {
        ConnectionBuilder builder = Connection.builder().name("main").readDriver(new FakeDriver());

        DiwanDatabaseException failure = assertThrows(DiwanDatabaseException.class, builder::build);
        assertEquals(DiwanDatabaseErrorCode.DRIVER_SOURCE_REQUIRED, failure.errorCode());
        assertEquals("diwan.database.DRIVER_SOURCE_REQUIRED: a driver source is required", failure.getMessage());
    }

    @Test
    void buildingWithWriteAndReadDriversOpensNoSession() {
        FakeDriver writeDriver = new FakeDriver();
        FakeDriver readDriver = new FakeDriver();
        Connection connection = Connection.builder().name("main").driver(writeDriver).readDriver(readDriver).build();

        assertEquals("main", connection.getName());
        assertEquals(List.of(), writeDriver.calls());
        assertEquals(List.of(), readDriver.calls());
    }

    private static DataSource unusedDataSource() {
        Class<?>[] interfaces = {DataSource.class};
        return (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(), interfaces,
                (proxy, method, args) -> {
                    throw new AssertionError("a builder must not use the data source");
                });
    }
}
