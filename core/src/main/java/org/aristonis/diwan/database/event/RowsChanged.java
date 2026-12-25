// --- about start ---
// desc: Describes the rows one write changed in one table, for the row hooks.
// outline: connectionName, table, kind, keys, columns, isEveryRowKnown, toString
// --- about end ---
package org.aristonis.diwan.database.event;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.exception.internal.QueryErrors;

/**
 * Describes the rows one write changed in one table.
 *
 * <p>A very large write may be described by more than one instance, each with other rows, and the
 * hook is then called once for each.
 *
 * <p>Instances are safe to share between threads. The maps and sets are read-only copies; the key
 * values themselves are not copied.
 */
public final class RowsChanged {

    private final String connectionName;
    private final String table;
    private final RowChangeKind kind;
    private final List<Map<String, Object>> keys;
    private final Set<String> columns;
    private final boolean isEveryRowKnown;

    /**
     * Creates a change; the key maps and the column names are copied.
     *
     * @param connectionName the connection's name, never {@code null}
     * @param table the table without alias, never {@code null} or blank
     * @param kind what the write did, never {@code null}
     * @param keys one map per row from key column to value, in key column order, never
     *     {@code null}; empty when not every row is known
     * @param columns the changed columns, never {@code null}
     * @param isEveryRowKnown whether {@code keys} names every changed row
     * @throws NullPointerException if an argument, a key map or a column is {@code null}
     * @throws DiwanDatabaseException with code {@code INVALID_TABLE_NAME} if {@code table} is blank
     */
    @Internal
    public RowsChanged(String connectionName, String table, RowChangeKind kind,
            List<Map<String, Object>> keys, Collection<String> columns, boolean isEveryRowKnown) {
        this.connectionName = Objects.requireNonNull(connectionName, "connectionName");
        this.table = Objects.requireNonNull(table, "table");
        if (table.trim().isEmpty()) {
            throw QueryErrors.invalidTableName("a changed table name must not be blank");
        }
        this.kind = Objects.requireNonNull(kind, "kind");
        this.keys = copyKeys(Objects.requireNonNull(keys, "keys"));
        this.columns = copyColumns(Objects.requireNonNull(columns, "columns"));
        this.isEveryRowKnown = isEveryRowKnown;
    }

    private static List<Map<String, Object>> copyKeys(List<Map<String, Object>> keys) {
        List<Map<String, Object>> copy = new ArrayList<>(keys.size());
        for (Map<String, Object> key : keys) {
            Objects.requireNonNull(key, "key");
            copy.add(Collections.unmodifiableMap(new LinkedHashMap<>(key)));
        }
        return Collections.unmodifiableList(copy);
    }

    private static Set<String> copyColumns(Collection<String> columns) {
        Set<String> copy = new LinkedHashSet<>();
        for (String column : columns) {
            copy.add(Objects.requireNonNull(column, "column"));
        }
        return Collections.unmodifiableSet(copy);
    }

    /**
     * Returns the name of the connection the write ran on.
     *
     * @return the connection name, never {@code null}
     */
    public String connectionName() {
        return connectionName;
    }

    /**
     * Returns the changed table as the write named it: without alias, with the schema when one was
     * written, and without the table prefix.
     *
     * @return the table name, never {@code null}
     */
    public String table() {
        return table;
    }

    /**
     * Returns what the write did.
     *
     * @return the kind of change, never {@code null}
     */
    public RowChangeKind kind() {
        return kind;
    }

    /**
     * Returns the key of every changed row, each from key column to the value the database
     * returned.
     *
     * @return an unmodifiable list of unmodifiable maps in key column order, never {@code null};
     *     empty when {@link #isEveryRowKnown()} is {@code false}
     */
    public List<Map<String, Object>> keys() {
        return keys;
    }

    /**
     * Returns the columns an update or an upsert set.
     *
     * @return an unmodifiable set in statement order, never {@code null}; empty for other writes
     */
    public Set<String> columns() {
        return columns;
    }

    /**
     * Tells whether {@link #keys()} names every changed row. A truncate and a raw SQL report
     * cannot name them.
     *
     * @return {@code false} when the changed rows are not known
     */
    public boolean isEveryRowKnown() {
        return isEveryRowKnown;
    }

    // Key values are row data, so only their number is printed.
    @Override
    public String toString() {
        return "RowsChanged{connection=" + connectionName + ", table=" + table + ", kind=" + kind
                + ", rows=" + keys.size() + ", columns=" + columns
                + ", everyRowKnown=" + isEveryRowKnown + "}";
    }
}
