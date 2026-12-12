// --- about start ---
// desc: Names the SQLite result codes that Diwan classifies, for failure messages.
// outline: codeName, exactName
// --- about end ---
package org.aristonis.diwan.database.sqlite;

import java.util.Optional;
import org.aristonis.diwan.database.Internal;

/**
 * Names the SQLite result codes that Diwan classifies, such as {@code SQLITE_BUSY}.
 *
 * <p>The names go into the message of a driver failure. Only the codes Diwan classifies have a
 * name here.
 *
 * @apiNote Internal: for drivers in this library.
 */
@Internal
public final class SqliteCodeNames {

    private static final int PRIMARY_CODE_MASK = 0xff;

    private static final int SQLITE_CONSTRAINT = 19;
    private static final int SQLITE_CONSTRAINT_CHECK = 275;
    private static final int SQLITE_CONSTRAINT_NOTNULL = 1299;
    private static final int SQLITE_CONSTRAINT_FOREIGNKEY = 787;
    private static final int SQLITE_CONSTRAINT_PRIMARYKEY = 1555;
    private static final int SQLITE_CONSTRAINT_UNIQUE = 2067;

    private SqliteCodeNames() {
    }

    /**
     * Returns the name of a SQLite result code that Diwan classifies.
     *
     * <p>The exact code is tried first, so an extended code such as {@code 2067} gets its own
     * name. When it has none, the primary code ({@code code & 0xff}) is tried, which covers
     * drivers that report only primary codes.
     *
     * @param code the SQLite result code, primary or extended
     * @return the name, such as {@code SQLITE_BUSY}, or an empty optional when Diwan has none
     */
    public static Optional<String> codeName(int code) {
        String name = exactName(code);
        if (name == null) {
            name = exactName(code & PRIMARY_CODE_MASK);
        }
        return Optional.ofNullable(name);
    }

    /**
     * Returns the name Diwan has for exactly this code, without falling back to its primary code.
     *
     * @param code the SQLite result code, primary or extended
     * @return the name, or {@code null} when Diwan has none for this exact code
     */
    public static String exactName(int code) {
        switch (code) {
            case SqliteResultCodes.BUSY:
                return "SQLITE_BUSY";
            case SqliteResultCodes.LOCKED:
                return "SQLITE_LOCKED";
            case SqliteResultCodes.PERM:
                return "SQLITE_PERM";
            case SqliteResultCodes.IOERR:
                return "SQLITE_IOERR";
            case SqliteResultCodes.CORRUPT:
                return "SQLITE_CORRUPT";
            case SqliteResultCodes.AUTH:
                return "SQLITE_AUTH";
            case SqliteResultCodes.NOTADB:
                return "SQLITE_NOTADB";
            case SqliteResultCodes.BUSY_TIMEOUT:
                return "SQLITE_BUSY_TIMEOUT";
            case SqliteResultCodes.NOMEM:
                return "SQLITE_NOMEM";
            case SqliteResultCodes.READONLY:
                return "SQLITE_READONLY";
            case SqliteResultCodes.FULL:
                return "SQLITE_FULL";
            case SqliteResultCodes.TOOBIG:
                return "SQLITE_TOOBIG";
            case SqliteResultCodes.MISMATCH:
                return "SQLITE_MISMATCH";
            case SQLITE_CONSTRAINT:
                return "SQLITE_CONSTRAINT";
            case SQLITE_CONSTRAINT_FOREIGNKEY:
                return "SQLITE_CONSTRAINT_FOREIGNKEY";
            case SQLITE_CONSTRAINT_PRIMARYKEY:
                return "SQLITE_CONSTRAINT_PRIMARYKEY";
            case SQLITE_CONSTRAINT_CHECK:
                return "SQLITE_CONSTRAINT_CHECK";
            case SQLITE_CONSTRAINT_NOTNULL:
                return "SQLITE_CONSTRAINT_NOTNULL";
            case SQLITE_CONSTRAINT_UNIQUE:
                return "SQLITE_CONSTRAINT_UNIQUE";
            default:
                return null;
        }
    }
}
