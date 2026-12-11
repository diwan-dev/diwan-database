// --- about start ---
// desc: Translates JDBC failures into driver exceptions without exposing database text.
// outline: translate
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import java.sql.SQLException;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.driver.ConstraintDetails;
import org.aristonis.diwan.database.driver.DataReason;
import org.aristonis.diwan.database.driver.DatabaseFamily;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.driver.DriverFailureMessages;
import org.aristonis.diwan.database.driver.LostConnectionStates;
import org.aristonis.diwan.database.driver.SqliteResultCodes;
import org.aristonis.diwan.database.exception.DiwanError;
import org.aristonis.diwan.database.exception.DriverException;

/**
 * Translates JDBC failures into {@link DriverException}s without exposing database text.
 *
 * <p>Public only so the driver modules of this library share one translation; not for application
 * code.
 */
@Internal
public final class JdbcFailures {

    private static final String UNIQUE_STATE = "23505";
    private static final String SERIALIZATION_STATE = "40001";
    private static final String DEADLOCK_STATE = "40P01";
    private static final String FOREIGN_KEY_STATE = "23503";
    // PostgreSQL raises restrict_violation, not 23503, for a key declared ON DELETE/UPDATE RESTRICT.
    private static final String RESTRICT_STATE = "23001";
    private static final String CHECK_STATE = "23514";
    private static final String NOT_NULL_STATE = "23502";
    private static final String CANCELLED_STATE = "57014";
    private static final String LOCK_NOT_AVAILABLE_STATE = "55P03";
    private static final int SQLITE_CONSTRAINT_FOREIGNKEY = 787;
    private static final int SQLITE_CONSTRAINT_CHECK = 275;
    private static final int SQLITE_CONSTRAINT_NOTNULL = 1299;
    // xerial sqlite-jdbc reports only the primary code (19) as the vendor code and names the
    // extended code in the lead of its message, e.g. "[SQLITE_CONSTRAINT_UNIQUE] ...". The message is
    // inspected here but never copied into the DriverException.
    private static final Map<String, DriverFailureKind> SQLITE_TOKEN_KINDS = new HashMap<>();
    private static final Map<String, DriverFailureKind> SQLITE_TEXT_KINDS = new LinkedHashMap<>();

    static {
        SQLITE_TOKEN_KINDS.put("SQLITE_CONSTRAINT_UNIQUE", DriverFailureKind.UNIQUE_VIOLATION);
        SQLITE_TOKEN_KINDS.put("SQLITE_CONSTRAINT_PRIMARYKEY", DriverFailureKind.UNIQUE_VIOLATION);
        SQLITE_TOKEN_KINDS.put("SQLITE_CONSTRAINT_FOREIGNKEY", DriverFailureKind.FOREIGN_KEY_VIOLATION);
        SQLITE_TOKEN_KINDS.put("SQLITE_CONSTRAINT_CHECK", DriverFailureKind.CHECK_VIOLATION);
        SQLITE_TOKEN_KINDS.put("SQLITE_CONSTRAINT_NOTNULL", DriverFailureKind.NOT_NULL_VIOLATION);
        SQLITE_TEXT_KINDS.put("UNIQUE constraint failed", DriverFailureKind.UNIQUE_VIOLATION);
        SQLITE_TEXT_KINDS.put("FOREIGN KEY constraint failed", DriverFailureKind.FOREIGN_KEY_VIOLATION);
        SQLITE_TEXT_KINDS.put("CHECK constraint failed", DriverFailureKind.CHECK_VIOLATION);
        SQLITE_TEXT_KINDS.put("NOT NULL constraint failed", DriverFailureKind.NOT_NULL_VIOLATION);
    }

    private static final int MYSQL_DUPLICATE = 1062;
    private static final int SQLITE_CONSTRAINT_UNIQUE = 2067;
    private static final int SQLITE_CONSTRAINT_PRIMARYKEY = 1555;
    private static final int SQLSERVER_UNIQUE_CONSTRAINT = 2627;
    private static final int SQLSERVER_UNIQUE_INDEX = 2601;
    private static final int ORACLE_UNIQUE = 1;

    private static final int MYSQL_DEADLOCK = 1213;
    private static final int SQLSERVER_DEADLOCK = 1205;
    private static final int SQLITE_BUSY_RECOVERY = 261;
    private static final int SQLITE_BUSY_SNAPSHOT = 517;
    private static final int SQLITE_LOCKED_SHAREDCACHE = 262;

    private static final int ORACLE_DEADLOCK = 60;
    private static final int ORACLE_SERIALIZATION = 8177;

    /** Bounds the walk over a very long cause chain. */
    private static final int MAX_CHAIN = 32;

    private JdbcFailures() {
    }

    /**
     * Translates a JDBC failure.
     *
     * @param failure the failure, never {@code null}; kept as the cause
     * @param productName the database product name, or {@code null} if unknown
     * @return the driver failure, never {@code null}
     */
    @Internal
    public static DriverException translate(SQLException failure, String productName) {
        DatabaseFamily family = DatabaseFamily.of(productName);
        String state = null;
        int vendorCode = 0;
        String databaseMessage = null;
        boolean isConnectionFailure = false;
        boolean hasServerError = false;
        DataReason dataReason = null;
        SQLException first = null;
        Set<DriverFailureKind> kinds = EnumSet.noneOf(DriverFailureKind.class);
        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Throwable t = failure; t != null && visited.size() < MAX_CHAIN && visited.add(t); t = next(t)) {
            if (!(t instanceof SQLException)) {
                continue;
            }
            SQLException sql = (SQLException) t;
            if (first == null) {
                first = sql;
            }
            boolean isServerAnswer = ConstraintDetails.hasServerError(sql);
            hasServerError |= isServerAnswer;
            String s = sql.getSQLState();
            int code = sql.getErrorCode();
            if (state == null && s != null) {
                state = s;
            }
            if (vendorCode == 0 && code != 0) {
                vendorCode = code;
            }
            if (databaseMessage == null && sql.getMessage() != null) {
                databaseMessage = sql.getMessage();
            }
            if (LostConnectionStates.isLost(s)) {
                isConnectionFailure = true;
            }
            DriverFailureKind sqliteKind = family == DatabaseFamily.SQLITE
                    ? sqliteConstraintKind(code, sql.getMessage()) : null;
            if (FOREIGN_KEY_STATE.equals(s) || RESTRICT_STATE.equals(s)
                    || sqliteKind == DriverFailureKind.FOREIGN_KEY_VIOLATION) {
                kinds.add(DriverFailureKind.FOREIGN_KEY_VIOLATION);
            }
            if (CANCELLED_STATE.equals(s)) {
                kinds.add(DriverFailureKind.CANCELLED);
            }
            if (CHECK_STATE.equals(s) || sqliteKind == DriverFailureKind.CHECK_VIOLATION) {
                kinds.add(DriverFailureKind.CHECK_VIOLATION);
            }
            if (NOT_NULL_STATE.equals(s) || sqliteKind == DriverFailureKind.NOT_NULL_VIOLATION) {
                kinds.add(DriverFailureKind.NOT_NULL_VIOLATION);
            }
            if (isUnique(family, s, code, sqliteKind)) {
                kinds.add(DriverFailureKind.UNIQUE_VIOLATION);
            }
            if (isConcurrency(family, s, code)) {
                kinds.add(DriverFailureKind.CONCURRENCY);
            }
            NativeCodeKinds.addKinds(kinds, family, s, code, isServerAnswer);
            if (dataReason == null) {
                dataReason = NativeCodeKinds.dataReasonOf(family, s, code, isServerAnswer);
            }
        }
        if (isConnectionFailure) {
            kinds.remove(DriverFailureKind.CONCURRENCY);
            kinds.remove(DriverFailureKind.LOCK_WAIT_TIMEOUT);
            kinds.add(DriverFailureKind.CONNECTION_LOST);
        }
        ConstraintDetails details = details(family, kinds, first);
        DiwanError error = DiwanError.of(kinds, details.key().orElse(null), details.table().orElse(null),
                details.columns());
        DriverException translated = new DriverException(failureMessage(family, kinds, state, vendorCode, error),
                state, vendorCode, databaseMessage, failure, kinds, error.key().orElse(null),
                error.table().orElse(null), error.columns(), family != DatabaseFamily.POSTGRESQL || hasServerError);
        return dataReason == null ? translated : translated.withDataReason(dataReason);
    }

    /** Reads the constraint name and columns from the first SQL exception, for constraint failures only. */
    private static ConstraintDetails details(DatabaseFamily family, Set<DriverFailureKind> kinds, SQLException first) {
        boolean isConstraint = kinds.contains(DriverFailureKind.UNIQUE_VIOLATION)
                || kinds.contains(DriverFailureKind.FOREIGN_KEY_VIOLATION)
                || kinds.contains(DriverFailureKind.CHECK_VIOLATION)
                || kinds.contains(DriverFailureKind.NOT_NULL_VIOLATION);
        boolean isDetailKind = kinds.contains(DriverFailureKind.UNIQUE_VIOLATION)
                || kinds.contains(DriverFailureKind.CHECK_VIOLATION)
                || kinds.contains(DriverFailureKind.NOT_NULL_VIOLATION);
        if (first == null || !isConstraint) {
            return ConstraintDetails.sqlite(null);
        }
        if (family == DatabaseFamily.POSTGRESQL) {
            return ConstraintDetails.postgres(first, kinds.contains(DriverFailureKind.UNIQUE_VIOLATION));
        }
        if (family == DatabaseFamily.SQLITE) {
            return ConstraintDetails.sqlite(isDetailKind ? first.getMessage() : null);
        }
        return ConstraintDetails.sqlite(null);
    }

    /** Builds the failure message; the SQLite result code name is added for the SQLite family only. */
    private static String failureMessage(DatabaseFamily family, Set<DriverFailureKind> kinds, String state,
            int vendorCode, DiwanError error) {
        String codeName = family == DatabaseFamily.SQLITE
                ? DriverFailureMessages.sqliteCodeName(vendorCode).orElse(null)
                : null;
        return DriverFailureMessages.message(kinds, state, vendorCode, codeName, error);
    }

    private static Throwable next(Throwable t) {
        if (t instanceof SQLException) {
            SQLException nextException = ((SQLException) t).getNextException();
            if (nextException != null) {
                return nextException;
            }
        }
        return t.getCause();
    }

    private static boolean isUnique(DatabaseFamily family, String state, int code, DriverFailureKind sqliteKind) {
        if (UNIQUE_STATE.equals(state)) {
            return true;
        }
        switch (family) {
            case MYSQL:
                return code == MYSQL_DUPLICATE;
            case SQLITE:
                return sqliteKind == DriverFailureKind.UNIQUE_VIOLATION;
            case SQLSERVER:
                return code == SQLSERVER_UNIQUE_CONSTRAINT || code == SQLSERVER_UNIQUE_INDEX;
            case ORACLE:
                return code == ORACLE_UNIQUE;
            default:
                return false;
        }
    }

    /**
     * Decides the SQLite constraint kind. An exact extended code decides alone. For the bare primary
     * code the driver's lead token {@code [SQLITE_CONSTRAINT_<NAME>]} decides; only a message without
     * one falls back to the text, and then only at the start of the inner SQLite message, so a name or
     * value that echoes a marker adds nothing.
     */
    private static DriverFailureKind sqliteConstraintKind(int code, String message) {
        switch (code) {
            case SQLITE_CONSTRAINT_UNIQUE:
            case SQLITE_CONSTRAINT_PRIMARYKEY:
                return DriverFailureKind.UNIQUE_VIOLATION;
            case SQLITE_CONSTRAINT_FOREIGNKEY:
                return DriverFailureKind.FOREIGN_KEY_VIOLATION;
            case SQLITE_CONSTRAINT_CHECK:
                return DriverFailureKind.CHECK_VIOLATION;
            case SQLITE_CONSTRAINT_NOTNULL:
                return DriverFailureKind.NOT_NULL_VIOLATION;
            case SqliteResultCodes.CONSTRAINT:
                return bareConstraintKind(message);
            default:
                return null;
        }
    }

    private static DriverFailureKind bareConstraintKind(String message) {
        Optional<String> token = ConstraintDetails.sqliteLeadToken(message);
        if (token.isPresent()) {
            return SQLITE_TOKEN_KINDS.get(token.get());
        }
        for (Map.Entry<String, DriverFailureKind> marker : SQLITE_TEXT_KINDS.entrySet()) {
            if (ConstraintDetails.sqliteMessageStartsWith(message, marker.getKey())) {
                return marker.getValue();
            }
        }
        return null;
    }

    private static boolean isConcurrency(DatabaseFamily family, String state, int code) {
        if (SERIALIZATION_STATE.equals(state) || DEADLOCK_STATE.equals(state)
                || LOCK_NOT_AVAILABLE_STATE.equals(state)) {
            return true;
        }
        switch (family) {
            case MYSQL:
                return code == MYSQL_DEADLOCK;
            case SQLSERVER:
                return code == SQLSERVER_DEADLOCK;
            case SQLITE:
                return code == SqliteResultCodes.BUSY || code == SqliteResultCodes.LOCKED || code == SQLITE_BUSY_RECOVERY
                        || code == SQLITE_LOCKED_SHAREDCACHE || code == SQLITE_BUSY_SNAPSHOT;
            case ORACLE:
                return code == ORACLE_DEADLOCK || code == ORACLE_SERIALIZATION;
            default:
                return false;
        }
    }
}
