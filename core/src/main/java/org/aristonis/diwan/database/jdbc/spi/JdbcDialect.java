// --- about start ---
// desc: Holds the rules of one database that the JDBC adapter cannot take from the JDBC standard.
// outline: name, capabilities, failures, lockWait, transactionSettings, splitScript, storedValue,
//   bindOwn, bind, readsTemporalTypes, isExactNumeric, readsColumnTypeNames, readValue,
//   hasForeignTransaction, commitsBySwitchingAutoCommit
// --- about end ---
package org.aristonis.diwan.database.jdbc.spi;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.aristonis.diwan.database.driver.DriverCapability;

/**
 * Holds the rules of one database that the JDBC adapter cannot take from the JDBC standard.
 *
 * <p>Every default is the standard behaviour, so a database with no special rules needs only a name,
 * its capabilities and a failure translator.
 */
public interface JdbcDialect {

    /**
     * Names the dialect, as {@code DriverInfo.dialect()} reports it.
     *
     * @return the lower-case name, never {@code null}
     */
    String name();

    /**
     * Lists the optional features the database supports.
     *
     * @return the capabilities, never {@code null}
     */
    Set<DriverCapability> capabilities();

    /**
     * Gives the translator that reads this database's failures.
     *
     * @return the translator, never {@code null}
     */
    JdbcFailureTranslator failures();

    /**
     * Gives the lock wait strategy of the database.
     *
     * @return the strategy, or empty when the database has none
     */
    Optional<JdbcLockWait> lockWait();

    /**
     * Gives the strategy that applies the isolation level and read-only mode of a transaction.
     *
     * @return the strategy, or empty when the database has none
     */
    Optional<JdbcTransactionSettings> transactionSettings();

    /**
     * Splits a script into the statements the database runs one by one.
     *
     * @param sql the script, never {@code null}
     * @return the statements; the whole script as one by default
     */
    default List<String> splitScript(String sql) {
        return Collections.singletonList(sql);
    }

    /**
     * Converts a value to the form the database stores it in, before it is bound.
     *
     * @param value the value, may be {@code null}
     * @return the value to bind; the same value by default
     */
    default Object storedValue(Object value) {
        return value;
    }

    /**
     * Binds a value the way only this database accepts it, before the standard binding rules run.
     *
     * @param statement the statement, never {@code null}
     * @param index the one-based parameter index
     * @param value the value after {@link #storedValue(Object)}, may be {@code null}
     * @return {@code true} when the value is bound and the standard rules must skip it; {@code false}
     *     by default
     * @throws SQLException if the driver rejects the value
     */
    default boolean bindOwn(PreparedStatement statement, int index, Object value) throws SQLException {
        return false;
    }

    /**
     * Binds a value that no standard rule and no {@link #bindOwn} rule took.
     *
     * @param statement the statement, never {@code null}
     * @param index the one-based parameter index
     * @param value the value, may be {@code null}
     * @throws SQLException if the driver rejects the value
     */
    default void bind(PreparedStatement statement, int index, Object value) throws SQLException {
        statement.setObject(index, value);
    }

    /**
     * Tells whether the database stores date and time columns as typed values.
     *
     * @return {@code true} when the session may read date and time types; {@code false} when it reads text
     */
    default boolean readsTemporalTypes() {
        return true;
    }

    /**
     * Tells whether the adapter reads the database's column type names to call
     * {@link #isExactNumeric(String)}; a database that does not need them is spared the metadata call.
     *
     * @return {@code true} when the type names are read; {@code false} by default
     */
    default boolean readsColumnTypeNames() {
        return false;
    }

    /**
     * Tells whether a column type holds an exact decimal number.
     *
     * @param columnTypeName the database's own name of the column type, may be {@code null}
     * @return {@code true} when the column keeps exact decimal digits
     */
    default boolean isExactNumeric(String columnTypeName) {
        return false;
    }

    /**
     * Converts one value read from a result row, including an element of an array, into a plain value.
     *
     * @param raw the value as the driver returned it, may be {@code null}
     * @return the value to hand on; the same value by default
     * @throws SQLException if the value cannot be read
     */
    default Object readValue(Object raw) throws SQLException {
        return raw;
    }

    /**
     * Tells whether a transaction that the session did not start is open on a connection.
     *
     * @param connection the connection, never {@code null}
     * @return {@code true} when a foreign transaction is open; {@code false} by default
     * @throws SQLException if the state cannot be read
     */
    default boolean hasForeignTransaction(Connection connection) throws SQLException {
        return false;
    }

    /**
     * Tells whether the database commits when auto-commit is switched back on.
     *
     * @return {@code true} when the session keeps its commit flow of switching auto-commit
     */
    default boolean commitsBySwitchingAutoCommit() {
        return false;
    }
}
