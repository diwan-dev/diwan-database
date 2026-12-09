// --- about start ---
// desc: Keeps the tables a transaction attempt changed, by nesting level, until it ends.
// outline: TableChangeLog, add, releaseLevel, rollbackLevel, drain, clear
// --- about end ---
package org.aristonis.diwan.database.internal;

import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.aristonis.diwan.database.event.TableChangeKind;

/**
 * Keeps the tables changed inside one transaction attempt, each with the kinds of change per
 * nesting level, where 1 is the outermost transaction. Levels follow the same rules as the commit
 * callbacks: a released savepoint hands its entries up, a rolled-back one drops them.
 *
 * <p>Memory grows with tables times levels, not with the number of writes.
 *
 * <p>Instances are not thread-safe: one thread owns the transaction and so its log.
 */
final class TableChangeLog {

    private final Map<String, TreeMap<Integer, Set<TableChangeKind>>> tables =
            new LinkedHashMap<>();

    /** Records that {@code kinds} of change hit {@code table} at {@code level}. */
    void add(int level, String table, Set<TableChangeKind> kinds) {
        tables.computeIfAbsent(table, key -> new TreeMap<>())
                .computeIfAbsent(level, key -> EnumSet.noneOf(TableChangeKind.class))
                .addAll(kinds);
    }

    /** Moves the kinds of {@code level} and deeper up one level after a savepoint release. */
    void releaseLevel(int level) {
        int parent = Math.max(1, level - 1);
        for (TreeMap<Integer, Set<TableChangeKind>> levels : tables.values()) {
            Map<Integer, Set<TableChangeKind>> inner = levels.tailMap(level, true);
            if (inner.isEmpty()) {
                continue;
            }
            Set<TableChangeKind> moved = EnumSet.noneOf(TableChangeKind.class);
            inner.values().forEach(moved::addAll);
            inner.clear();
            levels.computeIfAbsent(parent, key -> EnumSet.noneOf(TableChangeKind.class))
                    .addAll(moved);
        }
    }

    /** Drops the kinds of {@code level} and every level inside it. */
    void rollbackLevel(int level) {
        tables.values().removeIf(levels -> {
            levels.tailMap(level, true).clear();
            return levels.isEmpty();
        });
    }

    /**
     * Takes every entry and clears the log.
     *
     * @return the kinds per table, tables in first-change order; empty when nothing changed
     */
    Map<String, Set<TableChangeKind>> drain() {
        Map<String, Set<TableChangeKind>> merged = new LinkedHashMap<>();
        tables.forEach((table, levels) -> {
            Set<TableChangeKind> all = EnumSet.noneOf(TableChangeKind.class);
            levels.values().forEach(all::addAll);
            merged.put(table, all);
        });
        tables.clear();
        return merged;
    }

    /** Drops every entry. */
    void clear() {
        tables.clear();
    }
}
