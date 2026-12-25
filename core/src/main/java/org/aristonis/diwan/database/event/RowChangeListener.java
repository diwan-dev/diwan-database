// --- about start ---
// desc: Receives the rows a write changed, inside the transaction of that write.
// outline: rowsChanged
// --- about end ---
package org.aristonis.diwan.database.event;

import org.aristonis.diwan.database.Connection;

/**
 * A row hook: receives the rows a write changed, inside the transaction of that write. It is
 * registered with {@link ConnectionEvents#onRowsChanged(RowChangeListener)}.
 *
 * <p>Write with the given connection. A failure undoes the write and what the hook wrote, also
 * when the caller catches it. For a change reported with
 * {@link Connection#tablesChanged(String, TableChangeKind...)}, the raw SQL itself is undone only
 * when the failure leaves its transaction.
 *
 * <p>A hook runs again when a transaction is retried, so it must do database work only. Writes
 * made in it do not call row hooks, nor do those of an after-commit or after-rollback callback it
 * registers. Rows the database changes by itself, through cascades or triggers, are not
 * reported.
 *
 * @implSpec An implementation must be thread-safe.
 */
@FunctionalInterface
public interface RowChangeListener {

    /**
     * Called for a write that changed rows of a watched table: usually once, and a very large
     * write may call it more than once, each call with other rows.
     *
     * @param tx the connection of the transaction of the write, never {@code null}
     * @param change the changed rows, never {@code null}
     * @throws RuntimeException if the hook fails; the failure reaches the caller of the write as
     *     it is
     */
    void rowsChanged(Connection tx, RowsChanged change);
}
