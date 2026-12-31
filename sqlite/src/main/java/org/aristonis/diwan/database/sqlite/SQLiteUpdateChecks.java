// --- about start ---
// desc: Refuses the values a watched SQLite update cannot write without losing track of its rows.
// outline: requireRowidUnchanged, requireSameInEveryChunk
// --- about end ---
package org.aristonis.diwan.database.sqlite;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.aristonis.diwan.database.Expression;
import org.aristonis.diwan.database.exception.internal.QueryErrors;
import org.aristonis.diwan.database.query.Builder;
import org.aristonis.diwan.database.query.QueryGrammar;

/** The checks the values of a watched update pass before a row is changed. */
final class SQLiteUpdateChecks {

    private static final Pattern AMOUNT = Pattern.compile("-?\\d+(\\.\\d+)?");
    // The names SQLite gives the rowid of a table that has no column of that name.
    private static final List<String> ROWID_NAMES = Arrays.asList("rowid", "_rowid_", "oid");

    private SQLiteUpdateChecks() {
    }

    /** Refuses values that set the rowid of a table whose key is the rowid under another name. */
    static void requireRowidUnchanged(Builder query, SQLiteRowKeys table,
            Collection<String> names, List<String> key) {
        if (key.size() != 1 || !table.isRowidAlias(key.get(0))) {
            return;
        }
        for (String name : names) {
            String column = name.substring(name.lastIndexOf('.') + 1);
            if (ROWID_NAMES.contains(column.toLowerCase(Locale.ROOT))
                    && !table.column(column).isPresent()) {
                throw QueryErrors.rowKeyChanged(query.getFrom(), column);
            }
        }
    }

    /**
     * Refuses values that each statement of an update split over several would compute again: a
     * subquery, or an {@code Expression} that is not an increment or decrement.
     */
    static void requireSameInEveryChunk(QueryGrammar grammar, Map<String, ?> values) {
        for (Map.Entry<String, ?> entry : values.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Builder || (value instanceof Expression
                    && !isStep(grammar.wrap(entry.getKey()), ((Expression) value).sql()))) {
                throw QueryErrors.rowChangeUnsupported("the update changes more rows than one"
                        + " statement takes, so a raw value or subquery would be computed again"
                        + " for each statement");
            }
        }
    }

    // What increment and decrement write: the column plus or minus a number, which gives each row
    // the same result in whichever statement changes it.
    private static boolean isStep(String column, String sql) {
        for (String operator : new String[] {" + ", " - "}) {
            String start = column + operator;
            if (sql.startsWith(start) && AMOUNT.matcher(sql.substring(start.length())).matches()) {
                return true;
            }
        }
        return false;
    }
}
