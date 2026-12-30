// --- about start ---
// desc: Configures and builds a root connection, with its drivers, retry policy, listeners and
//   row hooks.
// outline: name, driver, dataSource, readDriver, connectionProvider, retryPolicy, listener,
//   onRowsChanged, onRowsChangedExcept, timeZone, dialect, build
// --- about end ---
package org.aristonis.diwan.database;

import org.aristonis.diwan.database.exception.internal.ConnectionErrors;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.event.ConnectionEvents;
import org.aristonis.diwan.database.event.ConnectionListener;
import org.aristonis.diwan.database.event.RowChangeListener;
import org.aristonis.diwan.database.exception.DriverException;
import org.aristonis.diwan.database.exception.QueryException;
import org.aristonis.diwan.database.internal.Bindings;
import org.aristonis.diwan.database.internal.ConnectionSettings;
import org.aristonis.diwan.database.internal.RootConnection;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import org.aristonis.diwan.database.driver.Driver;
import org.aristonis.diwan.database.jdbc.DataSourceConnectionProvider;
import org.aristonis.diwan.database.jdbc.JdbcConnectionProvider;
import org.aristonis.diwan.database.jdbc.JdbcDriver;
import org.aristonis.diwan.database.jdbc.spi.JdbcDialect;

/**
 * Configures and builds a root {@link Connection}; obtained from {@link Connection#builder()}.
 *
 * <p>A name and exactly one write driver source are required: {@link #driver(Driver)},
 * {@link #dataSource(DataSource)} or {@link #connectionProvider(JdbcConnectionProvider)}. One
 * read driver source is optional: {@link #readDriver(Driver)} or
 * {@link #readDataSource(DataSource)}. The other settings have defaults: an empty table prefix,
 * bindings hidden in error messages, strict transactions on, and cleanup failures logged as
 * warnings through {@code java.util.logging}, no listeners, no row hooks and a query log limited
 * to 1000 entries.
 *
 * <p>A builder is not thread-safe. The connection it builds keeps a snapshot of the settings, so
 * changing the builder afterwards does not affect it.
 */
public final class ConnectionBuilder {

    // The prefix is pasted into identifiers by the grammars, so it must not be able to carry SQL.
    private static final Pattern TABLE_PREFIX = Pattern.compile("[A-Za-z0-9_]*");

    private static final Logger LOGGER = Logger.getLogger(ConnectionBuilder.class.getName());

    private String name;
    private Driver driver;
    private Driver readDriver;
    // JDBC sources are turned into drivers at build(), so dialect(...) can come before or after them.
    private JdbcConnectionProvider jdbcSource;
    private JdbcConnectionProvider readJdbcSource;
    private JdbcDialect dialect;
    private String tablePrefix = "";
    private boolean showBindingsInErrors;
    private boolean strictTransactions = true;
    private boolean threadBoundTransactions = true;
    private boolean sanitizeDriverCause;
    private Consumer<Throwable> cleanupFailureHandler = ConnectionBuilder::logCleanupFailure;
    private RetryPolicy retryPolicy = RetryPolicy.DEFAULT;
    private ZoneId timeZone;
    private int queryLogLimit = ConnectionEvents.DEFAULT_QUERY_LOG_LIMIT;
    private final List<ConnectionListener> listeners = new ArrayList<ConnectionListener>();

    private final List<Consumer<ConnectionEvents>> rowHooks = new ArrayList<>();

    ConnectionBuilder() {
    }

    /**
     * Sets the connection name, which appears in every {@link QueryException}.
     *
     * @param name the name, never {@code null} or blank
     * @return this builder
     * @throws NullPointerException if {@code name} is {@code null}
     * @throws DiwanDatabaseException with code {@code INVALID_CONNECTION_NAME} if {@code name} is empty or
     *     only whitespace
     */
    public ConnectionBuilder name(String name) {
        Objects.requireNonNull(name, "name");
        // trim() rather than isBlank(): isBlank is missing on Android 9.
        if (name.trim().isEmpty()) {
            throw ConnectionErrors.invalidConnectionName("name must not be blank");
        }
        this.name = name;
        return this;
    }

    /**
     * Sets the driver that opens sessions on the database.
     *
     * @param driver the driver, never {@code null}
     * @return this builder
     * @throws NullPointerException if {@code driver} is {@code null}
     * @throws DiwanDatabaseException with code {@code DRIVER_SOURCE_ALREADY_SET} if a driver source was
     *     already set
     */
    public ConnectionBuilder driver(Driver driver) {
        Objects.requireNonNull(driver, "driver");
        ensureNoDriverSource();
        this.driver = driver;
        return this;
    }

    private void ensureNoDriverSource() {
        if (driver != null || jdbcSource != null) {
            throw ConnectionErrors.driverSourceAlreadySet("a driver source is already set");
        }
    }

    private void ensureNoReadDriverSource() {
        if (readDriver != null || readJdbcSource != null) {
            throw ConnectionErrors.driverSourceAlreadySet("a read driver source is already set");
        }
    }

    /**
     * Sets a JDBC data source as the driver source; each session takes a connection from it and
     * closes the connection when done.
     *
     * @param dataSource the data source, never {@code null}
     * @return this builder
     * @throws NullPointerException if {@code dataSource} is {@code null}
     * @throws DiwanDatabaseException with code {@code DRIVER_SOURCE_ALREADY_SET} if a driver source was
     *     already set
     */
    public ConnectionBuilder dataSource(DataSource dataSource) {
        Objects.requireNonNull(dataSource, "dataSource");
        return connectionProvider(new DataSourceConnectionProvider(dataSource));
    }

    /**
     * Sets the driver that opens sessions for read-only selects.
     *
     * @param driver the read driver, never {@code null}
     * @return this builder
     * @throws NullPointerException if {@code driver} is {@code null}
     * @throws DiwanDatabaseException with code {@code DRIVER_SOURCE_ALREADY_SET} if a read driver source
     *     was already set
     */
    public ConnectionBuilder readDriver(Driver driver) {
        Objects.requireNonNull(driver, "driver");
        ensureNoReadDriverSource();
        this.readDriver = driver;
        return this;
    }

    /**
     * Sets a JDBC data source as the read driver source; each read session takes a connection from
     * it and closes the connection when done.
     *
     * @param dataSource the data source, never {@code null}
     * @return this builder
     * @throws NullPointerException if {@code dataSource} is {@code null}
     * @throws DiwanDatabaseException with code {@code DRIVER_SOURCE_ALREADY_SET} if a read driver source
     *     was already set
     */
    public ConnectionBuilder readDataSource(DataSource dataSource) {
        Objects.requireNonNull(dataSource, "dataSource");
        ensureNoReadDriverSource();
        this.readJdbcSource = new DataSourceConnectionProvider(dataSource);
        return this;
    }

    /**
     * Sets a JDBC connection provider as the driver source.
     *
     * @apiNote Use this to join transactions managed elsewhere, such as Spring's: a provider that
     *     reports them as external makes Diwan Database nest inside them with savepoints.
     * @param provider the provider, never {@code null}
     * @return this builder
     * @throws NullPointerException if {@code provider} is {@code null}
     * @throws DiwanDatabaseException with code {@code DRIVER_SOURCE_ALREADY_SET} if a driver source was
     *     already set
     */
    public ConnectionBuilder connectionProvider(JdbcConnectionProvider provider) {
        Objects.requireNonNull(provider, "provider");
        ensureNoDriverSource();
        this.jdbcSource = provider;
        return this;
    }

    /**
     * Sets the dialect that serves the JDBC sources of this connection, the write and the read side,
     * whatever product name the database reports.
     *
     * @apiNote Without it the dialect is picked from the database product name when the connection
     *     first reads its metadata. The order of this call among {@link #dataSource(DataSource)},
     *     {@link #readDataSource(DataSource)} and {@link #connectionProvider(JdbcConnectionProvider)}
     *     does not matter. It does not apply to a driver given to {@link #driver(Driver)} or
     *     {@link #readDriver(Driver)}.
     * @param dialect the dialect, never {@code null}
     * @return this builder
     * @throws NullPointerException if {@code dialect} is {@code null}
     */
    public ConnectionBuilder dialect(JdbcDialect dialect) {
        this.dialect = Objects.requireNonNull(dialect, "dialect");
        return this;
    }

    /**
     * Sets the prefix added to table names.
     *
     * @param tablePrefix the prefix, never {@code null}, may be empty, only ASCII letters, digits and
     *     underscores; the default is empty
     * @return this builder
     * @throws NullPointerException if {@code tablePrefix} is {@code null}
     * @throws DiwanDatabaseException with code {@code INVALID_TABLE_PREFIX} if {@code tablePrefix} holds any
     *     other character
     */
    public ConnectionBuilder tablePrefix(String tablePrefix) {
        Objects.requireNonNull(tablePrefix, "tablePrefix");
        if (!TABLE_PREFIX.matcher(tablePrefix).matches()) {
            throw ConnectionErrors.invalidTablePrefix(
                    "tablePrefix may hold only ASCII letters, digits and underscores");
        }
        this.tablePrefix = tablePrefix;
        return this;
    }

    /**
     * Sets the zone this database's wall-time values are in.
     *
     * @apiNote The connection converts nothing with it; models read it through
     *     {@link Connection#getTimeZone()}. When it is not called the connection has no zone.
     * @param zone the zone, never {@code null}
     * @return this builder
     * @throws NullPointerException if {@code zone} is {@code null}
     */
    public ConnectionBuilder timeZone(ZoneId zone) {
        this.timeZone = Objects.requireNonNull(zone, "zone");
        return this;
    }

    /**
     * Sets whether binding values appear in {@link QueryException} messages.
     *
     * @apiNote Bindings can hold personal data, which is why the default is {@code false}. The
     *     exception carries them in {@link QueryException#getBindings()} either way.
     * @param showBindingsInErrors {@code true} to append binding values to error messages
     * @return this builder
     */
    public ConnectionBuilder showBindingsInErrors(boolean showBindingsInErrors) {
        this.showBindingsInErrors = showBindingsInErrors;
        return this;
    }

    /**
     * Sets whether the driver's own exception is replaced by a safe copy in the cause chain of every
     * failure the connection raises.
     *
     * @apiNote The database's error text often echoes the offending values, and a log line that
     *     prints the cause chain shows it. With this option on, the copy keeps the original class
     *     name as its message, the SQL state, the vendor code and the stack trace, and drops the
     *     text and any suppressed exceptions of the driver's own. {@link DriverException#databaseMessage()}
     *     still returns the text, because reading it is a deliberate call. Failures handed to the
     *     {@linkplain #onCleanupFailure(Consumer) cleanup failure handler} get the same treatment.
     *     The default is {@code false}, which keeps the driver's exception as the cause.
     * @param sanitizeDriverCause {@code true} to replace the driver's exception with a safe copy
     * @return this builder
     */
    public ConnectionBuilder sanitizeDriverCause(boolean sanitizeDriverCause) {
        this.sanitizeDriverCause = sanitizeDriverCause;
        return this;
    }

    /**
     * Sets whether the root connection refuses calls from a thread that is inside a transaction of
     * this connection it is not bound to.
     *
     * @apiNote Such a call would borrow a second connection outside the transaction, so its writes
     *     escape the rollback and a small pool can deadlock. An outermost {@code beginTransaction()}
     *     scope and a transaction of a {@link Connection#session} connection never bind their thread;
     *     a root {@code transaction(...)} does, and its calls join it, unless
     *     {@link #threadBoundTransactions(boolean) thread binding} is off. The refusal covers
     *     {@code afterCommit} and {@code afterRollback} too. Switch it off only for code that writes
     *     outside the transaction on purpose, such as an audit log. The default is {@code true}.
     * @param strictTransactions {@code true} to refuse such calls
     * @return this builder
     */
    public ConnectionBuilder strictTransactions(boolean strictTransactions) {
        this.strictTransactions = strictTransactions;
        return this;
    }

    /**
     * Sets whether a root transaction binds the calling thread to itself.
     *
     * @apiNote When on, a root {@code transaction(...)} binds the calling thread for the life of
     *     the call, so that thread's other calls on this connection (models, queries,
     *     relations) run inside that transaction. Other threads, such as executors, parallel streams
     *     and coroutines that resume on another thread, are not joined. An outermost
     *     {@code beginTransaction()} never binds its thread, so pass its scope to the work; called
     *     from a bound thread it opens a nested scope inside that transaction. When off, those calls use
     *     their own session, and strict mode refuses them. The default is {@code true}.
     * @param threadBoundTransactions {@code true} to bind the calling thread to its transaction
     * @return this builder
     */
    public ConnectionBuilder threadBoundTransactions(boolean threadBoundTransactions) {
        this.threadBoundTransactions = threadBoundTransactions;
        return this;
    }

    /**
     * Sets the handler that receives failures to give a session back after the work succeeded.
     *
     * @apiNote Such a failure never fails the call, because the work already took effect. The
     *     default handler logs it as a warning through {@code java.util.logging}.
     * @param handler the handler, never {@code null}; it may be called from any thread that uses
     *     the connection
     * @return this builder
     * @throws NullPointerException if {@code handler} is {@code null}
     */
    public ConnectionBuilder onCleanupFailure(Consumer<Throwable> handler) {
        this.cleanupFailureHandler = Objects.requireNonNull(handler, "handler");
        return this;
    }

    /**
     * Sets the policy that decides whether a failed call is run again.
     *
     * @apiNote The policy is asked only after Diwan classified the failure and every guard passed,
     *     so it cannot widen what is run again. The attempt cap stays per call. The default is
     *     {@link RetryPolicy#DEFAULT}; {@link RetryPolicy#NEVER} turns retries off.
     * @param policy the policy, never {@code null}
     * @return this builder
     * @throws NullPointerException if {@code policy} is {@code null}
     */
    public ConnectionBuilder retryPolicy(RetryPolicy policy) {
        this.retryPolicy = Objects.requireNonNull(policy, "policy");
        return this;
    }

    /**
     * Adds a listener for the query and transaction events of the connection family.
     *
     * @apiNote Call it once per listener; listeners run in the order they were added. More can be
     *     added or removed later through {@link Connection#events()}.
     * @param listener the listener, never {@code null}
     * @return this builder
     * @throws NullPointerException if {@code listener} is {@code null}
     */
    public ConnectionBuilder listener(ConnectionListener listener) {
        listeners.add(Objects.requireNonNull(listener, "listener"));
        return this;
    }

    /**
     * Adds a row hook for every table of the connection family.
     *
     * @param listener the hook, never {@code null}
     * @return this builder
     * @throws NullPointerException if {@code listener} is {@code null}
     * @see ConnectionEvents#onRowsChanged(RowChangeListener)
     */
    public ConnectionBuilder onRowsChanged(RowChangeListener listener) {
        return onRowsChangedExcept(Collections.<String>emptyList(), listener);
    }

    /**
     * Adds a row hook for every table of the connection family but the listed ones.
     *
     * @param skippedTables the tables to skip, copied, never {@code null}; may be empty
     * @param listener the hook, never {@code null}
     * @return this builder
     * @throws NullPointerException if an argument or a name is {@code null}
     * @throws DiwanDatabaseException with code {@code INVALID_TABLE_NAME} if a name is blank
     * @see ConnectionEvents#onRowsChangedExcept(Collection, RowChangeListener)
     */
    public ConnectionBuilder onRowsChangedExcept(Collection<String> skippedTables, RowChangeListener listener) {
        rowHooks.add(ConnectionEvents.rowHookRegistration(skippedTables, listener));
        return this;
    }

    /**
     * Sets how many statements the query log keeps.
     *
     * @apiNote The log is off until {@link ConnectionEvents#enableQueryLog()} is called; once full,
     *     the oldest entry is dropped for each new one.
     * @param queryLogLimit the most entries kept, greater than 0; the default is 1000
     * @return this builder
     * @throws DiwanDatabaseException with code {@code INVALID_QUERY_LOG_LIMIT} if {@code queryLogLimit} is 0
     *     or negative
     */
    public ConnectionBuilder queryLogLimit(int queryLogLimit) {
        if (queryLogLimit < 1) {
            throw ConnectionErrors.invalidQueryLogLimit("queryLogLimit must be greater than 0");
        }
        this.queryLogLimit = queryLogLimit;
        return this;
    }

    /**
     * Builds the root connection.
     *
     * @apiNote Build once at startup and share the instance. Each call creates a new root
     *     connection with its own transaction state. A data source or driver created for each
     *     request or loop step and never closed keeps its connections open until the database
     *     reaches its connection limit. Close the data source at shutdown.
     * @return a new connection, safe to share between threads, never {@code null}
     * @throws DiwanDatabaseException with code {@code CONNECTION_NAME_REQUIRED} if no name was set,
     *     {@code DRIVER_SOURCE_REQUIRED} if no driver source was set, or
     *     {@code DIALECT_WITHOUT_JDBC_DRIVER} if a dialect was set together with a driver given to
     *     {@link #driver(Driver)} or {@link #readDriver(Driver)}
     */
    public Connection build() {
        if (name == null) {
            throw ConnectionErrors.connectionNameRequired("a connection name is required");
        }
        if (driver == null && jdbcSource == null) {
            throw ConnectionErrors.driverSourceRequired("a driver source is required");
        }
        if (dialect != null && (driver != null || readDriver != null)) {
            throw ConnectionErrors.dialectWithoutJdbcDriver(
                    "a dialect applies only to a data source or a connection provider, not to a driver");
        }
        Driver writeDriver = driver != null ? driver : jdbcDriver(jdbcSource);
        Driver readSide = readDriver;
        if (readSide == null && readJdbcSource != null) {
            readSide = jdbcDriver(readJdbcSource);
        }
        Connection built = new RootConnection(writeDriver, readSide, new ConnectionSettings(
                name, tablePrefix, showBindingsInErrors, strictTransactions, threadBoundTransactions,
                sanitizeDriverCause, cleanupFailureHandler, retryPolicy, writeDriver, timeZone, queryLogLimit,
                new ArrayList<ConnectionListener>(listeners)));
        for (Consumer<ConnectionEvents> hook : rowHooks) {
            hook.accept(built.events());
        }
        return built;
    }

    private JdbcDriver jdbcDriver(JdbcConnectionProvider provider) {
        return dialect == null ? new JdbcDriver(provider) : new JdbcDriver(provider, dialect);
    }

    private static void logCleanupFailure(Throwable failure) {
        LOGGER.log(Level.WARNING, "Failed to give a database session back after the work succeeded", failure);
    }
}
