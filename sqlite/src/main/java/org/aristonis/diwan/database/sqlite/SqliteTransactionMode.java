// --- about start ---
// desc: The SQLite transaction modes a connection can start its transactions with, and the
//   transaction_mode connection option that names one.
// outline: DEFERRED, IMMEDIATE, EXCLUSIVE, KEY, from
// --- about end ---
package org.aristonis.diwan.database.sqlite;

import java.util.Objects;
import java.util.Optional;
import org.aristonis.diwan.contracts.config.DiwanContractsConfigException;
import org.aristonis.diwan.database.manager.ConnectionConfig;
import org.aristonis.diwan.database.manager.DatabaseConfig;

/**
 * The way SQLite starts a transaction, chosen with the {@code transaction_mode} connection option.
 *
 * <p>{@code DEFERRED} takes locks when the first statement needs them, {@code IMMEDIATE} takes the
 * write lock at once, and {@code EXCLUSIVE} also keeps readers out. Which modes a driver
 * accepts is the driver's decision. The accepted values are {@code deferred}, {@code immediate}
 * and {@code exclusive}, in any ASCII letter case and with no other change to the text.
 */
public enum SqliteTransactionMode {

    /** Locks are taken when the first statement needs them. */
    DEFERRED,

    /** The write lock is taken when the transaction starts. */
    IMMEDIATE,

    /** The write lock is taken when the transaction starts and readers are kept out. */
    EXCLUSIVE;

    /** The connection option this mode is read from. */
    public static final String KEY = "transaction_mode";

    /**
     * Reads the {@code transaction_mode} option of a connection.
     *
     * @param config the connection configuration, never {@code null}
     * @return the mode, or an empty optional when the option is not set
     * @throws NullPointerException if {@code config} is {@code null}
     * @throws DiwanContractsConfigException if the value is not {@code deferred},
     *     {@code immediate} or {@code exclusive} in any ASCII letter case, exact text
     */
    public static Optional<SqliteTransactionMode> from(ConnectionConfig config) {
        Objects.requireNonNull(config, "config");
        return config.source().getEnum(
                DatabaseConfig.CONNECTIONS + "." + config.name() + "." + KEY,
                SqliteTransactionMode.class);
    }
}
