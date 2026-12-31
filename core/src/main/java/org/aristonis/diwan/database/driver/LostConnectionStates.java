// --- about start ---
// desc: Tells whether a SQL state means the connection to the database is gone.
// outline: isLost
// --- about end ---
package org.aristonis.diwan.database.driver;

import org.aristonis.diwan.database.Internal;

/**
 * Tells whether a SQL state means the connection is gone.
 *
 * <p>SQL state class 08 is a connection exception in every database's numbering. A database's
 * own lost-connection states belong to its dialect or driver, which marks the failure
 * {@code CONNECTION_LOST}.
 *
 * @apiNote Internal: for drivers in this library. The set of states may change between versions.
 */
@Internal
public final class LostConnectionStates {

    private static final String CONNECTION_STATE_CLASS = "08";

    private LostConnectionStates() {
    }

    /**
     * Tells whether a SQL state means the connection is gone.
     *
     * @param sqlState the SQL state, or {@code null}
     * @return {@code true} when the state is in class 08
     */
    public static boolean isLost(String sqlState) {
        if (sqlState == null || sqlState.isEmpty()) {
            return false;
        }
        return sqlState.startsWith(CONNECTION_STATE_CLASS);
    }
}
