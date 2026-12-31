// --- about start ---
// desc: Describes the tables one committed unit of work changed, with the kinds of change.
// outline: connectionName, tables, kinds, touches, touchesAny, toString
// --- about end ---
package org.aristonis.diwan.database.event;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.exception.internal.QueryErrors;

/**
 * Describes the tables one committed unit of work changed, and how.
 *
 * <p>Table names are kept as given and in the order of the change. Lookups ignore case.
 * Instances are immutable and safe to share between threads.
 */
public final class TablesChanged {

    private final String connectionName;
    private final Map<String, Set<TableChangeKind>> changes;
    private final Map<String, Set<TableChangeKind>> byLowerName;

    /**
     * Creates an event; the map and every kind set in it are copied.
     *
     * @param connectionName the connection's name, never {@code null}
     * @param changes the changed tables in change order, each with its kinds, never {@code null}
     * @throws DiwanDatabaseException with code {@code INVALID_TABLE_NAME} if a table name is blank
     */
    @Internal
    public TablesChanged(String connectionName, Map<String, Set<TableChangeKind>> changes) {
        this.connectionName = Objects.requireNonNull(connectionName, "connectionName");
        Objects.requireNonNull(changes, "changes");
        Map<String, Set<TableChangeKind>> copy = new LinkedHashMap<>();
        Map<String, Set<TableChangeKind>> lower = new LinkedHashMap<>();
        for (Map.Entry<String, Set<TableChangeKind>> entry : changes.entrySet()) {
            String table = Objects.requireNonNull(entry.getKey(), "table");
            if (table.trim().isEmpty()) {
                throw QueryErrors.invalidTableName("a changed table name must not be blank");
            }
            Set<TableChangeKind> kinds = Objects.requireNonNull(entry.getValue(), "kinds");
            Set<TableChangeKind> frozen = Collections.unmodifiableSet(copyKinds(kinds));
            copy.put(table, frozen);
            lower.merge(table.toLowerCase(Locale.ROOT), frozen, TablesChanged::union);
        }
        this.changes = Collections.unmodifiableMap(copy);
        this.byLowerName = Collections.unmodifiableMap(lower);
    }

    private static Set<TableChangeKind> copyKinds(Set<TableChangeKind> kinds) {
        Set<TableChangeKind> copy = EnumSet.noneOf(TableChangeKind.class);
        copy.addAll(kinds);
        return copy;
    }

    private static Set<TableChangeKind> union(Set<TableChangeKind> a, Set<TableChangeKind> b) {
        Set<TableChangeKind> merged = copyKinds(a);
        merged.addAll(b);
        return Collections.unmodifiableSet(merged);
    }

    /**
     * Returns the name of the connection that committed the change.
     *
     * @return the connection name, never {@code null}
     */
    public String connectionName() {
        return connectionName;
    }

    /**
     * Returns the changed tables in the order they were changed.
     *
     * @return an unmodifiable set of table names, never {@code null}
     */
    public Set<String> tables() {
        return changes.keySet();
    }

    /**
     * Returns the kinds of change a table saw, ignoring the case of the name.
     *
     * @param table the table name, never {@code null}
     * @return an unmodifiable set of kinds, empty when the event does not touch the table
     * @throws NullPointerException if {@code table} is {@code null}
     */
    public Set<TableChangeKind> kinds(String table) {
        Objects.requireNonNull(table, "table");
        Set<TableChangeKind> kinds = byLowerName.get(table.toLowerCase(Locale.ROOT));
        return kinds == null ? Collections.<TableChangeKind>emptySet() : kinds;
    }

    /**
     * Tells whether the event changed a table, ignoring the case of the name.
     *
     * @param table the table name, never {@code null}
     * @return {@code true} if the table is in the event
     * @throws NullPointerException if {@code table} is {@code null}
     */
    public boolean touches(String table) {
        Objects.requireNonNull(table, "table");
        return byLowerName.containsKey(table.toLowerCase(Locale.ROOT));
    }

    /**
     * Tells whether the event changed at least one of the given tables, ignoring case.
     *
     * @param tables the table names, never {@code null}
     * @return {@code true} if one of them is in the event, {@code false} for an empty collection
     * @throws NullPointerException if {@code tables} or one of its elements is {@code null}
     */
    public boolean touchesAny(Collection<String> tables) {
        Objects.requireNonNull(tables, "tables");
        for (String table : tables) {
            if (touches(table)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public String toString() {
        return "TablesChanged{connection=" + connectionName + ", tables={"
                + String.join(", ", changes.entrySet().stream()
                        .map(e -> e.getKey() + "=" + e.getValue()).toArray(String[]::new))
                + "}}";
    }
}
