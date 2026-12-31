// --- about start ---
// desc: Turns Android SQLite exceptions into driver failures, with the codes and kinds Diwan
//   reports.
// --- about end ---
package org.aristonis.diwan.database.android;

import android.database.sqlite.SQLiteAccessPermException;
import android.database.sqlite.SQLiteBlobTooBigException;
import android.database.sqlite.SQLiteConstraintException;
import android.database.sqlite.SQLiteDatabaseCorruptException;
import android.database.sqlite.SQLiteDatabaseLockedException;
import android.database.sqlite.SQLiteDatatypeMismatchException;
import android.database.sqlite.SQLiteDiskIOException;
import android.database.sqlite.SQLiteException;
import android.database.sqlite.SQLiteFullException;
import android.database.sqlite.SQLiteOutOfMemoryException;
import android.database.sqlite.SQLiteReadOnlyDatabaseException;
import java.util.EnumSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.aristonis.diwan.database.driver.ConstraintDetails;
import org.aristonis.diwan.database.driver.DataReason;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.driver.DriverFailureMessages;
import org.aristonis.diwan.database.exception.DiwanError;
import org.aristonis.diwan.database.exception.DriverException;
import org.aristonis.diwan.database.sqlite.SqliteCodeNames;
import org.aristonis.diwan.database.sqlite.SqliteConstraintText;
import org.aristonis.diwan.database.sqlite.SqliteResultCodes;

/** Turns Android's SQLite exceptions into driver failures, the way the JDBC driver does for SQLite. */
final class AndroidSqliteFailures {

    private static final int SQLITE_CONSTRAINT_UNIQUE = 2067;
    private static final int SQLITE_CONSTRAINT_PRIMARYKEY = 1555;
    private static final int PRIMARY_CODE_MASK = 0xff;

    // Android writes "<message> (code 2067 SQLITE_CONSTRAINT_UNIQUE)", or "(code 2067)" on older
    // versions, then ": <native detail>" when the native layer adds one. Only a marker followed by the end
    // or by ": " is read: a "(code 5)" inside a name or a value is not a result code.
    private static final Pattern CODE = Pattern.compile("\\(code (\\d+)(?: [A-Z_0-9]+)?\\)(?=\\s*$|: )");
    private static final String[] UNIQUE_MARKERS = {"UNIQUE constraint failed", "PRIMARY KEY must be unique"};
    private static final int SQLITE_CONSTRAINT_FOREIGNKEY = 787;
    private static final int SQLITE_CONSTRAINT_CHECK = 275;
    private static final int SQLITE_CONSTRAINT_NOTNULL = 1299;
    private static final String CHECK_MARKER = "CHECK constraint failed";
    private static final String NOT_NULL_MARKER = "NOT NULL constraint failed";
    private static final String FOREIGN_KEY_MARKER = "FOREIGN KEY constraint failed";

    private AndroidSqliteFailures() {
    }

    static DriverException translate(RuntimeException failure) {
        String text = failure.getMessage() == null ? "" : failure.getMessage();
        int code = code(text);
        Set<DriverFailureKind> kinds = EnumSet.noneOf(DriverFailureKind.class);
        if (failure instanceof SQLiteConstraintException) {
            constraintKinds(code, text, kinds);
        }
        if (failure instanceof SQLiteDatabaseLockedException
                || (code & PRIMARY_CODE_MASK) == SqliteResultCodes.BUSY || (code & PRIMARY_CODE_MASK) == SqliteResultCodes.LOCKED) {
            kinds.add(DriverFailureKind.CONCURRENCY);
        }
        dataKinds(failure, code, kinds);
        readOnlyKinds(failure, code, kinds);
        resourceKinds(failure, code, kinds);
        lockWaitKinds(failure, code, kinds);
        accessDeniedKinds(failure, code, kinds);
        ioErrorKinds(failure, code, kinds);
        corruptionKinds(failure, code, kinds);
        String codeName = SqliteCodeNames.codeName(code).orElse(null);
        ConstraintDetails details = SqliteConstraintText.details(hasDetailKind(kinds) ? text : null);
        DiwanError error = DiwanError.of(kinds, details.key().orElse(null), details.table().orElse(null),
                details.columns());
        DriverException translated = new DriverException(
                DriverFailureMessages.message(kinds, null, code, codeName, error), null, code,
                failure.getMessage(), failure, kinds, error.key().orElse(null), error.table().orElse(null), error.columns());
        DataReason reason = dataReasonOf(failure, code);
        return reason == null ? translated : translated.withDataReason(reason);
    }

    /**
     * Adds the constraint kind. A parsed extended code decides alone; the text markers are read only
     * when no code was parsed or the code is the bare primary constraint code, and then only at the
     * start of the message, so a name that echoes a marker cannot add a second kind.
     */
    private static void constraintKinds(int code, String text, Set<DriverFailureKind> kinds) {
        boolean isTextDecided = code == 0 || code == SqliteResultCodes.CONSTRAINT;
        if (code == SQLITE_CONSTRAINT_UNIQUE || code == SQLITE_CONSTRAINT_PRIMARYKEY
                || isTextDecided && isUniqueText(text)) {
            kinds.add(DriverFailureKind.UNIQUE_VIOLATION);
        }
        if (code == SQLITE_CONSTRAINT_FOREIGNKEY || isTextDecided && startsWith(text, FOREIGN_KEY_MARKER)) {
            kinds.add(DriverFailureKind.FOREIGN_KEY_VIOLATION);
        }
        if (code == SQLITE_CONSTRAINT_CHECK || isTextDecided && startsWith(text, CHECK_MARKER)) {
            kinds.add(DriverFailureKind.CHECK_VIOLATION);
        }
        if (code == SQLITE_CONSTRAINT_NOTNULL || isTextDecided && startsWith(text, NOT_NULL_MARKER)) {
            kinds.add(DriverFailureKind.NOT_NULL_VIOLATION);
        }
    }

    private static boolean hasDetailKind(Set<DriverFailureKind> kinds) {
        return kinds.contains(DriverFailureKind.UNIQUE_VIOLATION)
                || kinds.contains(DriverFailureKind.CHECK_VIOLATION)
                || kinds.contains(DriverFailureKind.NOT_NULL_VIOLATION);
    }

    /**
     * Adds the data exception kind. The exception class decides first; the parsed code is the
     * fallback for a plain {@code SQLiteException}.
     */
    private static void dataKinds(RuntimeException failure, int code, Set<DriverFailureKind> kinds) {
        if (dataReasonOf(failure, code) != null) {
            kinds.add(DriverFailureKind.DATA_EXCEPTION);
        }
    }

    /** Adds the read-only kind, by exception class first and then by the parsed code. */
    private static void readOnlyKinds(RuntimeException failure, int code, Set<DriverFailureKind> kinds) {
        if (failure instanceof SQLiteReadOnlyDatabaseException
                || SqliteResultCodes.primary(code)
                        == SqliteResultCodes.READONLY) {
            kinds.add(DriverFailureKind.READ_ONLY);
        }
    }

    /** Adds the insufficient resources kind, by exception class first and then by the parsed code. */
    private static void resourceKinds(RuntimeException failure, int code, Set<DriverFailureKind> kinds) {
        int primary = SqliteResultCodes.primary(code);
        if (failure instanceof SQLiteOutOfMemoryException
                || failure instanceof SQLiteFullException
                || primary == SqliteResultCodes.NOMEM
                || primary == SqliteResultCodes.FULL) {
            kinds.add(DriverFailureKind.INSUFFICIENT_RESOURCES);
        }
    }

    /**
     * Adds the lock wait kind. The parsed code decides whenever one was parsed: exactly 5 or 773 is a
     * lock wait, any other code (6, 261, 262, 517) is not, even for the class that covers both busy and
     * locked. The class decides only when no code was parsed.
     */
    private static void lockWaitKinds(RuntimeException failure, int code, Set<DriverFailureKind> kinds) {
        boolean isLockWait = code == 0
                ? failure instanceof SQLiteDatabaseLockedException
                : code == SqliteResultCodes.BUSY || code == SqliteResultCodes.BUSY_TIMEOUT;
        if (isLockWait) {
            kinds.add(DriverFailureKind.LOCK_WAIT_TIMEOUT);
            kinds.add(DriverFailureKind.CONCURRENCY);
        }
    }

    /** Adds the access denied kind, by exception class first and then by the parsed code (AUTH has no class). */
    private static void accessDeniedKinds(RuntimeException failure, int code, Set<DriverFailureKind> kinds) {
        int primary = SqliteResultCodes.primary(code);
        if (failure instanceof SQLiteAccessPermException
                || primary == SqliteResultCodes.PERM
                || primary == SqliteResultCodes.AUTH) {
            kinds.add(DriverFailureKind.ACCESS_DENIED);
        }
    }

    /** Adds the I/O error kind, by exception class first and then by the parsed code. */
    private static void ioErrorKinds(RuntimeException failure, int code, Set<DriverFailureKind> kinds) {
        if (failure instanceof SQLiteDiskIOException
                || SqliteResultCodes.primary(code) == SqliteResultCodes.IOERR) {
            kinds.add(DriverFailureKind.IO_ERROR);
        }
    }

    /** Adds the corruption kind, by exception class first and then by the parsed code. */
    private static void corruptionKinds(RuntimeException failure, int code, Set<DriverFailureKind> kinds) {
        int primary = SqliteResultCodes.primary(code);
        if (failure instanceof SQLiteDatabaseCorruptException
                || primary == SqliteResultCodes.CORRUPT
                || primary == SqliteResultCodes.NOTADB) {
            kinds.add(DriverFailureKind.CORRUPTION);
        }
    }

    /** Gives the reason of a data exception, or {@code null} when the failure is not one. */
    private static DataReason dataReasonOf(RuntimeException failure, int code) {
        if (failure instanceof SQLiteBlobTooBigException) {
            return DataReason.VALUE_TOO_LONG;
        }
        if (failure instanceof SQLiteDatatypeMismatchException) {
            return DataReason.INVALID_VALUE;
        }
        if (!(failure instanceof SQLiteException)) {
            return null;
        }
        int primary = SqliteResultCodes.primary(code);
        if (primary == SqliteResultCodes.TOOBIG) {
            return DataReason.VALUE_TOO_LONG;
        }
        return primary == SqliteResultCodes.MISMATCH
                ? DataReason.INVALID_VALUE : null;
    }

    static boolean isSqliteFailure(RuntimeException failure) {
        return failure instanceof SQLiteException;
    }

    private static int code(String text) {
        Matcher matcher = CODE.matcher(text);
        if (!matcher.find()) {
            return 0;
        }
        try {
            return Integer.parseInt(matcher.group(1));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static boolean startsWith(String text, String marker) {
        return SqliteConstraintText.startsWith(text, marker);
    }

    private static boolean isUniqueText(String text) {
        for (String marker : UNIQUE_MARKERS) {
            if (startsWith(text, marker)) {
                return true;
            }
        }
        return false;
    }
}
