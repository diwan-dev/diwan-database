// --- about start ---
// desc: Tests how the JDBC adapter picks and applies a dialect: the name in the description, an
//   explicit dialect, the fail-fast lookup, the facade, and the optional hooks.
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.aristonis.diwan.database.driver.DriverCapability;
import org.aristonis.diwan.database.driver.DriverInfo;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.exception.DriverException;
import org.aristonis.diwan.database.jdbc.spi.GenericJdbcDialect;
import org.aristonis.diwan.database.jdbc.spi.JdbcDialect;
import org.aristonis.diwan.database.jdbc.spi.JdbcDialects;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class JdbcDialectWiringTest {

    private final List<String> events = Collections.synchronizedList(new ArrayList<String>());

    @ParameterizedTest
    @CsvSource({"SQLite,sqlite", "SQLite 3.46.0,sqlite", "H2,generic", "'',generic"})
    void theDescriptionNamesTheDialectOfTheProduct(String product, String dialect) {
        DriverInfo info = new JdbcDriver(FakeJdbcSource.provider(product, events)).info();

        assertEquals(dialect, info.dialect());
        assertEquals(product, info.databaseName());
    }

    @Test
    void aRegistryThatServesTheProductNamesItsDialectInTheDescription() {
        DriverInfo info = new JdbcDriver(FakeJdbcSource.provider(HookTestDialect.PRODUCT, events),
                HookTestDialect::registry).info();

        assertEquals("hooked", info.dialect());
        assertEquals(HookTestDialect.PRODUCT, info.databaseName());
    }

    @Test
    void aHookedDialectAndSqliteKeepTheirCapabilities() {
        DriverInfo hooked = new JdbcDriver(FakeJdbcSource.provider(HookTestDialect.PRODUCT, events),
                HookTestDialect::registry).info();
        DriverInfo sqlite = new JdbcDriver(FakeJdbcSource.provider("SQLite", events)).info();

        assertTrue(hooked.supports(DriverCapability.STREAMS_IN_TRANSACTION));
        assertTrue(hooked.supports(DriverCapability.ERROR_ABORTS_TRANSACTION));
        assertTrue(sqlite.supports(DriverCapability.TRANSACTIONAL_DDL));
        assertFalse(sqlite.supports(DriverCapability.STREAMS_IN_TRANSACTION));
    }

    @Test
    void anExplicitDialectBeatsTheProductName() {
        DriverInfo info = new JdbcDriver(FakeJdbcSource.provider("PostgreSQL", events),
                GenericJdbcDialect.INSTANCE).info();

        assertEquals("generic", info.dialect());
        assertEquals("PostgreSQL", info.databaseName());
        assertTrue(info.capabilities().isEmpty());
    }

    @Test
    void aSupportedProductWithoutItsProviderFailsFastOnInfoAndReleasesTheConnection() {
        JdbcDriver driver = new JdbcDriver(FakeJdbcSource.provider("PostgreSQL", events),
                () -> JdbcDialects.create(List.of(), List.of()));

        DiwanDatabaseException failure = assertThrows(DiwanDatabaseException.class, driver::info);

        assertEquals(DiwanDatabaseErrorCode.DIALECT_MODULE_MISSING, failure.errorCode());
        assertEquals(List.of("release"), events);
    }

    @Test
    void thePostgreSqlProductFailsFastOnInfoWithTheCoreRegistryAndNamesTheModule() {
        JdbcDriver driver = new JdbcDriver(FakeJdbcSource.provider("PostgreSQL", events));

        DiwanDatabaseException failure = assertThrows(DiwanDatabaseException.class, driver::info);

        assertEquals(DiwanDatabaseErrorCode.DIALECT_MODULE_MISSING, failure.errorCode());
        assertEquals("diwan-database-pgsql", failure.context().get("artifact"));
        assertEquals(List.of("release"), events);
    }

    @Test
    void thePostgreSqlProductFailsFastOnTheFirstSessionWithTheCoreRegistryAndNamesTheModule() {
        JdbcDriver driver = new JdbcDriver(FakeJdbcSource.provider("PostgreSQL", events));

        DiwanDatabaseException failure = assertThrows(DiwanDatabaseException.class, driver::open);

        assertEquals(DiwanDatabaseErrorCode.DIALECT_MODULE_MISSING, failure.errorCode());
        assertEquals("diwan-database-pgsql", failure.context().get("artifact"));
        assertEquals(List.of("release"), events);
    }

    @Test
    void anExplicitDialectLetsThePostgreSqlProductOpenWithoutTheModule() {
        JdbcDriver driver = new JdbcDriver(FakeJdbcSource.provider("PostgreSQL", events),
                GenericJdbcDialect.INSTANCE);

        assertDoesNotThrow(() -> driver.open().close());
        assertEquals("generic", driver.info().dialect());
    }

    @Test
    void aSupportedProductWithoutItsProviderFailsFastOnTheFirstSession() {
        JdbcDriver driver = new JdbcDriver(FakeJdbcSource.provider("SQLite", events),
                () -> JdbcDialects.create(List.of(), List.of()));

        DiwanDatabaseException failure = assertThrows(DiwanDatabaseException.class, driver::open);

        assertEquals(DiwanDatabaseErrorCode.DIALECT_MODULE_MISSING, failure.errorCode());
        assertEquals("diwan-database-sqlite-jdbc", failure.context().get("artifact"));
        assertEquals(List.of("release"), events);
    }

    @Test
    void anExplicitDialectSkipsTheLookup() {
        JdbcDriver driver = new JdbcDriver(FakeJdbcSource.provider("PostgreSQL", events),
                GenericJdbcDialect.INSTANCE);

        assertEquals("generic", driver.info().dialect());
    }

    @Test
    void theFacadeKeepsItsResultsForSqliteAndNoProduct() {
        assertTrue(translate(null, 2067, "SQLite").isUniqueViolation());
        assertTrue(translate(null, 5, "SQLite").isConcurrencyFailure());
        assertTrue(translate("23505", 0, null).isUniqueViolation());
        assertTrue(translate("40001", 0, null).isConcurrencyFailure());
        assertFalse(translate(null, 2067, null).isUniqueViolation());
        assertEquals("23505", translate("23505", 0, null).sqlState().orElseThrow());
    }

    private static DriverException translate(String state, int code, String product) {
        return JdbcFailures.translate(new SQLException("raw", state, code), product);
    }

    @Test
    void theGenericDialectDoesNotSplitAScript() {
        assertEquals(List.of("select 1; select 2;"), GenericJdbcDialect.INSTANCE.splitScript("select 1; select 2;"));
    }

    @ParameterizedTest
    @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void aNonFiniteNumberIsRefusedWithoutItsValueWhateverTheDialect(double value) {
        Connection connection = FakeJdbcSource.connection("H2", "t", events);

        for (JdbcDialect dialect : List.of(GenericJdbcDialect.INSTANCE, HookTestDialect.INSTANCE)) {
            DiwanDatabaseException failure = assertThrows(DiwanDatabaseException.class,
                    () -> JdbcStatements.prepare(connection, dialect, "select ?", List.of(1, value)));

            assertEquals(DiwanDatabaseErrorCode.NON_FINITE_BINDING, failure.errorCode());
            assertTrue(failure.getMessage().contains("2"));
            assertFalse(failure.getMessage().contains("NaN"));
            assertFalse(failure.getMessage().contains("Infinity"));
        }
    }

    @Test
    void anArrayElementThatTheDialectWrapsIsReadAsItsText() throws SQLException {
        java.sql.Array array = (java.sql.Array) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {java.sql.Array.class}, (proxy, method, args) ->
                        method.getName().equals("getArray")
                                ? new Object[] {new HookTestDialect.HookValue("{\"a\":1}"), null}
                                : null);

        Object read = JdbcValues.read(array, HookTestDialect.INSTANCE);

        assertEquals(java.util.Arrays.asList("{\"a\":1}", null), read);
    }

    @Test
    void aWrappedValueIsReadAsItsTextOnlyByTheDialectThatKnowsIt() throws SQLException {
        HookTestDialect.HookValue value = new HookTestDialect.HookValue("inet");

        assertEquals("inet", JdbcValues.read(value, HookTestDialect.INSTANCE));
        assertSame(value, JdbcValues.read(value, GenericJdbcDialect.INSTANCE));
    }

    @Test
    void theOtherDialectsDoNotCommitBySwitchingAutoCommit() {
        assertFalse(HookTestDialect.INSTANCE.commitsBySwitchingAutoCommit());
        assertFalse(GenericJdbcDialect.INSTANCE.commitsBySwitchingAutoCommit());
    }

    @Test
    void aHookedDialectReadsTemporalTypesAndMarksNumericColumns() {
        assertTrue(HookTestDialect.INSTANCE.readsTemporalTypes());
        assertTrue(HookTestDialect.INSTANCE.isExactNumeric("NUMERIC"));
    }

    @Test
    void aHookedDialectBindsANullAndATextUntypedAndNothingElse() throws SQLException {
        List<String> bound = new ArrayList<>();
        PreparedStatement statement = (PreparedStatement) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {PreparedStatement.class}, (proxy, method, args) -> {
                    bound.add(method.getName() + " " + args[1] + (args.length > 2 ? " " + args[2] : ""));
                    return null;
                });

        assertTrue(HookTestDialect.INSTANCE.bindOwn(statement, 1, null));
        assertTrue(HookTestDialect.INSTANCE.bindOwn(statement, 2, "x"));
        assertFalse(HookTestDialect.INSTANCE.bindOwn(statement, 3, 5));

        assertEquals(List.of("setNull " + Types.OTHER, "setObject x " + Types.OTHER), bound);
    }

    @Test
    void onlyADialectWithTheHookAsksTheDriverForAForeignTransaction() throws SQLException {
        Connection connection = FakeJdbcSource.connection(HookTestDialect.PRODUCT, "t", events);
        Connection manual = (Connection) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {Connection.class}, (proxy, method, args) -> Boolean.FALSE);

        assertFalse(HookTestDialect.INSTANCE.hasForeignTransaction(connection));
        assertTrue(HookTestDialect.INSTANCE.hasForeignTransaction(manual));
        assertFalse(GenericJdbcDialect.INSTANCE.hasForeignTransaction(manual));
    }
}
