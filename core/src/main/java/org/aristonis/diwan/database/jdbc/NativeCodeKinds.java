// --- about start ---
// desc: Adds the failure kinds that come from a database's own SQL states and result codes.
// outline: addKinds, dataReasonOf, stateClass
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import java.util.Set;
import org.aristonis.diwan.database.driver.DataReason;
import org.aristonis.diwan.database.driver.DatabaseFamily;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.driver.SqliteResultCodes;

/**
 * Adds the failure kinds that come from a database's own SQL states and result codes.
 *
 * <p>Each rule reads only a SQL state or a vendor code, never message text. A rule for a SQL state
 * that the PostgreSQL driver also raises on the client side fires only when the server answered.
 */
final class NativeCodeKinds {

    private static final int SQL_STATE_LENGTH = 5;
    private static final int STATE_CLASS_LENGTH = 2;

    private NativeCodeKinds() {
    }

    /**
     * Adds the kinds that one link of a failure chain earns.
     *
     * @param kinds the kinds found so far, changed in place
     * @param family the database family
     * @param state the SQL state of the link, or {@code null}
     * @param vendorCode the vendor code of the link, {@code 0} when there is none
     * @param isFromServer whether the link carries a server answer, not a client-side driver error
     */
    static void addKinds(Set<DriverFailureKind> kinds, DatabaseFamily family, String state, int vendorCode,
            boolean isFromServer) {
        dataKinds(kinds, family, state, vendorCode, isFromServer);
        readOnlyKinds(kinds, family, state, vendorCode, isFromServer);
        resourceKinds(kinds, family, state, vendorCode, isFromServer);
        lockWaitKinds(kinds, family, state, vendorCode, isFromServer);
        accessDeniedKinds(kinds, family, state, vendorCode, isFromServer);
        ioErrorKinds(kinds, family, state, vendorCode, isFromServer);
        corruptionKinds(kinds, family, state, vendorCode, isFromServer);
    }

    /**
     * Gives the reason of a data exception for one link of a failure chain.
     *
     * @param family the database family
     * @param state the SQL state of the link, or {@code null}
     * @param vendorCode the vendor code of the link, {@code 0} when there is none
     * @param isFromServer whether the link carries a server answer
     * @return the reason, or {@code null} when the link is not a data exception
     */
    static DataReason dataReasonOf(DatabaseFamily family, String state, int vendorCode, boolean isFromServer) {
        if (family == DatabaseFamily.SQLITE) {
            int primary = SqliteResultCodes.primary(vendorCode);
            if (primary == SqliteResultCodes.TOOBIG) {
                return DataReason.VALUE_TOO_LONG;
            }
            return primary == SqliteResultCodes.MISMATCH
                    ? DataReason.INVALID_VALUE : null;
        }
        if (family != DatabaseFamily.POSTGRESQL || !isFromServer || !"22".equals(stateClass(state))) {
            return null;
        }
        switch (state) {
            case "22001":
                return DataReason.VALUE_TOO_LONG;
            case "22003":
                return DataReason.NUMERIC_OVERFLOW;
            case "22012":
                return DataReason.DIVISION_BY_ZERO;
            case "22P02":
            case "22007":
            case "22008":
                return DataReason.INVALID_VALUE;
            default:
                return DataReason.OTHER;
        }
    }

    /**
     * Returns the two-character class of a SQL state.
     *
     * @param state the SQL state, or {@code null}
     * @return the class, or {@code null} when the state is absent or not five characters long
     */
    static String stateClass(String state) {
        if (state == null || state.length() != SQL_STATE_LENGTH) {
            return null;
        }
        return state.substring(0, STATE_CLASS_LENGTH);
    }

    private static void dataKinds(Set<DriverFailureKind> kinds, DatabaseFamily family, String state,
            int vendorCode, boolean isFromServer) {
        if (dataReasonOf(family, state, vendorCode, isFromServer) != null) {
            kinds.add(DriverFailureKind.DATA_EXCEPTION);
        }
    }

    /**
     * Adds READ_ONLY for SQLite's READONLY result code, in any of its extended forms, and for the
     * PostgreSQL state 25006 when the server raised it.
     */
    private static void readOnlyKinds(Set<DriverFailureKind> kinds, DatabaseFamily family, String state,
            int vendorCode, boolean isFromServer) {
        boolean isSqliteReadOnly = family == DatabaseFamily.SQLITE
                && SqliteResultCodes.primary(vendorCode)
                        == SqliteResultCodes.READONLY;
        boolean isPostgresReadOnly = family == DatabaseFamily.POSTGRESQL && isFromServer
                && "25006".equals(state);
        if (isSqliteReadOnly || isPostgresReadOnly) {
            kinds.add(DriverFailureKind.READ_ONLY);
        }
    }

    // SQLite reports memory and disk limits by primary result code; PostgreSQL by class 53 (resources)
    // and 54 (limits), but pgjdbc raises 53200 itself, so a state counts only with a server answer.
    private static void resourceKinds(Set<DriverFailureKind> kinds, DatabaseFamily family, String state,
            int vendorCode, boolean isFromServer) {
        if (family == DatabaseFamily.SQLITE) {
            int primary = SqliteResultCodes.primary(vendorCode);
            if (primary == SqliteResultCodes.NOMEM || primary == SqliteResultCodes.FULL) {
                kinds.add(DriverFailureKind.INSUFFICIENT_RESOURCES);
            }
            return;
        }
        if (family != DatabaseFamily.POSTGRESQL || !isFromServer) {
            return;
        }
        String stateClass = stateClass(state);
        if ("53".equals(stateClass) || "54".equals(stateClass)) {
            kinds.add(DriverFailureKind.INSUFFICIENT_RESOURCES);
        }
    }

    /**
     * Adds the lock wait kind for PostgreSQL {@code 55P03} and for SQLite {@code SQLITE_BUSY} (5) and
     * {@code SQLITE_BUSY_TIMEOUT} (773), matched exactly. The other busy and locked codes stay a
     * plain concurrency failure. The extended code 773 also gets the concurrency kind, so a retry
     * reads it as before.
     */
    private static void lockWaitKinds(Set<DriverFailureKind> kinds, DatabaseFamily family, String state,
            int vendorCode, boolean isFromServer) {
        if (family == DatabaseFamily.POSTGRESQL && "55P03".equals(state)) {
            kinds.add(DriverFailureKind.LOCK_WAIT_TIMEOUT);
        } else if (family == DatabaseFamily.SQLITE
                && (vendorCode == SqliteResultCodes.BUSY || vendorCode == SqliteResultCodes.BUSY_TIMEOUT)) {
            kinds.add(DriverFailureKind.LOCK_WAIT_TIMEOUT);
            kinds.add(DriverFailureKind.CONCURRENCY);
        }
    }

    // SQLite refuses by PERM or AUTH; PostgreSQL by 42501 and the three role and grant states, counted
    // only with a server answer. Authentication states (28000, 28P01) are not access denied.
    private static void accessDeniedKinds(Set<DriverFailureKind> kinds, DatabaseFamily family, String state,
            int vendorCode, boolean isFromServer) {
        if (family == DatabaseFamily.SQLITE) {
            int primary = SqliteResultCodes.primary(vendorCode);
            if (primary == SqliteResultCodes.PERM || primary == SqliteResultCodes.AUTH) {
                kinds.add(DriverFailureKind.ACCESS_DENIED);
            }
            return;
        }
        if (family == DatabaseFamily.POSTGRESQL && isFromServer
                && ("42501".equals(state) || "0P000".equals(state) || "0L000".equals(state)
                        || "0LP01".equals(state))) {
            kinds.add(DriverFailureKind.ACCESS_DENIED);
        }
    }

    // SQLite reports a disk failure by primary code 10, so its extended forms (3082, 8202, 8458)
    // stay here; PostgreSQL by class 58, which pgjdbc also raises itself (58030), so it needs a server answer.
    private static void ioErrorKinds(Set<DriverFailureKind> kinds, DatabaseFamily family, String state,
            int vendorCode, boolean isFromServer) {
        boolean isSqliteIo = family == DatabaseFamily.SQLITE
                && SqliteResultCodes.primary(vendorCode) == SqliteResultCodes.IOERR;
        boolean isPostgresIo = family == DatabaseFamily.POSTGRESQL && isFromServer
                && "58".equals(stateClass(state));
        if (isSqliteIo || isPostgresIo) {
            kinds.add(DriverFailureKind.IO_ERROR);
        }
    }

    // SQLite: CORRUPT (11) and NOTADB (26) by primary code. PostgreSQL: data_corrupted and
    // index_corrupted, server answers only; XX000 (internal error) stays unclassified.
    private static void corruptionKinds(Set<DriverFailureKind> kinds, DatabaseFamily family, String state,
            int vendorCode, boolean isFromServer) {
        if (family == DatabaseFamily.SQLITE) {
            int primary = SqliteResultCodes.primary(vendorCode);
            if (primary == SqliteResultCodes.CORRUPT || primary == SqliteResultCodes.NOTADB) {
                kinds.add(DriverFailureKind.CORRUPTION);
            }
            return;
        }
        if (family == DatabaseFamily.POSTGRESQL && isFromServer
                && ("XX001".equals(state) || "XX002".equals(state))) {
            kinds.add(DriverFailureKind.CORRUPTION);
        }
    }
}
