// --- about start ---
// desc: A test dialect that switches on the optional dialect hooks, so core tests cover the hook
//   wiring without a vendor module.
// outline: INSTANCE, PRODUCT, HookValue, registry
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.aristonis.diwan.database.driver.DriverCapability;
import org.aristonis.diwan.database.jdbc.spi.GenericJdbcDialect;
import org.aristonis.diwan.database.jdbc.spi.JdbcDialect;
import org.aristonis.diwan.database.jdbc.spi.JdbcDialectProvider;
import org.aristonis.diwan.database.jdbc.spi.JdbcDialects;
import org.aristonis.diwan.database.jdbc.spi.JdbcFailureTranslator;
import org.aristonis.diwan.database.jdbc.spi.JdbcLockWait;
import org.aristonis.diwan.database.jdbc.spi.JdbcTransactionSettings;

/**
 * A dialect with every optional hook on: column type names, exact numeric, a value wrapper to
 * unwrap, untyped binding of null and text, a foreign-transaction check and an own commit flow.
 */
final class HookTestDialect implements JdbcDialect {

    /** The product name the test registry serves with this dialect. */
    static final String PRODUCT = "HookDb";

    static final HookTestDialect INSTANCE = new HookTestDialect();

    private static final Set<DriverCapability> CAPABILITIES = Collections.unmodifiableSet(
            EnumSet.of(DriverCapability.STREAMS_IN_TRANSACTION, DriverCapability.ERROR_ABORTS_TRANSACTION));

    /** A driver-specific value that only this dialect knows how to read as text. */
    static final class HookValue {

        private final String text;

        HookValue(String text) {
            this.text = text;
        }

        String text() {
            return text;
        }
    }

    private HookTestDialect() {
    }

    /**
     * Builds a registry that serves this dialect for its product name only.
     *
     * @return the registry
     */
    static JdbcDialects registry() {
        JdbcDialectProvider provider = new JdbcDialectProvider() {
            @Override
            public boolean supports(String foldedProductName) {
                return "hookdb".equals(foldedProductName);
            }

            @Override
            public JdbcDialect dialect() {
                return INSTANCE;
            }
        };
        return JdbcDialects.create(List.of(provider), List.of());
    }

    @Override
    public String name() {
        return "hooked";
    }

    @Override
    public Set<DriverCapability> capabilities() {
        return CAPABILITIES;
    }

    @Override
    public JdbcFailureTranslator failures() {
        return GenericJdbcDialect.INSTANCE.failures();
    }

    @Override
    public Optional<JdbcLockWait> lockWait() {
        return Optional.empty();
    }

    @Override
    public Optional<JdbcTransactionSettings> transactionSettings() {
        return Optional.empty();
    }

    @Override
    public boolean bindOwn(PreparedStatement statement, int index, Object value) throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.OTHER);
            return true;
        }
        if (value instanceof String) {
            statement.setObject(index, value, Types.OTHER);
            return true;
        }
        return false;
    }

    @Override
    public boolean readsColumnTypeNames() {
        return true;
    }

    @Override
    public boolean isExactNumeric(String columnTypeName) {
        return columnTypeName != null && columnTypeName.equalsIgnoreCase("numeric");
    }

    @Override
    public Object readValue(Object raw) {
        return raw instanceof HookValue ? ((HookValue) raw).text() : raw;
    }

    @Override
    public boolean hasForeignTransaction(Connection connection) throws SQLException {
        return !connection.getAutoCommit();
    }
}
