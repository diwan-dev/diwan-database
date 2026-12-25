// --- about start ---
// desc: Builds each named connection on first use and hands out its connection, query and schema.
// outline: builder, connection, query, schema, queryOn, schemaOn, migrationLock, usingConnection,
//   purge, close
// --- about end ---
package org.aristonis.diwan.database.manager;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.sql.DataSource;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.event.ConnectionEvents;
import org.aristonis.diwan.database.event.ConnectionListener;
import org.aristonis.diwan.database.event.RowChangeListener;
import org.aristonis.diwan.database.exception.internal.ConnectionErrors;
import org.aristonis.diwan.database.exception.DatabaseConfigException;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.query.QueryFactory;
import org.aristonis.diwan.database.schema.Schema;

/**
 * The entry point that builds named connections from a {@link DatabaseConfig} the first time each
 * is used and hands out their {@link Connection}, {@link QueryFactory} and {@link Schema}.
 *
 * <p>Each name is built once, even when several threads ask at the same moment, and building one
 * name never blocks another. The manager keeps what the {@link Connector} built until
 * {@link #purge(String)}, {@link #disconnect(String)} or {@link #close()}.
 *
 * <p>Instances are safe to share between threads. Closing the manager, or purging a name, while
 * another thread still runs a statement on that connection closes the connection under it; that
 * statement may fail with the driver's own error.
 *
 * @apiNote The manager does not pool: without a registered data source a connector builds a plain
 *     one from the config, and every session opens its own physical connection. A server that
 *     needs a pool registers one with {@link Builder#dataSource(String, Supplier)}.
 *     <p>Build one manager at startup, share that instance, call
 *     {@code ConnectionResolver.setDefault} once, and call {@link #close()} at shutdown. A manager
 *     built per request or per loop step keeps its own cache of built connections, and its own
 *     pool when a pool supplier is registered; one that is not closed keeps those connections open
 *     until the database reaches its connection limit.
 */
public final class DatabaseManager implements AutoCloseable {

    private final DatabaseConfig config;
    private final Map<String, Connector> connectors;
    private final Map<String, Supplier<? extends DataSource>> dataSources;
    private final ConcurrentMap<String, ManagedConnection> holders = new ConcurrentHashMap<>();
    private final ThreadLocal<Deque<String>> overrides = new ThreadLocal<>();
    private final ManagerListeners listeners;
    private final AtomicBoolean isClosed = new AtomicBoolean();
    private volatile String defaultName;

    private DatabaseManager(Builder builder) {
        this.config = builder.config;
        this.connectors = Collections.unmodifiableMap(new LinkedHashMap<>(builder.connectors));
        this.dataSources = Collections.unmodifiableMap(new LinkedHashMap<>(builder.dataSources));
        this.listeners = builder.listeners.copy();
        attachRowHooks(listeners, new ArrayList<>(builder.rowHooks));
        this.defaultName = config.defaultConnection();
    }

    // First among the manager listeners, so a write made by one of them already reaches the hooks.
    private static void attachRowHooks(ManagerListeners listeners, List<Consumer<ConnectionEvents>> hooks) {
        if (hooks.isEmpty()) {
            return;
        }
        listeners.manager().add(0, new ManagerListener() {
            @Override
            public void connectionEstablished(ConnectionEstablished event) {
                for (Consumer<ConnectionEvents> hook : hooks) {
                    hook.accept(event.connection().events());
                }
            }
        });
    }

    /**
     * Starts a manager.
     *
     * @return a new builder, never {@code null}
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Returns the default connection, built on first use.
     *
     * @return the connection, never {@code null}
     * @throws DiwanDatabaseException with code {@code MANAGER_CLOSED} if the manager is closed
     * @throws DatabaseConfigException if the connection is configured but one of its values is
     *     wrong
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if the
     *     connection is configured but its driver is not set or a value has the wrong form
     */
    public Connection connection() {
        return connection(getDefaultConnection());
    }

    /**
     * Returns a named connection, built on first use.
     *
     * @param name the connection name, never {@code null}
     * @return the connection, never {@code null}; the same instance until the name is purged
     * @throws NullPointerException if {@code name} is {@code null}
     * @throws DiwanDatabaseException with code {@code UNKNOWN_CONNECTION} if no connection has that name, or
     *     {@code NO_CONNECTOR_REGISTERED} if no connector matches its driver
     * @throws DiwanDatabaseException with code {@code MANAGER_CLOSED} if the manager is closed
     * @throws DatabaseConfigException if the connection is configured but one of its values is
     *     wrong
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if the
     *     connection is configured but its driver is not set or a value has the wrong form
     */
    public Connection connection(String name) {
        return parts(name).connection();
    }

    /**
     * Returns the query factory of the default connection.
     *
     * @return the factory, never {@code null}
     * @throws DiwanDatabaseException with code {@code MANAGER_CLOSED} if the manager is closed
     * @throws DatabaseConfigException if the connection is configured but one of its values is
     *     wrong
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if the
     *     connection is configured but its driver is not set or a value has the wrong form
     */
    public QueryFactory query() {
        return query(getDefaultConnection());
    }

    /**
     * Returns the query factory of a named connection.
     *
     * @param name the connection name, never {@code null}
     * @return the factory, never {@code null}
     * @throws NullPointerException if {@code name} is {@code null}
     * @throws DiwanDatabaseException with code {@code UNKNOWN_CONNECTION} if no connection has that name,
     *     {@code NO_CONNECTOR_REGISTERED} if no connector matches its driver, or {@code MANAGER_CLOSED} if the
     *     manager is closed
     * @throws DatabaseConfigException if the connection is configured but one of its values is
     *     wrong
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if the
     *     connection is configured but its driver is not set or a value has the wrong form
     */
    public QueryFactory query(String name) {
        return parts(name).query();
    }

    /**
     * Returns the schema builder of the default connection.
     *
     * @return the schema builder, never {@code null}
     * @throws DiwanDatabaseException with code {@code MANAGER_CLOSED} if the manager is closed
     * @throws DatabaseConfigException if the connection is configured but one of its values is
     *     wrong
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if the
     *     connection is configured but its driver is not set or a value has the wrong form
     */
    public Schema schema() {
        return schema(getDefaultConnection());
    }

    /**
     * Returns the schema builder of a named connection.
     *
     * @param name the connection name, never {@code null}
     * @return the schema builder, never {@code null}
     * @throws NullPointerException if {@code name} is {@code null}
     * @throws DiwanDatabaseException with code {@code UNKNOWN_CONNECTION} if no connection has that name,
     *     {@code NO_CONNECTOR_REGISTERED} if no connector matches its driver, or {@code MANAGER_CLOSED} if the
     *     manager is closed
     * @throws DatabaseConfigException if the connection is configured but one of its values is
     *     wrong
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if the
     *     connection is configured but its driver is not set or a value has the wrong form
     */
    public Schema schema(String name) {
        return parts(name).schema();
    }

    /**
     * Returns the migration lock of a named connection's connector.
     *
     * @apiNote Meant for the migrator entry point; client code does not call it.
     * @param name the connection name, never {@code null}
     * @return the lock, or empty when the connector has none
     * @throws NullPointerException if {@code name} is {@code null}
     * @throws DiwanDatabaseException with code {@code UNKNOWN_CONNECTION} if no connection has that name,
     *     {@code NO_CONNECTOR_REGISTERED} if no connector matches its driver, or {@code MANAGER_CLOSED} if the
     *     manager is closed
     * @throws DatabaseConfigException if the connection is configured but one of its values is
     *     wrong
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if the
     *     connection is configured but its driver is not set or a value has the wrong form
     */
    @Internal
    public Optional<MigrationLock> migrationLock(String name) {
        return parts(name).lock();
    }

    /**
     * Returns the name of the connection {@link #connection()} uses on this thread.
     *
     * @return the innermost {@link #usingConnection(String, Supplier)} name of this thread, else
     *     the default name
     * @throws DiwanDatabaseException with code {@code MANAGER_CLOSED} if the manager is closed
     */
    public String getDefaultConnection() {
        ensureOpen();
        Deque<String> stack = overrides.get();
        return stack == null ? defaultName : stack.peek();
    }

    /**
     * Changes the default connection for every thread.
     *
     * @param name the name of a configured connection, never {@code null}
     * @throws NullPointerException if {@code name} is {@code null}
     * @throws DiwanDatabaseException with code {@code UNKNOWN_CONNECTION} if no connection has that name, or
     *     {@code MANAGER_CLOSED} if the manager is closed
     */
    public void setDefaultConnection(String name) {
        ensureOpen();
        this.defaultName = requireKnown(name);
    }

    /**
     * Runs work with another connection as this thread's default, then restores it.
     *
     * <p>Only the calling thread is affected; other threads keep their default. The previous
     * default returns when the work ends, normally or by an exception.
     *
     * @param <R> the type of the result
     * @param name the name of a configured connection, never {@code null}
     * @param work the work, never {@code null}
     * @return the result of {@code work}, may be {@code null}
     * @throws NullPointerException if an argument is {@code null}
     * @throws DiwanDatabaseException with code {@code UNKNOWN_CONNECTION} if no connection has that name, or
     *     {@code MANAGER_CLOSED} if the manager is closed
     */
    public <R> R usingConnection(String name, Supplier<R> work) {
        Objects.requireNonNull(work, "work");
        String known = requireKnown(name);
        Deque<String> stack = overrides.get();
        if (stack == null) {
            stack = new ArrayDeque<>();
            overrides.set(stack);
        }
        stack.push(known);
        try {
            return work.get();
        } finally {
            stack.pop();
            if (stack.isEmpty()) {
                overrides.remove();
            }
        }
    }

    /**
     * Runs work with another connection as this thread's default, then restores it.
     *
     * @param name the name of a configured connection, never {@code null}
     * @param work the work, never {@code null}
     * @throws NullPointerException if an argument is {@code null}
     * @throws DiwanDatabaseException with code {@code UNKNOWN_CONNECTION} if no connection has that name, or
     *     {@code MANAGER_CLOSED} if the manager is closed
     * @see #usingConnection(String, Supplier)
     */
    public void usingConnection(String name, Runnable work) {
        Objects.requireNonNull(work, "work");
        usingConnection(name, () -> {
            work.run();
            return null;
        });
    }

    /**
     * Returns whether a connection is configured under a name, built or not.
     *
     * @param name the connection name, never {@code null}
     * @return {@code true} when the config has a connection with that name
     * @throws NullPointerException if {@code name} is {@code null}
     */
    public boolean hasConnection(String name) {
        return config.names().contains(Objects.requireNonNull(name, "name"));
    }

    /**
     * Returns the names of the connections built so far.
     *
     * @return the names in natural order, a snapshot that is unmodifiable, never {@code null}
     */
    public Set<String> getConnections() {
        Set<String> built = new TreeSet<>();
        for (Map.Entry<String, ManagedConnection> entry : holders.entrySet()) {
            if (entry.getValue().isBuilt()) {
                built.add(entry.getKey());
            }
        }
        return Collections.unmodifiableSet(built);
    }

    /**
     * Closes a connection and forgets it; the next use builds a new one from the same config.
     *
     * <p>Does nothing when the name was never built.
     *
     * @param name the connection name, never {@code null}
     * @throws NullPointerException if {@code name} is {@code null}
     * @throws DiwanDatabaseException with code {@code UNKNOWN_CONNECTION} if no connection has that name,
     *     {@code MANAGER_CLOSED} if the manager is closed, or {@code DATA_SOURCE_CLOSE_FAILED} if a registered
     *     data source failed to close
     * @throws RuntimeException the failure of the connector when it failed to close
     */
    public void purge(String name) {
        ensureOpen();
        String known = requireKnown(name);
        // Remove first, then close: a thread that built nothing yet gets a fresh holder, not a closed one.
        ManagedConnection removed = holders.remove(known);
        if (removed != null) {
            removed.retire();
        }
    }

    /**
     * Closes a connection like {@link #purge(String)}.
     *
     * <p>The config is what persists, so both calls end in the same state.
     *
     * @param name the connection name, never {@code null}
     * @throws NullPointerException if {@code name} is {@code null}
     * @throws DiwanDatabaseException with code {@code UNKNOWN_CONNECTION} if no connection has that name,
     *     {@code MANAGER_CLOSED} if the manager is closed, or {@code DATA_SOURCE_CLOSE_FAILED} if a registered
     *     data source failed to close
     * @throws RuntimeException the failure of the connector when it failed to close
     */
    public void disconnect(String name) {
        purge(name);
    }

    /**
     * Closes a connection and builds a new one.
     *
     * @param name the connection name, never {@code null}
     * @return the new connection, never {@code null}
     * @throws NullPointerException if {@code name} is {@code null}
     * @throws DiwanDatabaseException with code {@code UNKNOWN_CONNECTION} if no connection has that name,
     *     {@code NO_CONNECTOR_REGISTERED} if no connector matches its driver, {@code MANAGER_CLOSED} if the
     *     manager is closed, or {@code DATA_SOURCE_CLOSE_FAILED} if a registered data source failed to close
     * @throws RuntimeException the failure of the connector when it failed to close
     * @throws DatabaseConfigException if the connection is configured but one of its values is
     *     wrong
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if the
     *     connection is configured but its driver is not set or a value has the wrong form
     */
    public Connection reconnect(String name) {
        purge(name);
        return connection(name);
    }

    /**
     * Builds the query factory of a named connection on another connection of the same connector.
     *
     * @apiNote Meant for the seeding entry point; client code does not call it.
     * @param name the connection name, never {@code null}
     * @param other the connection to build on, such as a transaction's, never {@code null}
     * @return the query factory, never {@code null}
     * @throws NullPointerException if an argument is {@code null}
     * @throws DiwanDatabaseException with code {@code UNKNOWN_CONNECTION} if no connection has that name,
     *     {@code NO_CONNECTOR_REGISTERED} if no connector matches its driver, or {@code MANAGER_CLOSED} if the
     *     manager is closed
     * @throws DatabaseConfigException if the connection is configured but one of its values is
     *     wrong
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if the
     *     connection is configured but its driver is not set or a value has the wrong form
     */
    @Internal
    public QueryFactory queryOn(String name, Connection other) {
        Objects.requireNonNull(other, "other");
        return parts(name).queryOf(other);
    }

    /**
     * Builds the schema builder of a named connection on another connection of the same connector.
     *
     * @apiNote Meant for the seeding entry point; client code does not call it.
     * @param name the connection name, never {@code null}
     * @param other the connection to build on, such as a transaction's, never {@code null}
     * @return the schema builder, never {@code null}
     * @throws NullPointerException if an argument is {@code null}
     * @throws DiwanDatabaseException with code {@code UNKNOWN_CONNECTION} if no connection has that name,
     *     {@code NO_CONNECTOR_REGISTERED} if no connector matches its driver, or {@code MANAGER_CLOSED} if the
     *     manager is closed
     * @throws DatabaseConfigException if the connection is configured but one of its values is
     *     wrong
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if the
     *     connection is configured but its driver is not set or a value has the wrong form
     */
    @Internal
    public Schema schemaOn(String name, Connection other) {
        Objects.requireNonNull(other, "other");
        return parts(name).schemaOf(other);
    }

    /**
     * Closes every built connection. Calling it again does nothing.
     *
     * <p>Every holder is closed even when one fails; the first failure is thrown after the rest,
     * with later ones attached as suppressed. Afterwards every other method throws
     * {@link DiwanDatabaseException} with code {@code MANAGER_CLOSED}.
     *
     * @throws DiwanDatabaseException with code {@code DATA_SOURCE_CLOSE_FAILED} if a registered data source failed
     *     to close
     * @throws RuntimeException the failure of the connector when it failed to close
     */
    @Override
    public void close() {
        if (!isClosed.compareAndSet(false, true)) {
            return;
        }
        RuntimeException failure = null;
        for (String name : holders.keySet()) {
            ManagedConnection removed = holders.remove(name);
            if (removed == null) {
                continue;
            }
            try {
                removed.retire();
            } catch (RuntimeException e) {
                if (failure == null) {
                    failure = e;
                } else {
                    failure.addSuppressed(e);
                }
            }
        }
        if (failure != null) {
            throw failure;
        }
    }

    private ManagedConnection.Parts parts(String name) {
        String known = requireKnown(name);
        while (true) {
            ManagedConnection holder = holders.computeIfAbsent(known, this::newHolder);
            ManagedConnection.Parts parts = holder.parts();
            if (parts == null) {
                // Retired between lookup and build: drop it if it is still mapped, and retry.
                holders.remove(known, holder);
                ensureOpen();
                continue;
            }
            if (isClosed.get()) {
                holders.remove(known, holder);
                DiwanDatabaseException closed = closedFailure();
                try {
                    holder.retire();
                } catch (RuntimeException e) {
                    closed.addSuppressed(e);
                }
                throw closed;
            }
            return parts;
        }
    }

    // Asks by name only, so a wrong connection that nobody uses is never built and never throws.
    private String requireKnown(String name) {
        Objects.requireNonNull(name, "name");
        ensureOpen();
        if (!config.names().contains(name)) {
            throw ConnectionErrors.unknownConnection("Connection [" + name
                    + "] is not configured. Known connections: " + config.names(), name);
        }
        return name;
    }

    // Takes a known name. A failure maps no holder, so the next call tries again.
    private ManagedConnection newHolder(String name) {
        ConnectionConfig found = config.connection(name).get();
        Connector connector = connectors.get(found.driver());
        if (connector == null) {
            throw ManagerErrors.noConnectorRegistered("No connector is registered for driver ["
                    + found.driver() + "] of connection [" + name
                    + "]. Known drivers: " + new TreeSet<>(connectors.keySet()), name);
        }
        return new ManagedConnection(found, connector, dataSources.get(name), listeners);
    }

    private void ensureOpen() {
        if (isClosed.get()) {
            throw closedFailure();
        }
    }

    private static DiwanDatabaseException closedFailure() {
        return ManagerErrors.managerClosed("The database manager is closed");
    }

    /**
     * Collects what a {@link DatabaseManager} needs and checks it before the first use.
     *
     * <p>A builder is not thread-safe.
     */
    public static final class Builder {

        private final Map<String, Connector> connectors = new LinkedHashMap<>();
        private final Map<String, Supplier<? extends DataSource>> dataSources = new LinkedHashMap<>();
        private final ManagerListeners listeners = new ManagerListeners();
        private final List<Consumer<ConnectionEvents>> rowHooks = new ArrayList<>();
        private DatabaseConfig config;

        private Builder() {
        }

        /**
         * Sets the connection configs.
         *
         * @param config the config, never {@code null}
         * @return this builder
         * @throws NullPointerException if {@code config} is {@code null}
         */
        public Builder config(DatabaseConfig config) {
            this.config = Objects.requireNonNull(config, "config");
            return this;
        }

        /**
         * Registers connectors, each serving the driver name it reports.
         *
         * @param connectors the connectors, never {@code null}, without {@code null} elements
         * @return this builder
         * @throws NullPointerException if the array or an element is {@code null}
         * @throws DiwanDatabaseException with code {@code DRIVER_ALREADY_REGISTERED} if a driver name is registered
         *     twice
         */
        public Builder connector(Connector... connectors) {
            for (Connector connector : Objects.requireNonNull(connectors, "connectors")) {
                Objects.requireNonNull(connector, "connector");
                String driver = connector.driver();
                if (this.connectors.putIfAbsent(driver, connector) != null) {
                    throw ManagerErrors.driverAlreadyRegistered(
                            "The driver [" + driver + "] is registered twice", driver);
                }
            }
            return this;
        }

        /**
         * Supplies the data source of one connection, such as a pooled one, instead of the one the
         * connector would build from the config.
         *
         * <p>The supplier runs once per build, under that connection's own lock. When the data
         * source is {@link AutoCloseable} the manager closes it after the connector, on purge,
         * disconnect and close.
         *
         * @param name a configured connection name, never {@code null}
         * @param supplier creates the data source, never {@code null}; must not return {@code null}
         * @return this builder
         * @throws NullPointerException if an argument is {@code null}
         * @throws DiwanDatabaseException with code {@code DATA_SOURCE_ALREADY_REGISTERED} if a supplier is already
         *     registered for the name
         */
        public Builder dataSource(String name, Supplier<? extends DataSource> supplier) {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(supplier, "supplier");
            if (dataSources.putIfAbsent(name, supplier) != null) {
                throw ManagerErrors.dataSourceAlreadyRegistered(
                        "A data source is already registered for [" + name + "]", name);
            }
            return this;
        }

        /**
         * Attaches a listener to every connection the manager builds or rebuilds, before it is published.
         *
         * @param listener the listener, never {@code null}
         * @return this builder
         * @throws NullPointerException if {@code listener} is {@code null}
         */
        public Builder listener(ConnectionListener listener) {
            listeners.addConnection(listener);
            return this;
        }

        /**
         * Adds a row hook to every connection the manager builds or rebuilds, before it is published.
         *
         * @param listener the hook, never {@code null}
         * @return this builder
         * @throws NullPointerException if {@code listener} is {@code null}
         * @see ConnectionEvents#onRowsChanged(RowChangeListener)
         */
        public Builder onRowsChanged(RowChangeListener listener) {
            return onRowsChangedExcept(Collections.<String>emptyList(), listener);
        }

        /**
         * Adds a row hook as {@link #onRowsChanged(RowChangeListener)} does, for every table but
         * the listed ones.
         *
         * @param skippedTables the tables to skip, copied, never {@code null}; may be empty
         * @param listener the hook, never {@code null}
         * @return this builder
         * @throws NullPointerException if an argument or a name is {@code null}
         * @throws DiwanDatabaseException with code {@code INVALID_TABLE_NAME} if a name is blank
         * @see ConnectionEvents#onRowsChangedExcept(Collection, RowChangeListener)
         */
        public Builder onRowsChangedExcept(Collection<String> skippedTables, RowChangeListener listener) {
            rowHooks.add(ConnectionEvents.rowHookRegistration(skippedTables, listener));
            return this;
        }

        /**
         * Registers a listener told, before it is published, of each connection the manager builds.
         *
         * @param listener the listener, never {@code null}
         * @return this builder
         * @throws NullPointerException if {@code listener} is {@code null}
         */
        public Builder managerListener(ManagerListener listener) {
            listeners.addManager(listener);
            return this;
        }

        /**
         * Checks the parts and builds the manager. No connection is opened yet.
         *
         * @return the manager, never {@code null}
         * @throws DatabaseConfigException with code {@code INVALID_CONFIG} if no config was set
         * @throws DiwanDatabaseException with code {@code UNKNOWN_CONNECTION} if a data source names a connection
         *     that is not configured
         */
        public DatabaseManager build() {
            if (config == null) {
                throw new DatabaseConfigException("A database config is required", null, null);
            }
            for (String name : dataSources.keySet()) {
                if (!config.names().contains(name)) {
                    throw ConnectionErrors.unknownConnection("A data source is registered for [" + name
                            + "], which is not configured. Known connections: " + config.names(), name);
                }
            }
            return new DatabaseManager(this);
        }
    }
}
