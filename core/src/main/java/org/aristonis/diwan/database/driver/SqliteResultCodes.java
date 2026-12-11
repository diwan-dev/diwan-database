// --- about start ---
// desc: The SQLite primary result codes that Diwan classifies, and the way to reduce a code to
//   its primary part.
// outline: PERM, BUSY, LOCKED, CONSTRAINT, NOMEM, READONLY, IOERR, CORRUPT, FULL, TOOBIG,
//   MISMATCH, AUTH, NOTADB, BUSY_TIMEOUT, primary
// --- about end ---
package org.aristonis.diwan.database.driver;

import org.aristonis.diwan.database.Internal;

/**
 * The SQLite result codes that Diwan classifies.
 *
 * <p>SQLite reports a primary code in its low byte and an extended code above it. The family
 * decides whether a vendor number is a SQLite code, so {@link #primary(int)} must only be applied
 * after the database was identified as SQLite: another database's number can have the same low
 * byte.
 *
 * @apiNote Internal: for drivers in this library.
 */
@Internal
public final class SqliteResultCodes {

    /** The mask that keeps the primary part of a result code. */
    private static final int PRIMARY_MASK = 0xff;

    /** {@code SQLITE_PERM}: the access permission was denied. */
    public static final int PERM = 3;

    /** {@code SQLITE_BUSY}: another connection holds the lock the call needs. */
    public static final int BUSY = 5;

    /** {@code SQLITE_LOCKED}: a table of the same connection or shared cache is locked. */
    public static final int LOCKED = 6;

    /** {@code SQLITE_NOMEM}: SQLite could not allocate memory. */
    public static final int NOMEM = 7;

    /** {@code SQLITE_READONLY}: the database is read-only. */
    public static final int READONLY = 8;

    /** {@code SQLITE_IOERR}: the disk failed during a read or a write. */
    public static final int IOERR = 10;

    /** {@code SQLITE_CORRUPT}: the database file is malformed. */
    public static final int CORRUPT = 11;

    /** {@code SQLITE_FULL}: the database or its disk is full. */
    public static final int FULL = 13;

    /** {@code SQLITE_TOOBIG}: a string or blob is larger than SQLite accepts. */
    public static final int TOOBIG = 18;

    /** {@code SQLITE_CONSTRAINT}: a constraint was violated; extended codes name which one. */
    public static final int CONSTRAINT = 19;

    /** {@code SQLITE_MISMATCH}: a value has the wrong data type. */
    public static final int MISMATCH = 20;

    /** {@code SQLITE_AUTH}: an authorization callback refused the statement. */
    public static final int AUTH = 23;

    /** {@code SQLITE_NOTADB}: the file is not a database file. */
    public static final int NOTADB = 26;

    /** {@code SQLITE_BUSY_TIMEOUT}: the extended code of a busy wait that ran out of time. */
    public static final int BUSY_TIMEOUT = 773;

    private SqliteResultCodes() {
    }

    /**
     * Reduces a SQLite result code to its primary code.
     *
     * @param code a primary or extended SQLite result code
     * @return the primary part, the low byte of {@code code}
     */
    public static int primary(int code) {
        return code & PRIMARY_MASK;
    }
}
