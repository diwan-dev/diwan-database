// --- about start ---
// desc: Tests the PostgreSQL dialect hooks without a server: name, capabilities, untyped binding,
//   numeric columns, PGobject reads, the foreign-transaction check and the provider.
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.ServiceLoader;
import org.aristonis.diwan.database.driver.DriverCapability;
import org.aristonis.diwan.database.jdbc.spi.JdbcDialect;
import org.aristonis.diwan.database.jdbc.spi.JdbcDialectProvider;
import org.aristonis.diwan.database.jdbc.spi.JdbcDialects;
import org.junit.jupiter.api.Test;
import org.postgresql.util.PGobject;

class PostgresDialectTest {

    private static final PostgresDialect DIALECT = PostgresDialect.INSTANCE;

    /** A driver value type that extends the driver's own PGobject. */
    public static final class JsonValue extends PGobject {
        private static final long serialVersionUID = 1L;
    }

    private static PGobject pgObject(String type, String value) throws SQLException {
        PGobject object = new PGobject();
        object.setType(type);
        object.setValue(value);
        return object;
    }

    private static PreparedStatement recording(List<String> calls) {
        return (PreparedStatement) Proxy.newProxyInstance(PostgresDialectTest.class.getClassLoader(),
                new Class<?>[] {PreparedStatement.class}, (proxy, method, args) -> {
                    StringBuilder call = new StringBuilder(method.getName());
                    for (Object arg : args) {
                        call.append(' ').append(arg);
                    }
                    calls.add(call.toString());
                    return null;
                });
    }

    @Test
    void itIsNamedPostgresql() {
        assertEquals("postgresql", DIALECT.name());
    }

    @Test
    void itReportsTheFourPostgresCapabilities() {
        assertEquals(EnumSet.of(DriverCapability.SAVEPOINT_RELEASE, DriverCapability.TRANSACTIONAL_DDL,
                DriverCapability.STREAMS_IN_TRANSACTION, DriverCapability.ERROR_ABORTS_TRANSACTION),
                DIALECT.capabilities());
    }

    @Test
    void theCapabilitiesCannotBeChanged() {
        assertThrows(UnsupportedOperationException.class, () -> DIALECT.capabilities().clear());
    }

    @Test
    void itHasItsLockWaitAndTransactionSettings() {
        assertTrue(DIALECT.lockWait().isPresent());
        assertInstanceOf(PostgresSetLocalLockWait.class, DIALECT.lockWait().get());
        assertInstanceOf(PostgresSetTransaction.class, DIALECT.transactionSettings().orElseThrow());
    }

    @Test
    void itHasItsFailureTranslator() {
        assertInstanceOf(PostgresFailureTranslator.class, DIALECT.failures());
    }

    @Test
    void itReadsTemporalTypesAndCommitsOnTheConnection() {
        assertTrue(DIALECT.readsTemporalTypes());
        assertFalse(DIALECT.commitsBySwitchingAutoCommit());
    }

    @Test
    void aNullIsBoundUntyped() throws SQLException {
        List<String> calls = new ArrayList<>();

        boolean isBound = DIALECT.bindOwn(recording(calls), 1, null);

        assertTrue(isBound);
        assertEquals(Collections.singletonList("setNull 1 " + Types.OTHER), calls);
    }

    @Test
    void aTextIsBoundUntyped() throws SQLException {
        List<String> calls = new ArrayList<>();

        boolean isBound = DIALECT.bindOwn(recording(calls), 2, "x");

        assertTrue(isBound);
        assertEquals(Collections.singletonList("setObject 2 x " + Types.OTHER), calls);
    }

    @Test
    void anyOtherValueIsLeftToTheDefaultBinding() throws SQLException {
        List<String> calls = new ArrayList<>();

        assertFalse(DIALECT.bindOwn(recording(calls), 3, 5));
        assertFalse(DIALECT.bindOwn(recording(calls), 4, new Object()));

        assertTrue(calls.isEmpty());
    }

    @Test
    void itReadsColumnTypeNames() {
        assertTrue(DIALECT.readsColumnTypeNames());
    }

    @Test
    void numericIsExactInAnyAsciiCase() {
        assertTrue(DIALECT.isExactNumeric("numeric"));
        assertTrue(DIALECT.isExactNumeric("NUMERIC"));
        assertTrue(DIALECT.isExactNumeric("Numeric"));
    }

    @Test
    void otherTypeNamesAreNotExactNumeric() {
        assertFalse(DIALECT.isExactNumeric("int4"));
        assertFalse(DIALECT.isExactNumeric("numeric(10,2)"));
        assertFalse(DIALECT.isExactNumeric(""));
        assertFalse(DIALECT.isExactNumeric(null));
    }

    @Test
    void aDotlessILookAlikeIsNotNumeric() {
        assertFalse(DIALECT.isExactNumeric("numerıc"));
    }

    @Test
    void theNumericCheckDoesNotDependOnTheDefaultLocale() {
        Locale saved = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));

            assertTrue(DIALECT.isExactNumeric("NUMERIC"));
            assertTrue(DIALECT.isExactNumeric("numeric"));
            assertFalse(DIALECT.isExactNumeric("numerıc"));
            assertFalse(DIALECT.isExactNumeric("int4"));
        } finally {
            Locale.setDefault(saved);
        }
    }

    @Test
    void aPgObjectIsReadAsItsText() throws SQLException {
        assertEquals("{\"a\":1}", DIALECT.readValue(pgObject("jsonb", "{\"a\":1}")));
        assertEquals("192.168.0.1", DIALECT.readValue(pgObject("inet", "192.168.0.1")));
    }

    @Test
    void aSubclassOfPgObjectIsReadAsItsText() throws SQLException {
        JsonValue value = new JsonValue();
        value.setType("json");
        value.setValue("[1]");

        assertEquals("[1]", DIALECT.readValue(value));
    }

    @Test
    void aPgObjectWithoutAValueIsReadAsNull() throws SQLException {
        assertNull(DIALECT.readValue(new PGobject()));
    }

    @Test
    void anyOtherValueIsReturnedAsItIs() throws SQLException {
        Object other = new Object();

        assertSame(other, DIALECT.readValue(other));
        assertEquals("text", DIALECT.readValue("text"));
        assertEquals(5, DIALECT.readValue(5));
    }

    @Test
    void aNullValueIsReturnedAsNull() throws SQLException {
        assertNull(DIALECT.readValue(null));
    }

    @Test
    void aPlainConnectionHasNoForeignTransaction() {
        Connection connection = (Connection) Proxy.newProxyInstance(PostgresDialectTest.class.getClassLoader(),
                new Class<?>[] {Connection.class}, (proxy, method, args) -> {
                    if (method.getName().equals("isWrapperFor")) {
                        return Boolean.FALSE;
                    }
                    return null;
                });

        assertFalse(DIALECT.hasForeignTransaction(connection));
    }

    @Test
    void theServiceLoaderFindsThePostgresProvider() {
        boolean isFound = false;
        for (JdbcDialectProvider provider : ServiceLoader.load(JdbcDialectProvider.class)) {
            isFound = isFound || provider instanceof PostgresDialect.Provider;
        }

        assertTrue(isFound);
    }

    @Test
    void theProviderHasAPublicNoArgumentConstructor() throws ReflectiveOperationException {
        PostgresDialect.Provider provider = PostgresDialect.Provider.class.getConstructor().newInstance();

        assertSame(DIALECT, provider.dialect());
        assertSame(DIALECT, new PostgresDialect.Provider().dialect());
    }

    @Test
    void theProviderSupportsOnlyTheFoldedProductName() {
        PostgresDialect.Provider provider = new PostgresDialect.Provider();

        assertTrue(provider.supports("postgresql"));
        assertFalse(provider.supports("postgres"));
        assertFalse(provider.supports("sqlite"));
        assertFalse(provider.supports(""));
    }

    @Test
    void aRegistryOverTheDiscoveredProvidersPicksPostgresForItsProductName() {
        JdbcDialects registry = JdbcDialects.create(Collections.<JdbcDialectProvider>emptyList(),
                ServiceLoader.load(JdbcDialectProvider.class));

        JdbcDialect found = registry.find("PostgreSQL");

        assertSame(DIALECT, found);
        assertSame(DIALECT, registry.findLenient("PostgreSQL"));
    }
}
