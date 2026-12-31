// --- about start ---
// desc: The PostgreSQL rules of the JDBC adapter: capabilities, untyped null and text binding,
//   exact numeric columns, PGobject reads, the foreign-transaction check, lock wait and
//   transaction settings.
// outline: INSTANCE, name, capabilities, failures, lockWait, transactionSettings, bindOwn,
//   readsColumnTypeNames, isExactNumeric, readValue, hasForeignTransaction, Provider
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import org.aristonis.diwan.database.driver.DriverCapability;
import org.aristonis.diwan.database.jdbc.spi.JdbcDialect;
import org.aristonis.diwan.database.jdbc.spi.JdbcDialectProvider;
import org.aristonis.diwan.database.jdbc.spi.JdbcFailureTranslator;
import org.aristonis.diwan.database.jdbc.spi.JdbcLockWait;
import org.aristonis.diwan.database.jdbc.spi.JdbcTransactionSettings;
import org.aristonis.diwan.database.jdbc.spi.SqlStates;

/**
 * The PostgreSQL rules of the JDBC adapter.
 *
 * <p>The dialect is found automatically from the database product name, through the
 * {@link Provider} registered with {@link java.util.ServiceLoader}, and {@link PostgresConnector}
 * passes it explicitly. An application that builds its own connection can pass it too, with
 * {@code Connection.builder().dialect(PostgresDialect.INSTANCE)}. The dialect reads the PostgreSQL
 * driver's own types by reflection, so this module has no compile-time dependency on the driver.
 *
 * <p>The dialect holds no state and is safe to share across threads.
 */
public final class PostgresDialect implements JdbcDialect {

    /** The one instance; the dialect holds no state. */
    public static final PostgresDialect INSTANCE = new PostgresDialect();

    private static final String NAME = "postgresql";
    private static final String PG_OBJECT = "org.postgresql.util.PGobject";
    private static final String NUMERIC_TYPE = "numeric";
    private static final Set<DriverCapability> CAPABILITIES = Collections.unmodifiableSet(
            EnumSet.of(DriverCapability.SAVEPOINT_RELEASE, DriverCapability.TRANSACTIONAL_DDL,
                    DriverCapability.STREAMS_IN_TRANSACTION,
                    DriverCapability.ERROR_ABORTS_TRANSACTION));
    private static final JdbcFailureTranslator FAILURES = new PostgresFailureTranslator();

    private PostgresDialect() {
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public Set<DriverCapability> capabilities() {
        return CAPABILITIES;
    }

    @Override
    public JdbcFailureTranslator failures() {
        return FAILURES;
    }

    @Override
    public Optional<JdbcLockWait> lockWait() {
        return Optional.of(PostgresSetLocalLockWait.INSTANCE);
    }

    @Override
    public Optional<JdbcTransactionSettings> transactionSettings() {
        return Optional.of(new PostgresSetTransaction());
    }

    /**
     * {@inheritDoc}
     *
     * <p>Binds a null and a text untyped, so a null fits any column type, and text binds into uuid,
     * jsonb and inet, as pgjdbc's {@code stringtype=unspecified} does.
     */
    @Override
    public boolean bindOwn(PreparedStatement statement, int index, Object value)
            throws SQLException {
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

    /**
     * {@inheritDoc}
     *
     * <p>The numeric check needs the column type name.
     */
    @Override
    public boolean readsColumnTypeNames() {
        return true;
    }

    /**
     * {@inheritDoc}
     *
     * <p>The numeric type also holds NaN and Infinity, which the session refuses to read. The type
     * name matches {@code numeric} with ASCII letters only, in any case.
     */
    @Override
    public boolean isExactNumeric(String columnTypeName) {
        return NUMERIC_TYPE.equals(SqlStates.fold(columnTypeName));
    }

    /**
     * {@inheritDoc}
     *
     * <p>Reads a json, jsonb, inet or similar value, which the driver hands back as a PGobject, as
     * its text. The class is found by name, so this module needs no dependency on the driver.
     */
    @Override
    public Object readValue(Object raw) throws SQLException {
        if (!isPgObject(raw)) {
            return raw;
        }
        try {
            return raw.getClass().getMethod("getValue").invoke(raw);
        } catch (ReflectiveOperationException e) {
            throw new SQLException("PostgreSQL value cannot be read", e);
        }
    }

    private static boolean isPgObject(Object value) {
        Class<?> type = value == null ? null : value.getClass();
        for (; type != null; type = type.getSuperclass()) {
            if (type.getName().equals(PG_OBJECT)) {
                return true;
            }
        }
        return false;
    }

    /**
     * {@inheritDoc}
     *
     * <p>Asks the driver's own transaction state, through reflection.
     */
    @Override
    public boolean hasForeignTransaction(Connection connection) {
        return PostgresTransactionState.isActive(connection);
    }

    /**
     * Announces {@link PostgresDialect} to the registry of core for the product name
     * {@code postgresql}. The registry finds it through {@link java.util.ServiceLoader}.
     */
    public static final class Provider implements JdbcDialectProvider {

        /**
         * Creates the provider; the service loader calls this constructor.
         */
        public Provider() {
        }

        @Override
        public boolean supports(String foldedProductName) {
            return SqlStates.isPostgresName(foldedProductName);
        }

        @Override
        public JdbcDialect dialect() {
            return INSTANCE;
        }
    }
}
