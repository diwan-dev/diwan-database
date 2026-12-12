// --- about start ---
// desc: The SQLite transaction modes a connection can start its transactions with, and the
//   transaction_mode connection option that names one.
// outline: DEFERRED, IMMEDIATE, EXCLUSIVE, KEY, from
// --- about end ---
package org.aristonis.diwan.database.sqlite;

import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import org.aristonis.diwan.database.exception.DatabaseConfigException;
import org.aristonis.diwan.database.manager.ConnectionConfig;

/**
 * The way SQLite starts a transaction, chosen with the {@code transaction_mode} connection option.
 *
 * <p>{@code DEFERRED} takes locks when the first statement needs them, {@code IMMEDIATE} takes the
 * write lock at once, and {@code EXCLUSIVE} also keeps readers out. Which modes a driver
 * accepts is the driver's decision.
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
     * @throws DatabaseConfigException if the value is not {@code deferred}, {@code immediate} or
     *     {@code exclusive}, in any case and ignoring surrounding whitespace
     */
    public static Optional<SqliteTransactionMode> from(ConnectionConfig config) {
        Objects.requireNonNull(config, "config");
        String value = config.options().get(KEY);
        if (value == null) {
            return Optional.empty();
        }
        String text = value.trim().toUpperCase(Locale.ROOT);
        for (SqliteTransactionMode mode : values()) {
            if (mode.name().equals(text)) {
                return Optional.of(mode);
            }
        }
        throw new DatabaseConfigException("Connection [" + config.name() + "] option " + KEY
                + " must be one of deferred, immediate, exclusive", config.name(), KEY);
    }
}
