// --- about start ---
// desc: Runs a write of a watched table in its own transaction or savepoint, then the row hooks
//   and the table report.
// outline: RowCapture, write, insert, upsertGuard, watched, truncate
// --- about end ---
package org.aristonis.diwan.database.query;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.event.RowChangeKind;
import org.aristonis.diwan.database.event.TableChangeKind;
import org.aristonis.diwan.database.exception.internal.QueryErrors;
import org.aristonis.diwan.database.internal.RowChanges;
import org.aristonis.diwan.database.internal.TableChanges;

/**
 * The one path of a watched write. Everything from the key read to the last hook runs inside
 * {@code transaction(...)}, so any failure undoes the write and what the hooks wrote together,
 * even when the caller catches it. The table report follows the hooks, so a failed hook
 * announces nothing.
 */
final class RowCapture {

    /** One write, run on a builder bound to its transaction. */
    interface Write {

        RowWrites.Written run(RowWrites writes, Builder query, List<String> key);
    }

    private RowCapture() {
    }

    // set holds the names the write sets, and guarded those of them that must not be key columns.
    static RowWrites.Written write(Builder query, RowChangeKind kind, boolean isAlwaysReported,
            List<String> set, List<String> guarded, Write write) {
        return query.getConnection().transaction(tx -> {
            Builder bound = query.copyOn(tx);
            RowWrites writes = query.getGrammar().rowWrites();
            writes.prepare(bound);
            List<String> key = writes.keyColumns(bound);
            if (key.isEmpty()) {
                throw QueryErrors.rowKeyMissing(query.from);
            }
            refuseKeyChange(query.from, key, guarded);
            RowWrites.Written written = write.run(writes, bound, key);
            if (written.count() > 0) {
                fire(tx, query.from, kind, written.keys(), set);
            }
            if (isAlwaysReported || written.count() > 0) {
                TableChanges.report(tx, query.from, tableKinds(kind));
            }
            return written;
        });
    }

    static RowWrites.Written insert(Builder query, boolean isAlwaysReported, Write write) {
        return write(query, RowChangeKind.INSERTED, isAlwaysReported, Collections.<String>emptyList(),
                Collections.<String>emptyList(), write);
    }

    /** Returns the columns an upsert changes on a row that is already there. */
    static List<String> upsertGuard(List<String> uniqueBy, List<String> excluded, Set<String> values) {
        List<String> guarded = new ArrayList<>(values);
        for (String column : excluded) {
            // Taking a unique column from the refused row writes the value it already has.
            if (!containsColumn(uniqueBy, column(column))) {
                guarded.add(column);
            }
        }
        return guarded;
    }

    static List<String> watched(Connection connection, List<String> tables) {
        List<String> watched = new ArrayList<>();
        for (String table : tables) {
            if (RowChanges.isWatched(connection, table)) {
                watched.add(table);
            }
        }
        return watched;
    }

    static void truncate(Connection connection, QueryGrammar grammar, List<String> tables,
            List<String> watched, Function<Connection, Map<String, List<Object>>> compile) {
        connection.transaction(tx -> {
            Connection target = tx.writeSide();
            grammar.runTruncate(target, tables, compile.apply(target));
            for (String table : watched) {
                RowChanges.fireUnknown(tx, table, RowChangeKind.DELETED);
            }
            TableChanges.reportAll(tx, tables, TableChangeKind.DELETED);
            return null;
        });
    }

    private static void fire(Connection tx, String from, RowChangeKind kind,
            List<Map<String, Object>> keys, List<String> set) {
        if (keys.isEmpty()) {
            throw QueryErrors.rowChangeUnsupported("the write changed rows but no key was read");
        }
        List<String> columns = new ArrayList<>(set.size());
        for (String name : set) {
            columns.add(unqualified(name));
        }
        RowChanges.fire(tx, from, kind, keys, columns);
    }

    private static void refuseKeyChange(String table, List<String> key, List<String> guarded) {
        for (String name : guarded) {
            String column = column(name);
            if (containsColumn(key, column)) {
                throw QueryErrors.rowKeyChanged(table, column);
            }
        }
    }

    private static boolean containsColumn(List<String> names, String column) {
        for (String name : names) {
            if (column(name).equalsIgnoreCase(column)) {
                return true;
            }
        }
        return false;
    }

    // The name without its table qualifier; a JSON path after the column is kept.
    private static String unqualified(String name) {
        int arrow = name.indexOf("->");
        return name.substring(name.lastIndexOf('.', arrow < 0 ? name.length() : arrow) + 1);
    }

    // The column a name sets: a JSON path changes the column it starts from.
    private static String column(String name) {
        String unqualified = unqualified(name);
        int arrow = unqualified.indexOf("->");
        return arrow < 0 ? unqualified : unqualified.substring(0, arrow);
    }

    private static TableChangeKind[] tableKinds(RowChangeKind kind) {
        switch (kind) {
            case INSERTED:
                return new TableChangeKind[] {TableChangeKind.INSERTED};
            case UPDATED:
                return new TableChangeKind[] {TableChangeKind.UPDATED};
            case DELETED:
                return new TableChangeKind[] {TableChangeKind.DELETED};
            default:
                return new TableChangeKind[] {TableChangeKind.INSERTED, TableChangeKind.UPDATED};
        }
    }
}
