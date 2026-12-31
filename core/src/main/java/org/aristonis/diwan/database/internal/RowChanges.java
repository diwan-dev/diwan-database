// --- about start ---
// desc: Passes the rows a write changed to the row hooks of its connection.
// outline: RowChanges, isWatched, fire, fireUnknown
// --- about end ---
package org.aristonis.diwan.database.internal;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.event.ConnectionEvents;
import org.aristonis.diwan.database.event.RowChangeKind;
import org.aristonis.diwan.database.event.RowsChanged;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.exception.internal.QueryErrors;

/**
 * Connects a write to the row hooks of its connection. For the query package only; not part of the
 * API.
 */
@Internal
public final class RowChanges {

    private RowChanges() {
    }

    /**
     * Tells whether a write to the table named by {@code from} has to report its rows: some row
     * hook does not skip it, hooks are not switched off on this thread, no row hook is running on
     * it, and the connection does not pretend.
     *
     * @param connection the connection the write runs on, never {@code null}
     * @param from the table expression of the builder, with an optional alias, never {@code null}
     * @return {@code true} if the write has to report its rows
     * @throws NullPointerException if an argument is {@code null}
     * @throws DiwanDatabaseException with code {@code ROW_CHANGE_UNSUPPORTED} if the connection is
     *     not one of the library's own but has row hooks
     */
    public static boolean isWatched(Connection connection, String from) {
        Objects.requireNonNull(connection, "connection");
        Objects.requireNonNull(from, "from");
        if (connection instanceof PretendConnection) {
            return false;
        }
        ConnectionEvents events = connection.events();
        // Asked first, so a write costs nothing more without hooks. A stand-in connection may have
        // no events at all.
        if (events == null || !events.hasRowHooks()) {
            return false;
        }
        if (connection instanceof AbstractConnection) {
            return events.watchesRows(TableChanges.withoutAlias(from));
        }
        throw QueryErrors.rowChangeUnsupported("this connection is not one of Diwan Database's own");
    }

    /**
     * Runs the row hooks with the rows a write changed. The caller leaves this out when no row
     * changed.
     *
     * @param tx the connection of the transaction of the write, never {@code null}
     * @param from the table expression of the builder, with an optional alias, never {@code null}
     * @param kind what the write did, never {@code null}
     * @param keys the key of every changed row, never {@code null}
     * @param columns the columns an update or upsert set, else empty, never {@code null}
     * @throws NullPointerException if an argument is {@code null}
     * @throws RuntimeException the first failure of a hook
     */
    public static void fire(Connection tx, String from, RowChangeKind kind,
            List<Map<String, Object>> keys, Collection<String> columns) {
        send(tx, from, kind, keys, columns, true);
    }

    /**
     * Runs the row hooks for a write whose changed rows are not known.
     *
     * @param tx the connection of the transaction of the write, never {@code null}
     * @param from the table expression, with an optional alias, never {@code null}
     * @param kind what the write did, never {@code null}
     * @throws NullPointerException if an argument is {@code null}
     * @throws RuntimeException the first failure of a hook
     */
    public static void fireUnknown(Connection tx, String from, RowChangeKind kind) {
        send(tx, from, kind, Collections.<Map<String, Object>>emptyList(),
                Collections.<String>emptyList(), false);
    }

    private static void send(Connection tx, String from, RowChangeKind kind,
            List<Map<String, Object>> keys, Collection<String> columns, boolean isEveryRowKnown) {
        Objects.requireNonNull(tx, "tx");
        Objects.requireNonNull(from, "from");
        tx.events().fireRowsChanged(tx, new RowsChanged(tx.getName(),
                TableChanges.withoutAlias(from), kind, keys, columns, isEveryRowKnown));
    }
}
