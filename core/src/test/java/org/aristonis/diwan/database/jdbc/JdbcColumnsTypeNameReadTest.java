// --- about start ---
// desc: Tests that column type names are read from the result metadata only where a dialect needs
//   them.
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Types;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.aristonis.diwan.database.driver.DriverCapability;
import org.aristonis.diwan.database.jdbc.spi.GenericJdbcDialect;
import org.aristonis.diwan.database.jdbc.spi.JdbcDialect;
import org.aristonis.diwan.database.jdbc.spi.JdbcFailureTranslator;
import org.aristonis.diwan.database.jdbc.spi.JdbcLockWait;
import org.aristonis.diwan.database.jdbc.spi.JdbcTransactionSettings;
import org.junit.jupiter.api.Test;

class JdbcColumnsTypeNameReadTest {

    /** A dialect that reads the date and time columns as text and asks for no type names. */
    private static final class TextOnlyDialect implements JdbcDialect {

        @Override
        public String name() {
            return "text-only";
        }

        @Override
        public Set<DriverCapability> capabilities() {
            return GenericJdbcDialect.INSTANCE.capabilities();
        }

        @Override
        public JdbcFailureTranslator failures() {
            return GenericJdbcDialect.INSTANCE.failures();
        }

        @Override
        public Optional<JdbcLockWait> lockWait() {
            return GenericJdbcDialect.INSTANCE.lockWait();
        }

        @Override
        public Optional<JdbcTransactionSettings> transactionSettings() {
            return GenericJdbcDialect.INSTANCE.transactionSettings();
        }

        @Override
        public boolean readsTemporalTypes() {
            return false;
        }
    }

    private static final int COLUMNS = 2;

    private static int typeNameReads(JdbcDialect dialect) throws SQLException {
        AtomicInteger reads = new AtomicInteger();
        ResultSetMetaData metaData = (ResultSetMetaData) Proxy.newProxyInstance(
                JdbcColumnsTypeNameReadTest.class.getClassLoader(), new Class<?>[] {ResultSetMetaData.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getColumnCount":
                            return COLUMNS;
                        case "getColumnLabel":
                            return "c" + args[0];
                        case "getColumnType":
                            return Types.VARCHAR;
                        case "getColumnTypeName":
                            reads.incrementAndGet();
                            return "text";
                        default:
                            throw new UnsupportedOperationException(method.getName());
                    }
                });
        JdbcColumns.of(metaData, dialect);
        return reads.get();
    }

    @Test
    void aDialectThatReadsNoTemporalTypesAndAsksForNoTypeNamesNeverReadsThem() throws SQLException {
        assertEquals(0, typeNameReads(new TextOnlyDialect()));
    }

    @Test
    void theGenericDialectReadsThemOnlyForTheTemporalCheck() throws SQLException {
        assertEquals(COLUMNS, typeNameReads(GenericJdbcDialect.INSTANCE));
    }

    @Test
    void aDialectThatAsksForTheTypeNamesReadsThemForTheTemporalAndTheNumericCheck() throws SQLException {
        assertEquals(2 * COLUMNS, typeNameReads(HookTestDialect.INSTANCE));
    }
}
