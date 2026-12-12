// --- about start ---
// desc: Tests the connection builder dialect setting: any call order, both sides, and the refusal
//   for a driver that is not built from a JDBC source.
// --- about end ---
package org.aristonis.diwan.database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import org.aristonis.diwan.database.driver.Driver;
import org.aristonis.diwan.database.driver.DriverCapability;
import org.aristonis.diwan.database.driver.DriverInfo;
import org.aristonis.diwan.database.driver.DriverSession;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.jdbc.FakeJdbcSource;
import org.aristonis.diwan.database.jdbc.spi.GenericJdbcDialect;
import org.junit.jupiter.api.Test;

class ConnectionBuilderDialectTest {

    private static final Driver NON_JDBC = new Driver() {
        @Override
        public DriverSession open() {
            throw new AssertionError("a builder must not open a session");
        }

        @Override
        public DriverInfo info() {
            return new DriverInfo("none", "0", EnumSet.noneOf(DriverCapability.class));
        }
    };

    private final List<String> events = Collections.synchronizedList(new ArrayList<String>());

    @Test
    void aDialectSetBeforeTheDataSourceApplies() {
        Connection connection = Connection.builder().name("main").dialect(GenericJdbcDialect.INSTANCE)
                .dataSource(FakeJdbcSource.dataSource("PostgreSQL", "write", events)).build();

        assertEquals("generic", connection.getDriverInfo().dialect());
    }

    @Test
    void aDialectSetAfterTheDataSourceApplies() {
        Connection connection = Connection.builder().name("main")
                .dataSource(FakeJdbcSource.dataSource("PostgreSQL", "write", events))
                .dialect(GenericJdbcDialect.INSTANCE).build();

        assertEquals("generic", connection.getDriverInfo().dialect());
    }

    @Test
    void withoutADialectTheProductNamePicksIt() {
        Connection connection = Connection.builder().name("main")
                .dataSource(FakeJdbcSource.dataSource("SQLite", "write", events)).build();

        assertEquals("sqlite", connection.getDriverInfo().dialect());
    }

    @Test
    void withoutADialectThePostgreSqlProductNeedsItsModule() {
        Connection connection = Connection.builder().name("main")
                .dataSource(FakeJdbcSource.dataSource("PostgreSQL", "write", events)).build();

        DiwanDatabaseException failure = assertThrows(DiwanDatabaseException.class, connection::getDriverInfo);

        assertEquals(DiwanDatabaseErrorCode.DIALECT_MODULE_MISSING, failure.errorCode());
        assertEquals("diwan-database-pgsql", failure.context().get("artifact"));
    }

    @Test
    void theReadSideGetsTheDialectInAnyOrder() {
        Connection before = Connection.builder().name("main").dialect(GenericJdbcDialect.INSTANCE)
                .dataSource(FakeJdbcSource.dataSource("PostgreSQL", "write", events))
                .readDataSource(FakeJdbcSource.dataSource("PostgreSQL", "readBefore", events)).build();
        Connection after = Connection.builder().name("main")
                .dataSource(FakeJdbcSource.dataSource("PostgreSQL", "write", events))
                .readDataSource(FakeJdbcSource.dataSource("PostgreSQL", "readAfter", events))
                .dialect(GenericJdbcDialect.INSTANCE).build();

        before.select("select ?", Collections.singletonList(null));
        after.select("select ?", Collections.singletonList(null));

        // The generic dialect binds a null as Types.NULL (0), not as Types.OTHER (1111).
        assertTrue(events.contains("readBefore:setNull 0"), events.toString());
        assertTrue(events.contains("readAfter:setNull 0"), events.toString());
    }

    @Test
    void theReadSideNeedsTheModuleOfItsProductWithoutADialect() {
        Connection connection = Connection.builder().name("main")
                .dataSource(FakeJdbcSource.dataSource("SQLite", "write", events))
                .readDataSource(FakeJdbcSource.dataSource("PostgreSQL", "read", events)).build();

        DiwanDatabaseException failure = assertThrows(DiwanDatabaseException.class,
                () -> connection.select("select ?", Collections.singletonList(null)));

        assertEquals(DiwanDatabaseErrorCode.DIALECT_MODULE_MISSING, failure.errorCode());
    }

    @Test
    void aDialectWithAWriteDriverThatIsNotJdbcFailsAtBuild() {
        ConnectionBuilder builder = Connection.builder().name("main").driver(NON_JDBC)
                .dialect(GenericJdbcDialect.INSTANCE);

        DiwanDatabaseException failure = assertThrows(DiwanDatabaseException.class, builder::build);

        assertEquals(DiwanDatabaseErrorCode.DIALECT_WITHOUT_JDBC_DRIVER, failure.errorCode());
    }

    @Test
    void aDialectWithAReadDriverThatIsNotJdbcFailsAtBuild() {
        ConnectionBuilder builder = Connection.builder().name("main")
                .dataSource(FakeJdbcSource.dataSource("PostgreSQL", "write", events))
                .readDriver(NON_JDBC).dialect(GenericJdbcDialect.INSTANCE);

        DiwanDatabaseException failure = assertThrows(DiwanDatabaseException.class, builder::build);

        assertEquals(DiwanDatabaseErrorCode.DIALECT_WITHOUT_JDBC_DRIVER, failure.errorCode());
    }

    @Test
    void aDriverStillCannotBeSetTwiceWhenOneSourceIsAJdbcSource() {
        ConnectionBuilder builder = Connection.builder()
                .dataSource(FakeJdbcSource.dataSource("PostgreSQL", "write", events));

        DiwanDatabaseException failure = assertThrows(DiwanDatabaseException.class,
                () -> builder.driver(NON_JDBC));

        assertEquals(DiwanDatabaseErrorCode.DRIVER_SOURCE_ALREADY_SET, failure.errorCode());
    }
}
