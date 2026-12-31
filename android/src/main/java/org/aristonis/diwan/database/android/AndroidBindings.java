// --- about start ---
// desc: Binds the values of one statement and refuses a number that does not match its
//   placeholders.
// outline: bindAll, mayHaveMorePlaceholders
// --- about end ---
package org.aristonis.diwan.database.android;

import android.database.sqlite.SQLiteProgram;
import java.util.List;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.exception.internal.ConnectionErrors;

/**
 * Binds converted values to a statement or query, for {@code AndroidSqliteSession}.
 *
 * <p>Android runs a statement with placeholders left unbound, reading each one as {@code NULL},
 * and has no public call that counts them. It does refuse an index past the last placeholder
 * before it changes anything, so binding one value more than given shows whether a placeholder is
 * left. That refusal is an exception, so the probe runs only when the SQL text could hold more
 * placeholders.
 */
final class AndroidBindings {

    private AndroidBindings() {
    }

    /**
     * Binds the values in order.
     *
     * @param program the statement or query, with nothing bound yet
     * @param sql the SQL text the program was compiled from
     * @param values the values, each {@code null}, a {@code Long}, a {@code Double}, a
     *     {@code byte[]} or a {@code String}
     * @throws DiwanDatabaseException with code {@code BINDING_COUNT_MISMATCH} if the program has
     *     more or fewer placeholders than values
     */
    static void bindAll(SQLiteProgram program, String sql, List<Object> values) {
        try {
            for (int i = 0; i < values.size(); i++) {
                bind(program, i + 1, values.get(i));
            }
        } catch (IllegalArgumentException outOfRange) {
            throw mismatch(program, values.size());
        }
        if (mayHaveMorePlaceholders(sql, values.size())
                && hasPlaceholder(program, values.size() + 1)) {
            throw mismatch(program, values.size());
        }
    }

    /**
     * Tells whether a statement whose first {@code given} placeholders took a value may have more.
     *
     * <p>SQLite starts a placeholder with {@code ?}, {@code :}, {@code @}, {@code $} or {@code #},
     * and without a number after {@code ?} each takes the next index or repeats an earlier one, so
     * there are never more placeholders than these characters. A numbered {@code ?} can take any
     * index. Characters in strings and comments are counted too, which only costs a probe.
     *
     * @param sql the SQL text
     * @param given the number of values, all of them bound
     * @return {@code false} when the statement has exactly {@code given} placeholders
     */
    static boolean mayHaveMorePlaceholders(String sql, int given) {
        int markers = 0;
        for (int i = 0; i < sql.length() && markers <= given; i++) {
            char c = sql.charAt(i);
            if (c == '?') {
                if (i + 1 < sql.length() && sql.charAt(i + 1) >= '0' && sql.charAt(i + 1) <= '9') {
                    return true;
                }
                markers++;
            } else if (c == ':' || c == '@' || c == '$' || c == '#') {
                markers++;
            }
        }
        return markers > given;
    }

    private static void bind(SQLiteProgram program, int index, Object value) {
        if (value == null) {
            program.bindNull(index);
        } else if (value instanceof Long) {
            program.bindLong(index, (Long) value);
        } else if (value instanceof Double) {
            program.bindDouble(index, (Double) value);
        } else if (value instanceof byte[]) {
            program.bindBlob(index, (byte[]) value);
        } else {
            program.bindString(index, (String) value);
        }
    }

    private static boolean hasPlaceholder(SQLiteProgram program, int index) {
        try {
            program.bindNull(index);
            return true;
        } catch (IllegalArgumentException outOfRange) {
            return false;
        }
    }

    // Counted only for the failure: the statement is dropped, so binding over its values is
    // harmless.
    private static DiwanDatabaseException mismatch(SQLiteProgram program, int given) {
        int placeholders = 0;
        while (hasPlaceholder(program, placeholders + 1)) {
            placeholders++;
        }
        return ConnectionErrors.bindingCountMismatch(
                "Placeholders in the statement: " + placeholders + ", values given: " + given,
                placeholders, given);
    }
}
