// --- about start ---
// desc: Maps a failure kind to its stable Diwan error code.
// outline: UNKNOWN, codeOf, kindOf
// --- about end ---
package org.aristonis.diwan.database.driver;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.aristonis.diwan.database.Internal;

/**
 * The table that maps a failure kind to its stable Diwan error code.
 *
 * <p>The rows are in precedence order: when a failure has several kinds, the code of the first row
 * whose kind is present wins. The commit outcome unknown row comes before the lock wait and
 * concurrency rows, so a commit that may have landed never reports a code that invites a retry. The
 * lock wait row comes before the concurrency row, because a lock wait failure carries both kinds and
 * reports the more specific code. Every other row that was
 * added after the first release comes last, so a failure that also has an older kind keeps the
 * older code. The connection unavailable row is the exception: it comes before the insufficient
 * resources row, because a full server carries both kinds and must report the code that says a later
 * try may work. Codes are public API and are never renumbered or reused.
 *
 * @apiNote Internal: the table is read through {@code DiwanError}; only the codes are public.
 */
@Internal
public final class DiwanErrorCodes {

    /** The code of a failure Diwan does not recognise. */
    public static final String UNKNOWN = "DWN-UNK-0000";

    private static final List<Row> ROWS = Collections.unmodifiableList(Arrays.asList(
        new Row(DriverFailureKind.UNIQUE_VIOLATION, "DWN-CST-0001"),
        new Row(DriverFailureKind.FOREIGN_KEY_VIOLATION, "DWN-CST-0002"),
        new Row(DriverFailureKind.CHECK_VIOLATION, "DWN-CST-0003"),
        new Row(DriverFailureKind.NOT_NULL_VIOLATION, "DWN-CST-0004"),
        new Row(DriverFailureKind.COMMIT_OUTCOME_UNKNOWN, "DWN-TXN-0003"),
        new Row(DriverFailureKind.LOCK_WAIT_TIMEOUT, "DWN-TXN-0002"),
        new Row(DriverFailureKind.CONCURRENCY, "DWN-TXN-0001"),
        new Row(DriverFailureKind.CONNECTION_LOST, "DWN-CNX-0001"),
        new Row(DriverFailureKind.CANCELLED, "DWN-QRY-0001"),
        new Row(DriverFailureKind.CORRUPTION, "DWN-STO-0002"),
        new Row(DriverFailureKind.IO_ERROR, "DWN-STO-0001"),
        new Row(DriverFailureKind.CONNECTION_UNAVAILABLE, "DWN-CNX-0002"),
        new Row(DriverFailureKind.INSUFFICIENT_RESOURCES, "DWN-RES-0001"),
        new Row(DriverFailureKind.READ_ONLY, "DWN-ACC-0001"),
        new Row(DriverFailureKind.ACCESS_DENIED, "DWN-ACC-0002"),
        new Row(DriverFailureKind.DATA_EXCEPTION, "DWN-DAT-0001")
    ));

    private DiwanErrorCodes() {
    }

    /**
     * Picks the code for a set of kinds by precedence.
     *
     * @param kinds the kinds of the failure, may be {@code null} or empty
     * @return the code of the first row in the table whose kind is present, else {@link #UNKNOWN}
     */
    public static String codeOf(Set<DriverFailureKind> kinds) {
        if (kinds == null) {
            return UNKNOWN;
        }
        for (Row row : ROWS) {
            if (kinds.contains(row.kind)) {
                return row.code;
            }
        }
        return UNKNOWN;
    }

    /**
     * Finds the kind a code stands for.
     *
     * @param code a Diwan error code
     * @return the kind, or an empty optional for {@link #UNKNOWN} or any other text
     */
    public static Optional<DriverFailureKind> kindOf(String code) {
        for (Row row : ROWS) {
            if (row.code.equals(code)) {
                return Optional.of(row.kind);
            }
        }
        return Optional.empty();
    }

    private static final class Row {

        private final DriverFailureKind kind;
        private final String code;

        Row(DriverFailureKind kind, String code) {
            this.kind = kind;
            this.code = code;
        }
    }
}
