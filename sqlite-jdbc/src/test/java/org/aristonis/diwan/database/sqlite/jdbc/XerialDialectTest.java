// --- about start ---
// desc: Tests the xerial SQLite dialect: its name, capabilities, script splitting, stored text,
//   commit flow, settings, and how the service loader finds its provider.
// --- about end ---
package org.aristonis.diwan.database.sqlite.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.ServiceLoader;
import org.aristonis.diwan.database.driver.DriverCapability;
import org.aristonis.diwan.database.jdbc.spi.GenericJdbcDialect;
import org.aristonis.diwan.database.jdbc.spi.JdbcDialect;
import org.aristonis.diwan.database.jdbc.spi.JdbcDialectProvider;
import org.aristonis.diwan.database.jdbc.spi.JdbcDialects;
import org.aristonis.diwan.database.sqlite.SQLiteText;
import org.junit.jupiter.api.Test;

class XerialDialectTest {

    private static final XerialDialect DIALECT = XerialDialect.INSTANCE;

    private static XerialDialect.Provider loadedProvider() {
        for (JdbcDialectProvider provider : ServiceLoader.load(JdbcDialectProvider.class)) {
            if (provider instanceof XerialDialect.Provider) {
                return (XerialDialect.Provider) provider;
            }
        }
        return null;
    }

    @Test
    void theNameIsSqlite() {
        assertEquals("sqlite", DIALECT.name());
    }

    @Test
    void theCapabilitiesAreSavepointReleaseAndTransactionalDdlOnly() {
        assertEquals(EnumSet.of(DriverCapability.SAVEPOINT_RELEASE, DriverCapability.TRANSACTIONAL_DDL),
                DIALECT.capabilities());
        assertFalse(DIALECT.capabilities().contains(DriverCapability.STREAMS_IN_TRANSACTION));
    }

    @Test
    void theCapabilitiesCannotBeChanged() {
        assertThrows(UnsupportedOperationException.class,
                () -> DIALECT.capabilities().add(DriverCapability.STREAMS_IN_TRANSACTION));
    }

    @Test
    void aScriptIsSplitIntoItsStatements() {
        assertEquals(Arrays.asList("select 1", "select 2"), DIALECT.splitScript("select 1; select 2;"));
        assertEquals(Collections.singletonList("select 1; select 2;"),
                GenericJdbcDialect.INSTANCE.splitScript("select 1; select 2;"));
    }

    @Test
    void storedTextIsTheSharedSqliteText() {
        BigDecimal decimal = new BigDecimal("12.50");

        assertEquals("12.50", DIALECT.storedValue(decimal));
        assertEquals(SQLiteText.toStorage(decimal), DIALECT.storedValue(decimal));
        assertEquals("plain", DIALECT.storedValue("plain"));
    }

    @Test
    void temporalTypesAreNotReadAndNumericColumnsAreNotMarked() {
        assertFalse(DIALECT.readsTemporalTypes());
        assertFalse(DIALECT.isExactNumeric("NUMERIC"));
    }

    @Test
    void theCommitSwitchesAutoCommit() {
        assertTrue(DIALECT.commitsBySwitchingAutoCommit());
        assertFalse(GenericJdbcDialect.INSTANCE.commitsBySwitchingAutoCommit());
    }

    @Test
    void theLockWaitAndTransactionSettingsArePresent() {
        assertTrue(DIALECT.lockWait().isPresent());
        assertInstanceOf(SqlitePragmaLockWait.class, DIALECT.lockWait().orElseThrow());
        assertInstanceOf(SqliteQueryOnly.class, DIALECT.transactionSettings().orElseThrow());
        assertTrue(GenericJdbcDialect.INSTANCE.transactionSettings().isEmpty());
    }

    @Test
    void theFailureRulesAreTheXerialRules() {
        assertInstanceOf(XerialFailures.class, DIALECT.failures());
        assertEquals("SQLITE_BUSY", DIALECT.failures().codeName(5).orElseThrow());
    }

    @Test
    void theDialectBindsNothingOfItsOwnAndHasNoForeignTransaction() throws SQLException {
        List<String> calls = new ArrayList<>();
        PreparedStatement statement = (PreparedStatement) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {PreparedStatement.class}, (proxy, method, args) -> {
                    calls.add(method.getName());
                    return null;
                });
        Connection manual = (Connection) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {Connection.class}, (proxy, method, args) -> Boolean.FALSE);

        assertFalse(DIALECT.bindOwn(statement, 1, null));
        assertFalse(DIALECT.hasForeignTransaction(manual));
        assertTrue(calls.isEmpty());
    }

    @Test
    void theServiceLoaderFindsTheProvider() {
        assertNotNull(loadedProvider());
    }

    @Test
    void theProviderHasAPublicNoArgumentConstructor() throws NoSuchMethodException {
        Constructor<XerialDialect.Provider> constructor = XerialDialect.Provider.class.getConstructor();

        assertTrue(Modifier.isPublic(constructor.getModifiers()));
        assertTrue(Modifier.isPublic(XerialDialect.Provider.class.getModifiers()));
    }

    @Test
    void theProviderServesTheSharedInstance() {
        assertSame(DIALECT, new XerialDialect.Provider().dialect());
    }

    @Test
    void theProviderSupportsTheSqliteNamesAndNoOthers() {
        XerialDialect.Provider provider = new XerialDialect.Provider();

        assertTrue(provider.supports("sqlite"));
        assertTrue(provider.supports("sqlite 3.45"));
        assertFalse(provider.supports("postgresql"));
        assertFalse(provider.supports("sqlite3"));
        assertFalse(provider.supports("sqlitex"));
        assertFalse(provider.supports(""));
    }

    @Test
    void aRegistryOverTheLoadedProvidersServesTheDialectForTheSqliteProductNames() {
        JdbcDialects registry = JdbcDialects.create(Collections.<JdbcDialectProvider>emptyList(),
                ServiceLoader.load(JdbcDialectProvider.class));

        assertSame(DIALECT, registry.find("SQLite"));
        assertSame(DIALECT, registry.find("SQLite 3.45"));
        assertSame(GenericJdbcDialect.INSTANCE, registry.find("sqlite3"));
        assertSame(GenericJdbcDialect.INSTANCE, registry.find("sqlitex"));
    }

    @Test
    void theRegistryAnswersWithTheDialectCapabilities() {
        JdbcDialect found = JdbcDialects.create(Collections.<JdbcDialectProvider>emptyList(),
                ServiceLoader.load(JdbcDialectProvider.class)).findLenient("SQLite");

        assertTrue(found.capabilities().contains(DriverCapability.SAVEPOINT_RELEASE));
        assertTrue(found.capabilities().contains(DriverCapability.TRANSACTIONAL_DDL));
    }
}
