// --- about start ---
// desc: Reports the table a query builder write changed to the connection that ran it.
// outline: TableChanges, report, reportAll, withoutAlias
// --- about end ---
package org.aristonis.diwan.database.internal;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.event.TableChangeKind;

/**
 * Passes the table of a finished builder write to its connection, which fires or defers the
 * table change event. For the query package only; not part of the API.
 */
@Internal
public final class TableChanges {

    // The look-behind and the possessive quantifiers keep a long run of spaces linear.
    private static final Pattern TRAILING_ALIAS =
            Pattern.compile("(?<!\\s)\\s++as\\s++\\S++\\s*+$", Pattern.CASE_INSENSITIVE);

    private TableChanges() {
    }

    /**
     * Reports that {@code kinds} of change hit the table named by {@code from}. The trailing
     * {@code as alias} is removed and the schema is kept; the table prefix is not added. A
     * connection that is not one of the library's own connections ignores the report, and so
     * does an empty {@code kinds}.
     *
     * @param connection the connection the write ran on
     * @param from the table expression of the builder, with an optional alias
     * @param kinds the kinds of change the statement made
     * @throws NullPointerException if {@code connection}, {@code from} or {@code kinds} is
     *     {@code null}
     */
    public static void report(Connection connection, String from, TableChangeKind... kinds) {
        Objects.requireNonNull(connection, "connection");
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(kinds, "kinds");
        if (kinds.length == 0 || !(connection instanceof AbstractConnection)) {
            return;
        }
        Set<TableChangeKind> set = EnumSet.noneOf(TableChangeKind.class);
        set.addAll(Arrays.asList(kinds));
        ((AbstractConnection) connection).recordTableChanges(Collections.singletonMap(withoutAlias(from), set));
    }

    /**
     * Reports one change of {@code kind} to every table in {@code tables} as a single event. Each
     * name follows the alias rule of {@link #report}; a connection that is not one of the
     * library's own connections ignores the report.
     *
     * @param connection the connection the write ran on
     * @param tables the table expressions, each with an optional alias
     * @param kind the kind of change the statements made
     * @throws NullPointerException if {@code connection}, {@code tables}, a table or {@code kind}
     *     is {@code null}
     */
    public static void reportAll(Connection connection, Collection<String> tables,
            TableChangeKind kind) {
        Objects.requireNonNull(connection, "connection");
        Objects.requireNonNull(tables, "tables");
        Objects.requireNonNull(kind, "kind");
        if (tables.isEmpty() || !(connection instanceof AbstractConnection)) {
            return;
        }
        Map<String, Set<TableChangeKind>> changes = new LinkedHashMap<>();
        for (String from : tables) {
            Objects.requireNonNull(from, "table");
            changes.computeIfAbsent(withoutAlias(from),
                    key -> EnumSet.noneOf(TableChangeKind.class)).add(kind);
        }
        ((AbstractConnection) connection).recordTableChanges(changes);
    }

    static String withoutAlias(String from) {
        return TRAILING_ALIAS.matcher(from.trim()).replaceFirst("").trim();
    }
}
