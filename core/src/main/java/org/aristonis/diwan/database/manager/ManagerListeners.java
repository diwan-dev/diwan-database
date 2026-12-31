// --- about start ---
// desc: Keeps the listeners that a DatabaseManager builder collected, in registration order.
// --- about end ---
package org.aristonis.diwan.database.manager;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.aristonis.diwan.database.event.ConnectionListener;

/** The listeners a {@link DatabaseManager.Builder} collected, in registration order. */
final class ManagerListeners {

    private final List<ConnectionListener> connection = new ArrayList<>();
    private final List<ManagerListener> manager = new ArrayList<>();

    void addConnection(ConnectionListener listener) {
        connection.add(Objects.requireNonNull(listener, "listener"));
    }

    void addManager(ManagerListener listener) {
        manager.add(Objects.requireNonNull(listener, "listener"));
    }

    List<ConnectionListener> connection() {
        return connection;
    }

    List<ManagerListener> manager() {
        return manager;
    }

    /** Returns a snapshot, so later builder calls never reach a built manager. */
    ManagerListeners copy() {
        ManagerListeners copy = new ManagerListeners();
        copy.connection.addAll(connection);
        copy.manager.addAll(manager);
        return copy;
    }
}
