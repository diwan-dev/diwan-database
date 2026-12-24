// --- about start ---
// desc: Hands core the state one model goes back to when a transaction level rolls back.
// outline: levelOf, around, beforeSql
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.function.Supplier;
import org.aristonis.diwan.database.Connection;

/**
 * The owner one model gives {@link Connection#keepForRollback}. It keeps, for every transaction
 * level an operation in progress began at, the state from before that operation, so that the state
 * handed over is older than anything the operation and its hooks changed.
 *
 * <p>It has no {@code equals}: core holds it weakly, and only the model holds it strongly. A model
 * is not safe to share across threads, and neither is this.
 */
final class ModelUndo {

    /** The level outside a transaction, also taken when the level cannot be told. */
    private static final int NO_TRANSACTION = 0;

    private final Model model;
    // One state per level: a later operation at the same level ends first and holds a younger
    // state, so its state would never be the one handed over.
    private final NavigableMap<Integer, RememberedState> inProgress = new TreeMap<>();

    /**
     * Makes the owner of one model's states.
     *
     * @param model the model, never {@code null}
     */
    ModelUndo(Model model) {
        this.model = model;
    }

    /**
     * Returns the transaction level of the connection a model writes on now.
     *
     * @param model the model, never {@code null}
     * @return the level, 0 outside a transaction or when the model has no usable connection
     */
    static int levelOf(Model model) {
        return level(model::getConnection);
    }

    /**
     * Returns the transaction level of a connection.
     *
     * @param connection the connection, never {@code null}
     * @return the level, 0 outside a transaction or when the connection has ended
     */
    static int levelOf(Connection connection) {
        return level(() -> connection);
    }

    private static int level(Supplier<Connection> connection) {
        try {
            return connection.get().transactionLevel();
        } catch (RuntimeException unusable) {
            // Not reported here: the operation fails on this connection where it always did, and
            // one that runs no statement does not fail at all.
            return NO_TRANSACTION;
        }
    }

    /**
     * Runs one operation that may write the model's row.
     *
     * @param <T> the type of the result
     * @param level the level the operation begins at; outside a transaction nothing is remembered
     * @param work the operation, never {@code null}
     * @return the result of the operation
     */
    <T> T around(int level, Supplier<T> work) {
        if (level == NO_TRANSACTION || inProgress.containsKey(level)) {
            return work.get();
        }
        inProgress.put(level, RememberedState.snapshot(model));
        try {
            return work.get();
        } finally {
            inProgress.remove(level);
        }
    }

    /**
     * Gives core the states to put back on a rollback. Each operation in progress that began
     * outside the current level files its state at its own level first: otherwise a younger state
     * from a released savepoint would take its place. The current level then gets the state of the
     * operation that began at it, else the state now. Call it right before a statement that writes
     * the model's row, inside a transaction.
     *
     * @param connection the connection that runs the statement, never {@code null}
     * @param level its current level, more than 0
     */
    void beforeSql(Connection connection, int level) {
        inProgress.headMap(level, false).forEach((outer, state) -> keep(connection, outer, state));
        RememberedState begun = inProgress.get(level);
        keep(connection, level, begun != null ? begun : RememberedState.snapshot(model));
    }

    // The step must not capture this object or the model, or neither is ever collected.
    private void keep(Connection connection, int level, RememberedState state) {
        connection.keepForRollback(level, this, owner -> state.applyTo(owner.model));
    }
}
