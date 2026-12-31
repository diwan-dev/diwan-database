// --- about start ---
// desc: Reads xerial SQLite failures into failure kinds, constraint details and data reasons from
//   the result codes of the driver.
// outline: addKinds, constraint, dataReason, codeName
// --- about end ---
package org.aristonis.diwan.database.sqlite.jdbc;

import java.sql.SQLException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.aristonis.diwan.database.driver.ConstraintDetails;
import org.aristonis.diwan.database.driver.DataReason;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.jdbc.spi.JdbcFailureTranslator;
import org.aristonis.diwan.database.sqlite.SqliteCodeNames;
import org.aristonis.diwan.database.sqlite.SqliteConstraintText;
import org.aristonis.diwan.database.sqlite.SqliteResultCodes;

/**
 * Reads SQLite failures; each rule reads only a result code, or the lead of the driver's message
 * for the bare constraint code, never a value the message echoes.
 */
final class XerialFailures implements JdbcFailureTranslator {

    private static final int SQLITE_CONSTRAINT_FOREIGNKEY = 787;
    private static final int SQLITE_CONSTRAINT_CHECK = 275;
    private static final int SQLITE_CONSTRAINT_NOTNULL = 1299;
    private static final int SQLITE_CONSTRAINT_UNIQUE = 2067;
    private static final int SQLITE_CONSTRAINT_PRIMARYKEY = 1555;

    // The lead of the xerial message names the extended code, e.g. "[SQLITE_CONSTRAINT_UNIQUE] ...".
    // Only that lead is read here, and the message is never copied into the DriverException.
    private static final Pattern LEAD_TOKEN = Pattern.compile("^\\[([A-Z_0-9]+)\\]");
    private static final Map<String, DriverFailureKind> TOKEN_KINDS = new HashMap<>();
    private static final Map<String, DriverFailureKind> TEXT_KINDS = new LinkedHashMap<>();

    static {
        TOKEN_KINDS.put("SQLITE_CONSTRAINT_UNIQUE", DriverFailureKind.UNIQUE_VIOLATION);
        TOKEN_KINDS.put("SQLITE_CONSTRAINT_PRIMARYKEY", DriverFailureKind.UNIQUE_VIOLATION);
        TOKEN_KINDS.put("SQLITE_CONSTRAINT_FOREIGNKEY", DriverFailureKind.FOREIGN_KEY_VIOLATION);
        TOKEN_KINDS.put("SQLITE_CONSTRAINT_CHECK", DriverFailureKind.CHECK_VIOLATION);
        TOKEN_KINDS.put("SQLITE_CONSTRAINT_NOTNULL", DriverFailureKind.NOT_NULL_VIOLATION);
        TEXT_KINDS.put("UNIQUE constraint failed", DriverFailureKind.UNIQUE_VIOLATION);
        TEXT_KINDS.put("FOREIGN KEY constraint failed", DriverFailureKind.FOREIGN_KEY_VIOLATION);
        TEXT_KINDS.put("CHECK constraint failed", DriverFailureKind.CHECK_VIOLATION);
        TEXT_KINDS.put("NOT NULL constraint failed", DriverFailureKind.NOT_NULL_VIOLATION);
    }

    @Override
    public void addKinds(SQLException e, Set<DriverFailureKind> kinds) {
        int code = resultCode(e);
        DriverFailureKind constraintKind = constraintKind(e, e.getErrorCode());
        if (constraintKind != null) {
            kinds.add(constraintKind);
        }
        if (isConcurrency(code)) {
            kinds.add(DriverFailureKind.CONCURRENCY);
        }
        if (dataReason(e).isPresent()) {
            kinds.add(DriverFailureKind.DATA_EXCEPTION);
        }
        int primary = SqliteResultCodes.primary(code);
        if (primary == SqliteResultCodes.READONLY) {
            kinds.add(DriverFailureKind.READ_ONLY);
        }
        if (primary == SqliteResultCodes.NOMEM || primary == SqliteResultCodes.FULL) {
            kinds.add(DriverFailureKind.INSUFFICIENT_RESOURCES);
        }
        // SQLITE_BUSY (5) and SQLITE_BUSY_TIMEOUT (773) are matched exactly; the other busy and locked
        // codes stay a plain concurrency failure. 773 also gets the concurrency kind, so a retry reads
        // it as before.
        if (code == SqliteResultCodes.BUSY || code == SqliteResultCodes.BUSY_TIMEOUT) {
            kinds.add(DriverFailureKind.LOCK_WAIT_TIMEOUT);
            kinds.add(DriverFailureKind.CONCURRENCY);
        }
        if (primary == SqliteResultCodes.PERM || primary == SqliteResultCodes.AUTH) {
            kinds.add(DriverFailureKind.ACCESS_DENIED);
        }
        // A disk failure is primary code 10, so its extended forms (3082, 8202, 8458) stay here.
        if (primary == SqliteResultCodes.IOERR) {
            kinds.add(DriverFailureKind.IO_ERROR);
        }
        if (primary == SqliteResultCodes.CORRUPT || primary == SqliteResultCodes.NOTADB) {
            kinds.add(DriverFailureKind.CORRUPTION);
        }
    }

    @Override
    public ConstraintDetails constraint(SQLException e, Set<DriverFailureKind> kinds) {
        boolean isDetailKind = kinds.contains(DriverFailureKind.UNIQUE_VIOLATION)
                || kinds.contains(DriverFailureKind.CHECK_VIOLATION)
                || kinds.contains(DriverFailureKind.NOT_NULL_VIOLATION);
        return SqliteConstraintText.details(isDetailKind ? e.getMessage() : null);
    }

    @Override
    public Optional<DataReason> dataReason(SQLException e) {
        int primary = SqliteResultCodes.primary(e.getErrorCode());
        if (primary == SqliteResultCodes.TOOBIG) {
            return Optional.of(DataReason.VALUE_TOO_LONG);
        }
        return primary == SqliteResultCodes.MISMATCH
                ? Optional.of(DataReason.INVALID_VALUE) : Optional.empty();
    }

    @Override
    public Optional<String> codeName(int vendorCode) {
        return SqliteCodeNames.codeName(vendorCode);
    }

    // The driver's vendor code is the primary code alone, which would read a stale WAL snapshot
    // as a plain busy, that is, as a lock wait although nothing waited.
    private static int resultCode(SQLException e) {
        int extended = XerialCode.extended(e);
        return extended == XerialCode.NO_CODE ? e.getErrorCode() : extended;
    }

    private static boolean isConcurrency(int code) {
        int primary = SqliteResultCodes.primary(code);
        return primary == SqliteResultCodes.BUSY || primary == SqliteResultCodes.LOCKED;
    }

    /**
     * Decides the constraint kind. An exact extended code decides alone: the one the xerial exception
     * carries, else the vendor code when it is itself an exact extended code. For the bare primary
     * code the lead token {@code [SQLITE_CONSTRAINT_<NAME>]} decides, and a token Diwan does not know
     * gives no kind. Only a message without a token falls back to the text, and then only at the start
     * of the inner SQLite message, so a name or value that echoes a marker adds nothing.
     */
    private static DriverFailureKind constraintKind(SQLException e, int code) {
        DriverFailureKind exact = exactKind(XerialCode.extended(e));
        if (exact == null) {
            exact = exactKind(code);
        }
        if (exact != null) {
            return exact;
        }
        return code == SqliteResultCodes.CONSTRAINT ? bareConstraintKind(e.getMessage()) : null;
    }

    private static DriverFailureKind exactKind(int code) {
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
            default:
                return null;
        }
    }

    private static DriverFailureKind bareConstraintKind(String message) {
        Optional<String> token = leadToken(message);
        if (token.isPresent()) {
            return TOKEN_KINDS.get(token.get());
        }
        for (Map.Entry<String, DriverFailureKind> marker : TEXT_KINDS.entrySet()) {
            if (SqliteConstraintText.startsWith(message, marker.getKey())) {
                return marker.getValue();
            }
        }
        return null;
    }

    private static Optional<String> leadToken(String message) {
        if (message == null) {
            return Optional.empty();
        }
        Matcher token = LEAD_TOKEN.matcher(message);
        return token.find() ? Optional.of(token.group(1)) : Optional.empty();
    }
}
