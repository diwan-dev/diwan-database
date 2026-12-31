// --- about start ---
// desc: Keeps the restore steps of one transaction attempt, one per owner and nesting level.
// outline: RestoreLog, keep, keepOuter, releaseLevel, undoLevel, clear
// --- about end ---
package org.aristonis.diwan.database.internal;

import java.util.Iterator;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.TreeMap;
import java.util.WeakHashMap;
import java.util.function.Consumer;

/**
 * Keeps the steps that put an owner's memory back when a nesting level rolls back, where 1 is the
 * outermost transaction. A level keeps one step per owner, the first one, because that step holds
 * the oldest state. Owners are held weakly, so the log never keeps an abandoned one alive.
 *
 * <p>Instances are not thread-safe: one thread owns the transaction and so its log.
 */
final class RestoreLog {

    private final NavigableMap<Integer, Map<Object, Consumer<?>>> levels = new TreeMap<>();

    /**
     * Keeps {@code restore} for {@code owner} at {@code level}, the current one, unless that level
     * has a step for the owner already.
     */
    <K> void keep(int level, K owner, Consumer<? super K> restore) {
        // A level that ended with neither a release nor a rollback left its steps below this one.
        // They are older than this one, so they move up first and win.
        releaseLevel(level + 1);
        keepOuter(level, owner, restore);
    }

    /** As {@link #keep} for a level outside the current one; the deeper levels are still open. */
    <K> void keepOuter(int level, K owner, Consumer<? super K> restore) {
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(restore, "restore");
        levels.computeIfAbsent(level, key -> new WeakHashMap<>()).putIfAbsent(owner, restore);
    }

    /** Moves the steps of {@code level} and deeper up one level; an older step of an owner wins. */
    void releaseLevel(int level) {
        int parent = Math.max(1, level - 1);
        NavigableMap<Integer, Map<Object, Consumer<?>>> inner = levels.tailMap(parent, false);
        if (inner.isEmpty()) {
            return;
        }
        Map<Object, Consumer<?>> target = levels.computeIfAbsent(parent, key -> new WeakHashMap<>());
        // Shallower levels first: between two moved steps the shallower one holds the older state.
        inner.values().forEach(steps -> steps.forEach(target::putIfAbsent));
        inner.clear();
    }

    /**
     * Runs and removes the steps of {@code level} and deeper, the deepest level first. A step that
     * throws does not stop the others.
     *
     * @return the first failure with the later ones attached, or {@code null}
     */
    Throwable undoLevel(int level) {
        Throwable failure = null;
        Map.Entry<Integer, Map<Object, Consumer<?>>> deepest = levels.lastEntry();
        while (deepest != null && deepest.getKey() >= level) {
            failure = TransactionState.combine(failure, runSteps(deepest.getValue()));
            levels.remove(deepest.getKey());
            deepest = levels.lastEntry();
        }
        return failure;
    }

    // Each step leaves the map before it runs, so none runs twice.
    private static Throwable runSteps(Map<Object, Consumer<?>> steps) {
        Throwable failure = null;
        Iterator<Map.Entry<Object, Consumer<?>>> pending = steps.entrySet().iterator();
        while (pending.hasNext()) {
            Map.Entry<Object, Consumer<?>> step = pending.next();
            Object owner = step.getKey();
            Consumer<?> restore = step.getValue();
            pending.remove();
            try {
                run(owner, restore);
            } catch (Throwable stepFailure) {
                failure = TransactionState.combine(failure, stepFailure);
            }
        }
        return failure;
    }

    /** Drops every step without running it. */
    void clear() {
        levels.clear();
    }

    // Every step is stored through keepOuter(), paired with an owner of the type it accepts.
    @SuppressWarnings("unchecked")
    private static void run(Object owner, Consumer<?> restore) {
        ((Consumer<Object>) restore).accept(owner);
    }
}
