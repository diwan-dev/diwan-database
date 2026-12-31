// --- about start ---
// desc: The SQLite transaction modes a connection can start its transactions with, and the
//   transaction_mode connection option that names one.
// outline: DEFERRED, IMMEDIATE, EXCLUSIVE, KEY
// --- about end ---
package org.aristonis.diwan.database.sqlite;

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

    /**
     * The connection option that names a mode, read with
     * {@code ConnectionConfig.option(KEY, SqliteTransactionMode.class)}.
     */
    public static final String KEY = "transaction_mode";
}
