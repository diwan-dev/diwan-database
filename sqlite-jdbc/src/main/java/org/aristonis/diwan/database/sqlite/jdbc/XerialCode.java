// --- about start ---
// desc: Reads the extended result code of a xerial SQLite exception, the one place that names a
//   xerial type.
// outline: extended
// --- about end ---
package org.aristonis.diwan.database.sqlite.jdbc;

import java.sql.SQLException;
import org.sqlite.SQLiteErrorCode;
import org.sqlite.SQLiteException;

/**
 * Reads the extended SQLite result code that the xerial driver keeps on its exception.
 *
 * <p>Only this class names a xerial type, so the dialect and its failure rules load and work when
 * xerial is absent or too old to have the accessor.
 */
final class XerialCode {

    /** The value of {@link #extended(SQLException)} when the failure carries no extended code. */
    static final int NO_CODE = -1;

    private XerialCode() {
    }

    /**
     * Reads the extended result code of a failure.
     *
     * @param e the failure
     * @return the extended code, or {@link #NO_CODE} when the failure is not a xerial exception, the
     *     driver is too old to give the code, or the code is missing
     */
    static int extended(SQLException e) {
        try {
            if (e instanceof SQLiteException) {
                SQLiteErrorCode code = ((SQLiteException) e).getResultCode();
                return code == null ? NO_CODE : code.code;
            }
            return NO_CODE;
        } catch (LinkageError | RuntimeException failure) {
            return NO_CODE;
        }
    }
}
