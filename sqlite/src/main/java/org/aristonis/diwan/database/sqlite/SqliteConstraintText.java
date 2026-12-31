// --- about start ---
// desc: Reads the constraint name, table and columns from the fixed wording of SQLite error text.
// outline: details, startsWith
// --- about end ---
package org.aristonis.diwan.database.sqlite;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.driver.ConstraintDetails;

/**
 * Reads the constraint details of a SQLite failure from the fixed wording of its error text.
 *
 * <p>Names are schema names, never values. For an unnamed CHECK the key is the check's expression
 * text, still schema and never a value. Column lists are split on {@code ", "} and the first dot,
 * so a name holding either is read wrongly; such names are rare and the result is at worst a wrong
 * or missing column name. Results go through {@link ConstraintDetails#of}, which drops a name that
 * is empty, too long or holding a control character.
 *
 * @apiNote Internal: for drivers in this library.
 */
@Internal
public final class SqliteConstraintText {

    // The text is read from its start, after the optional "[SQLITE_...] description (" lead the
    // SQLite JDBC driver adds, so a marker echoed inside a name is never taken for the constraint
    // text.
    private static final String SQLITE_LEAD = "^(?:\\[[A-Z_0-9]+\\] [^()]*\\()?";
    private static final Pattern SQLITE_LEAD_PATTERN = Pattern.compile(SQLITE_LEAD);
    private static final Pattern SQLITE_COLUMNS = Pattern.compile(
            SQLITE_LEAD
                    + "(?:UNIQUE|NOT NULL) constraint failed: ([^()]*?)(?: \\(code .*)?\\)?\\s*$");
    private static final Pattern SQLITE_CHECK = Pattern.compile(
            SQLITE_LEAD + "CHECK constraint failed: (.*?)(?: \\(code .*|\\)\\s*$|\\s*$)");

    private SqliteConstraintText() {
    }

    /**
     * Reads the details from SQLite error text.
     *
     * <p>{@code UNIQUE} and {@code NOT NULL} failures give the columns after the table dot and the
     * table before it when all parts name the same one, a
     * {@code CHECK} failure gives the constraint name as the key, a foreign key failure gives
     * nothing.
     *
     * @param message the error text, may be {@code null}
     * @return the details, never {@code null}
     */
    public static ConstraintDetails details(String message) {
        if (message == null) {
            return ConstraintDetails.of(null, null, null);
        }
        Matcher columns = SQLITE_COLUMNS.matcher(message);
        if (columns.find()) {
            String list = columns.group(1);
            return ConstraintDetails.of(null, singleTable(list), columnNames(list));
        }
        Matcher check = SQLITE_CHECK.matcher(message);
        if (check.find()) {
            return ConstraintDetails.of(check.group(1), null, null);
        }
        return ConstraintDetails.of(null, null, null);
    }

    /**
     * Tells whether the inner SQLite message starts with a marker, after the optional driver lead,
     * so a marker echoed later in a name or value never counts.
     *
     * @param message the error text, may be {@code null}
     * @param marker the text the inner SQLite message must start with
     * @return {@code true} if the inner message starts with {@code marker}
     */
    public static boolean startsWith(String message, String marker) {
        if (message == null) {
            return false;
        }
        Matcher lead = SQLITE_LEAD_PATTERN.matcher(message);
        return lead.find() && message.startsWith(marker, lead.end());
    }

    private static String singleTable(String list) {
        Set<String> tables = new LinkedHashSet<>();
        for (String part : list.split(",")) {
            String trimmed = part.trim();
            int dot = trimmed.indexOf('.');
            String name = dot < 0 ? null : validName(trimmed.substring(0, dot));
            if (name != null) {
                tables.add(name);
            }
        }
        return tables.size() == 1 ? tables.iterator().next() : null;
    }

    private static List<String> columnNames(String list) {
        List<String> names = new ArrayList<>();
        for (String part : list.split(",")) {
            String trimmed = part.trim();
            int dot = trimmed.indexOf('.');
            String name = dot < 0 ? null : validName(trimmed.substring(dot + 1));
            if (name != null) {
                names.add(name);
            }
        }
        return Collections.unmodifiableList(names);
    }

    // ConstraintDetails.of decides what a valid name is, so a name it drops is dropped here too.
    private static String validName(String name) {
        return ConstraintDetails.of(name, null, null).key().orElse(null);
    }
}
