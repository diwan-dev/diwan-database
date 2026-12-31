// --- about start ---
// desc: Applies the isolation level and read-only mode of a transaction on a JDBC connection.
// outline: guard
// --- about end ---
package org.aristonis.diwan.database.jdbc.spi;

import java.sql.Connection;
import org.aristonis.diwan.database.TransactionOptions;
import org.aristonis.diwan.database.driver.LockWaitGuard;

/**
 * Applies the isolation level and the read-only mode of a transaction on a JDBC connection, the
 * way one database does it.
 *
 * <p>The session picks one from the detected database. An implementation cannot throw
 * {@link java.sql.SQLException} from its guard, so it wraps one in a {@link JdbcLockWait.Failure};
 * the session translates it like any other JDBC failure.
 */
public interface JdbcTransactionSettings {

    /**
     * Prepares the settings of one transaction on a connection. Only the settings this database
     * supports are read from the options; nothing is applied before the guard runs.
     *
     * @param connection the connection that runs the transaction, never {@code null}
     * @param options the options of the transaction, never {@code null}
     * @return the guard that applies and removes the settings, never {@code null}
     */
    LockWaitGuard guard(Connection connection, TransactionOptions options);
}
