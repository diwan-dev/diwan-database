// --- about start ---
// desc: Reads PostgreSQL failures into failure kinds, constraint details, data reasons and lost
//   connections from SQL states, counting a state only when the server answered.
// outline: addKinds, constraint, dataReason, codeName, hint, isServerAnswer, isConnectionLost
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import java.sql.SQLException;
import java.util.Optional;
import java.util.Set;
import org.aristonis.diwan.database.driver.ConstraintDetails;
import org.aristonis.diwan.database.driver.DataReason;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.driver.LostConnectionStates;
import org.aristonis.diwan.database.jdbc.spi.JdbcFailureTranslator;
import org.aristonis.diwan.database.jdbc.spi.SqlStates;

/**
 * Reads PostgreSQL failures; each rule reads only a SQL state, never message text. A state that the
 * PostgreSQL driver also raises on the client side counts only when the server answered.
 */
final class PostgresFailureTranslator implements JdbcFailureTranslator {

    private static final String DEADLOCK_STATE = "40P01";
    private static final String LOCK_NOT_AVAILABLE_STATE = "55P03";
    private static final String READ_ONLY_STATE = "25006";
    private static final String DATA_CLASS = "22";
    private static final String RESOURCES_CLASS = "53";
    private static final String LIMITS_CLASS = "54";
    private static final String IO_CLASS = "58";
    // PostgreSQL shutdown, restart and idle-session states: each one ends the connection.
    private static final String ADMIN_SHUTDOWN_STATE = "57P01";
    private static final String CRASH_SHUTDOWN_STATE = "57P02";
    private static final String CANNOT_CONNECT_NOW_STATE = "57P03";
    private static final String IDLE_SESSION_TIMEOUT_STATE = "57P05";
    private static final String ACTIVE_TRANSACTION_STATE = "25001";
    private static final String ACTIVE_TRANSACTION_HINT =
            " The statement cannot run inside a transaction; in a migration, make withinTransaction() return false.";

    @Override
    public void addKinds(SQLException e, Set<DriverFailureKind> kinds) {
        String state = e.getSQLState();
        boolean isFromServer = isServerAnswer(e);
        if (DEADLOCK_STATE.equals(state) || LOCK_NOT_AVAILABLE_STATE.equals(state)) {
            kinds.add(DriverFailureKind.CONCURRENCY);
        }
        if (LOCK_NOT_AVAILABLE_STATE.equals(state)) {
            kinds.add(DriverFailureKind.LOCK_WAIT_TIMEOUT);
        }
        if (!isFromServer) {
            return;
        }
        String stateClass = SqlStates.stateClass(state);
        if (dataReason(e).isPresent()) {
            kinds.add(DriverFailureKind.DATA_EXCEPTION);
        }
        if (READ_ONLY_STATE.equals(state)) {
            kinds.add(DriverFailureKind.READ_ONLY);
        }
        // pgjdbc raises 53200 itself, so the resource classes count with a server answer only.
        if (RESOURCES_CLASS.equals(stateClass) || LIMITS_CLASS.equals(stateClass)) {
            kinds.add(DriverFailureKind.INSUFFICIENT_RESOURCES);
        }
        // The three role and grant states; authentication states (28000, 28P01) are not access denied.
        if ("42501".equals(state) || "0P000".equals(state) || "0L000".equals(state) || "0LP01".equals(state)) {
            kinds.add(DriverFailureKind.ACCESS_DENIED);
        }
        // Class 58, which pgjdbc also raises itself (58030).
        if (IO_CLASS.equals(stateClass)) {
            kinds.add(DriverFailureKind.IO_ERROR);
        }
        // data_corrupted and index_corrupted; XX000 (internal error) stays unclassified.
        if ("XX001".equals(state) || "XX002".equals(state)) {
            kinds.add(DriverFailureKind.CORRUPTION);
        }
    }

    @Override
    public ConstraintDetails constraint(SQLException e, Set<DriverFailureKind> kinds) {
        return PostgresConstraints.read(e, kinds.contains(DriverFailureKind.UNIQUE_VIOLATION));
    }

    @Override
    public Optional<DataReason> dataReason(SQLException e) {
        String state = e.getSQLState();
        if (!isServerAnswer(e) || !DATA_CLASS.equals(SqlStates.stateClass(state))) {
            return Optional.empty();
        }
        switch (state) {
            case "22001":
                return Optional.of(DataReason.VALUE_TOO_LONG);
            case "22003":
                return Optional.of(DataReason.NUMERIC_OVERFLOW);
            case "22012":
                return Optional.of(DataReason.DIVISION_BY_ZERO);
            case "22P02":
            case "22007":
            case "22008":
                return Optional.of(DataReason.INVALID_VALUE);
            default:
                return Optional.of(DataReason.OTHER);
        }
    }

    @Override
    public Optional<String> codeName(int vendorCode) {
        return Optional.empty();
    }

    /**
     * {@inheritDoc}
     *
     * <p>State 25001, a statement that cannot run inside a transaction block, gets a hint that
     * names the migration switch; every other state, and null, gets none.
     */
    @Override
    public Optional<String> hint(String sqlState) {
        if (ACTIVE_TRANSACTION_STATE.equals(sqlState)) {
            return Optional.of(ACTIVE_TRANSACTION_HINT);
        }
        return Optional.empty();
    }

    @Override
    public boolean isServerAnswer(SQLException e) {
        return PostgresConstraints.hasServerError(e);
    }

    /**
     * {@inheritDoc}
     *
     * <p>Besides class 08, the PostgreSQL states that shut the server down, restart it or close an
     * idle session count as a lost connection: 57P01, 57P02, 57P03 and 57P05. 57P04 does not.
     */
    @Override
    public boolean isConnectionLost(String sqlState) {
        if (sqlState == null || sqlState.isEmpty()) {
            return false;
        }
        return LostConnectionStates.isLost(sqlState)
                || ADMIN_SHUTDOWN_STATE.equals(sqlState)
                || CRASH_SHUTDOWN_STATE.equals(sqlState)
                || CANNOT_CONNECT_NOW_STATE.equals(sqlState)
                || IDLE_SESSION_TIMEOUT_STATE.equals(sqlState);
    }
}
