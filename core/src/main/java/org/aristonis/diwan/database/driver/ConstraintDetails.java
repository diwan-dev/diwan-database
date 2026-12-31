// --- about start ---
// desc: Reads the constraint name, table and columns of a constraint failure.
// outline: key, table, columns, of
// --- about end ---
package org.aristonis.diwan.database.driver;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import org.aristonis.diwan.database.Internal;

/**
 * Reads the constraint name and column names of a constraint failure.
 *
 * <p>A dialect reads the names itself and passes them to {@link #of}, which drops a name that is
 * empty, longer than {@value #MAX_NAME_LENGTH} characters or holding a control character. Names
 * are schema names, never values.
 *
 * @apiNote Internal: for drivers in this library.
 */
@Internal
public final class ConstraintDetails {

    private static final int MAX_NAME_LENGTH = 128;

    private final String key;
    private final List<String> columns;
    private final String table;

    private ConstraintDetails(String key, List<String> columns, String table) {
        this.key = key;
        this.columns = columns;
        this.table = table;
    }

    /**
     * Builds the details of a constraint failure from names a dialect read itself.
     *
     * @param key the constraint name, or {@code null} when unknown; dropped if not a valid name
     * @param table the table name, or {@code null} when unknown; dropped if not a valid name
     * @param columns the column names, or {@code null} for none; copied, and a name that is not
     *     valid is left out
     * @return the details, never {@code null}
     */
    @Internal
    public static ConstraintDetails of(String key, String table, List<String> columns) {
        List<String> kept = new ArrayList<>();
        if (columns != null) {
            for (String column : columns) {
                String name = clean(column);
                if (name != null) {
                    kept.add(name);
                }
            }
        }
        List<String> copy = kept.isEmpty()
                ? Collections.<String>emptyList()
                : Collections.unmodifiableList(kept);
        return new ConstraintDetails(clean(key), copy, clean(table));
    }

    /**
     * Returns the constraint name.
     *
     * @return the name, or an empty optional when there is none
     */
    public Optional<String> key() {
        return Optional.ofNullable(key);
    }

    /**
     * Returns the table name.
     *
     * @return the name, or an empty optional when there is none or the failure named several tables
     */
    public Optional<String> table() {
        return Optional.ofNullable(table);
    }

    /**
     * Returns the column names.
     *
     * @return an unmodifiable list, possibly empty
     */
    public List<String> columns() {
        return columns;
    }

    private static String clean(Object value) {
        if (!(value instanceof String)) {
            return null;
        }
        String name = (String) value;
        if (name.isEmpty() || name.length() > MAX_NAME_LENGTH) {
            return null;
        }
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c < ' ' || c == '\u007f' || c == '\u0085' || c == ' ' || c == ' ') {
                return null;
            }
        }
        return name;
    }
}
