// --- about start ---
// desc: Keeps the row hooks of one connection family and the thread marks that keep them quiet.
// outline: switchedOff, switchedOn, watches, fire, carrying, enter, exit, Hook
// --- about end ---
package org.aristonis.diwan.database.event;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.exception.internal.QueryErrors;

/**
 * The row hooks of one connection family. Two marks of a thread keep them quiet: the switch of
 * {@code withoutRowChanges}, and a hook that is running. Only the switch is ever lifted, so a hook
 * never calls itself. Both are apart from the listener dispatch mark, so a write made by a listener
 * still reaches the hooks.
 */
final class RowHooks {

    final AtomicReference<List<Hook>> registered =
            new AtomicReference<>(Collections.<Hook>emptyList());
    private final ThreadLocal<int[]> switchedOff = new ThreadLocal<int[]>();
    private final ThreadLocal<int[]> inHook = new ThreadLocal<int[]>();

    <T> T switchedOff(Supplier<T> work) {
        enter(switchedOff);
        try {
            return work.get();
        } finally {
            exit(switchedOff);
        }
    }

    <T> T switchedOn(Supplier<T> work) {
        if (registered.get().isEmpty()) {
            return work.get();
        }
        int[] depth = switchedOff.get();
        if (depth == null) {
            return work.get();
        }
        switchedOff.remove();
        try {
            return work.get();
        } finally {
            switchedOff.set(depth);
        }
    }

    boolean watches(String table) {
        if (isQuiet()) {
            return false;
        }
        for (Hook hook : registered.get()) {
            if (hook.watches(table)) {
                return true;
            }
        }
        return false;
    }

    void fire(Connection tx, RowsChanged change) {
        if (isQuiet()) {
            return;
        }
        enter(inHook);
        try {
            for (Hook hook : registered.get()) {
                if (hook.watches(change.table())) {
                    hook.listener.rowsChanged(tx, change);
                }
            }
        } finally {
            exit(inHook);
        }
    }

    Runnable carrying(Runnable callback) {
        if (registered.get().isEmpty() || inHook.get() == null) {
            return callback;
        }
        return () -> {
            enter(inHook);
            try {
                callback.run();
            } finally {
                exit(inHook);
            }
        };
    }

    private boolean isQuiet() {
        return switchedOff.get() != null || inHook.get() != null;
    }

    static void enter(ThreadLocal<int[]> counter) {
        int[] depth = counter.get();
        if (depth == null) {
            depth = new int[1];
            counter.set(depth);
        }
        depth[0]++;
    }

    // Removed at depth 0, so a pooled thread keeps nothing.
    static void exit(ThreadLocal<int[]> counter) {
        int[] depth = counter.get();
        if (depth != null && --depth[0] <= 0) {
            counter.remove();
        }
    }

    /** One hook with the tables it skips, lower-cased. */
    static final class Hook {
        private final Set<String> skipped = new HashSet<>();
        private final RowChangeListener listener;

        Hook(Collection<String> skippedTables, RowChangeListener listener) {
            Objects.requireNonNull(skippedTables, "skippedTables");
            this.listener = Objects.requireNonNull(listener, "listener");
            for (String table : skippedTables) {
                Objects.requireNonNull(table, "table");
                if (table.trim().isEmpty()) {
                    throw QueryErrors.invalidTableName(
                            "onRowsChangedExcept needs non-blank table names");
                }
                skipped.add(table.toLowerCase(Locale.ROOT));
            }
        }

        boolean watches(String table) {
            return !skipped.contains(table.toLowerCase(Locale.ROOT));
        }
    }
}
