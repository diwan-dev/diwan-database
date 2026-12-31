// --- about start ---
// desc: Connects to SQLite databases and provides the SQLite connector under the driver name
//   sqlite.
// outline: DRIVER, connect, readSource, query, schema, close, lock, jdbcUrl, databaseFile
// --- about end ---
package org.aristonis.diwan.database.sqlite.jdbc;

import java.io.File;
import java.net.URI;
import java.sql.SQLException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.sql.DataSource;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.ConnectionBuilder;
import org.aristonis.diwan.database.exception.DatabaseConfigException;
import org.aristonis.diwan.database.exception.DriverException;
import org.aristonis.diwan.database.exception.internal.ConnectionErrors;
import org.aristonis.diwan.database.jdbc.DriverManagerDataSource;
import org.aristonis.diwan.database.jdbc.JdbcFailures;
import org.aristonis.diwan.database.manager.ConnectionConfig;
import org.aristonis.diwan.database.manager.Connector;
import org.aristonis.diwan.database.manager.MigrationLock;
import org.aristonis.diwan.database.query.QueryFactory;
import org.aristonis.diwan.database.schema.Schema;
import org.aristonis.diwan.database.sqlite.FileMigrationLock;
import org.aristonis.diwan.database.sqlite.SQLiteNames;
import org.aristonis.diwan.database.sqlite.SQLiteQuery;
import org.aristonis.diwan.database.sqlite.SQLiteSchema;
import org.aristonis.diwan.database.sqlite.SqliteTransactionMode;

/**
 * The {@link Connector} for SQLite, driver name {@code sqlite}.
 *
 * <p>The {@code database} setting is a file path or {@code :memory:}; one that starts with
 * {@code :resource:}, which the driver would fetch from a URL or the classpath, is refused. A
 * {@code url} setting, when present, replaces both; unless a data source is supplied it must
 * start with {@code jdbc:sqlite:} in any letter case. Both are used as written, spaces included.
 * The connector adds the configured
 * options as URL parameters; a parameter the URL already names wins. A URL without parameters that
 * ends in a space or a control character gets a bare {@code ?}, because the driver would otherwise
 * trim the end of the file name.
 *
 * <p>The {@code foreign_keys} option, {@code true} or {@code false}, turns foreign key enforcement
 * on or off for every connection. When it is not set the connector passes nothing, and SQLite then
 * runs with foreign keys off.
 *
 * <p>An in-memory database ({@code :memory:}, or a {@code url} of {@code jdbc:sqlite::memory:},
 * {@code jdbc:sqlite:file::memory:} or any URL with {@code mode=memory}) is private to one JDBC
 * connection in SQLite. The connector therefore opens one connection, keeps it for the life of the
 * Diwan connection and lends it to one session at a time; a second session waits until the first
 * ends, up to the {@code busy_timeout} option in whole milliseconds (default 30000), then fails with an
 * {@link SQLException}. The data lives until {@link #close(Connection)} runs, that is, until the
 * manager purges or closes the connection. A session that needs the database while another session
 * of the same thread holds it, such as a seeder that queries inside its own transaction, must use
 * the transaction's connection.
 *
 * <p>The {@code transaction_mode} option, {@code deferred}, {@code immediate} or {@code exclusive} in
 * any ASCII letter case, sets how a transaction begins and is passed to the driver as {@code transaction_mode=<UPPER>}
 * unless the URL already names it; unset leaves the driver's default, deferred. A deferred transaction
 * that reads and then writes can fail with a busy error when another writer got in between; immediate
 * takes the write lock at the start and makes writers queue. The {@code busy_timeout} option, when set,
 * is also passed to every URL the connector builds, file or in-memory, as {@code busy_timeout=<milliseconds>}
 * unless the URL names it, so a writer waits that long for the lock; unset leaves the driver's own wait.
 * The {@code lock_wait} option, a whole number of milliseconds, is another spelling of
 * {@code busy_timeout}; when both are set they must name the same number of milliseconds. Both
 * are plain whole numbers: a unit suffix, a sign or spaces are refused.
 *
 * <p>The {@code timezone} option, an IANA name or an offset such as {@code +03:00}, is the zone models
 * read and write wall time in.
 *
 * <p>When the application supplies a {@link DataSource}, it is used as is: no URL is built, no
 * option, including {@code transaction_mode} and {@code busy_timeout}, is applied and no connection is held back.
 * A connection it hands out in manual-commit mode still commits through the driver's {@code commit()}, which
 * begins a new transaction in immediate mode.
 *
 * <p>A migration run on a file database takes a {@link FileMigrationLock} on a {@code .migrate.lock}
 * file beside the database file, so two processes do not migrate it at once. The file is the
 * {@code database} setting, or else the target of the {@code url} setting; a {@code file:} target is
 * read as a URI. The {@code lock_wait} option sets how long a run waits for the lock, 60 seconds when
 * unset. An in-memory database has no lock. A supplied {@link DataSource} gets the lock only when
 * the {@code database} or {@code url} setting names the file; without either there is no lock.
 *
 * <p>A read side opens its database read-only: a write through it fails, and a missing read file is
 * not created. The URL of a read side may not set {@code open_mode}, whether the
 * read side sets the URL itself or takes the write side's. The write side uses an
 * {@code open_mode} in its URL as written.
 *
 * <p>Instances are safe to share across threads and across connection names.
 */
public final class SQLiteConnector implements Connector {

    /** The driver name this connector answers to. */
    public static final String DRIVER = "sqlite";

    private static final Logger LOGGER = Logger.getLogger(SQLiteConnector.class.getName());
    private static final String URL_PREFIX = "jdbc:sqlite:";
    private static final String FILE_SCHEME = "file:";
    // The driver matches it in this letter case only.
    private static final String RESOURCE_PREFIX = ":resource:";
    private static final String FOREIGN_KEYS = "foreign_keys";
    private static final String BUSY_TIMEOUT = "busy_timeout";
    private static final String LOCK_WAIT = "lock_wait";
    private static final String OPEN_MODE = "open_mode";
    // SQLITE_OPEN_READONLY, read by the driver as the open flags.
    private static final String READ_ONLY_FLAG = "1";

    // The single-connection sources are looked up by the identity of the connection they serve.
    private final Map<Connection, SingleConnectionDataSource> memorySources =
            Collections.synchronizedMap(new IdentityHashMap<>());

    /**
     * Creates a connector.
     */
    public SQLiteConnector() {
    }

    @Override
    public String driver() {
        return DRIVER;
    }

    /**
     * {@inheritDoc}
     *
     * <p>Foreign keys are off when {@code foreign_keys} is not set and the URL does not name it.
     *
     * @throws DatabaseConfigException if neither {@code url} nor {@code database} is set, if
     *     {@code database} is blank, contains a {@code ?} or starts with {@code :resource:}, if no
     *     data source is supplied and {@code url} does not start with {@code jdbc:sqlite:}, if
     *     {@code busy_timeout} is
     *     negative or above the largest 32-bit number of milliseconds, if {@code lock_wait} is
     *     outside its range, if both are set and differ, if the read side is an in-memory
     *     database, if a read {@code url} does not start with {@code jdbc:sqlite:}, if the URL of
     *     the read side sets {@code open_mode}, or if the database is in memory and a read side
     *     is set
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if
     *     {@code foreign_keys} is not {@code true} or {@code false}, if {@code transaction_mode}
     *     is not deferred, immediate or exclusive, or if {@code busy_timeout} or {@code lock_wait}
     *     is not a whole number, if a setting it reads has the wrong form, or if one of these
     *     is a list or group that is not empty
     * @throws DriverException if the in-memory database cannot be opened
     */
    @Override
    public Connection connect(ConnectionConfig config, DataSource dataSource) {
        String url = dataSource == null ? ownUrl(config) : null;
        // Reads the settings first, so a wrong one opens no in-memory database.
        ConnectionBuilder builder = configured(config);
        DataSource readSource = readSource(config, dataSource);
        SingleConnectionDataSource memory = url != null && isMemoryUrl(url) ? openMemory(config, url) : null;
        DataSource source = dataSource != null ? dataSource : memory != null ? memory : newDataSource(config, url);
        try {
            builder.dataSource(source);
            if (readSource != null) {
                builder.readDataSource(readSource);
            }
            Connection connection = builder.build();
            if (memory != null) {
                memorySources.put(connection, memory);
            }
            return connection;
        } catch (RuntimeException | Error e) {
            closeQuietly(memory);
            throw e;
        }
    }

    // A setting that is not set is left to the builder.
    private static ConnectionBuilder configured(ConnectionConfig config) {
        ConnectionBuilder builder = Connection.builder().name(config.name())
                .dialect(XerialDialect.INSTANCE);
        config.prefix().ifPresent(builder::tablePrefix);
        config.strictTransactions().ifPresent(builder::strictTransactions);
        config.threadBoundTransactions().ifPresent(builder::threadBoundTransactions);
        config.timeZone().ifPresent(builder::timeZone);
        return builder;
    }

    // Refuses another driver's URL, which DriverManager would otherwise open with that driver.
    private static String ownUrl(ConnectionConfig config) {
        String url = config.url().orElse(null);
        if (url != null && !isSqliteUrl(url)) {
            throw ConnectionErrors.invalidConfig(config.name(), config.key("url"),
                    "must start with " + URL_PREFIX);
        }
        return jdbcUrl(config);
    }

    // Runs before the write side opens, so a refused read side leaves no database file behind.
    // Package-private so tests can open the read source without a connection.
    static DataSource readSource(ConnectionConfig config, DataSource dataSource) {
        ConnectionConfig read = config.readConfig().orElse(null);
        if (read == null) {
            return null;
        }
        if (dataSource == null && isMemoryUrl(jdbcUrl(config))) {
            throw ConnectionErrors.invalidConfig(config.name(), config.key("read"),
                    "cannot be set while the database is in memory");
        }
        String readUrl = jdbcUrl(read);
        if (!isSqliteUrl(readUrl)) {
            throw ConnectionErrors.invalidConfig(read.name(), read.key("url"),
                    "must start with " + URL_PREFIX);
        }
        if (isMemoryUrl(readUrl)) {
            throw ConnectionErrors.invalidConfig(config.name(), config.key("read"),
                    "cannot name an in-memory database as the read side");
        }
        if (hasQueryParameter(readUrl, OPEN_MODE)) {
            throw ConnectionErrors.invalidConfig(read.name(), read.key("url"),
                    "must not set " + OPEN_MODE + ": the read side is always read-only");
        }
        return newDataSource(read, addParameter(readUrl, OPEN_MODE, READ_ONLY_FLAG));
    }

    @Override
    public QueryFactory query(Connection connection) {
        return SQLiteQuery.of(connection);
    }

    @Override
    public Schema schema(Connection connection) {
        return SQLiteSchema.of(connection);
    }

    /**
     * {@inheritDoc}
     *
     * <p>Closes the connection of an in-memory database, which drops the database. Does nothing for
     * a connection without one.
     */
    @Override
    public void close(Connection connection) {
        closeQuietly(memorySources.remove(connection));
    }

    /**
     * {@inheritDoc}
     *
     * <p>The lock is a {@link FileMigrationLock} on the database file; it is empty for an in-memory
     * database and when no setting names the file.
     *
     * @throws DatabaseConfigException if {@code url} is empty or {@code lock_wait} is outside its
     *     range
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if a setting it
     *     reads has the wrong form or is a list or group that is not empty
     */
    @Override
    public Optional<MigrationLock> lock(ConnectionConfig config, DataSource dataSource) {
        Optional<File> file = databaseFile(config);
        if (!file.isPresent()) {
            return Optional.empty();
        }
        OptionalLong lockWait = config.lockWaitMillis();
        File database = file.get();
        MigrationLock lock = lockWait.isPresent()
                ? new FileMigrationLock(() -> database, lockWait.getAsLong(), TimeUnit.MILLISECONDS)
                : new FileMigrationLock(() -> database);
        return Optional.of(lock);
    }

    // Package-private so tests can check which file is locked.
    static Optional<File> databaseFile(ConnectionConfig config) {
        // The url wins over database, as in jdbcUrl, so the lock sits beside the file actually opened.
        String database = config.database().orElse("");
        String url = config.url().orElse(database.trim().isEmpty() ? null : URL_PREFIX + database);
        if (url == null || isMemoryUrl(url)) {
            return Optional.empty();
        }
        String target = urlTarget(url);
        return target == null || target.isEmpty() ? Optional.empty() : Optional.of(fileOf(target));
    }

    // A file: target is a URI, so %20 and file:///path decode; anything the URI parser refuses is a plain path.
    private static File fileOf(String target) {
        if (!target.regionMatches(true, 0, FILE_SCHEME, 0, FILE_SCHEME.length())) {
            return new File(target);
        }
        try {
            return new File(new URI(target));
        } catch (java.net.URISyntaxException | IllegalArgumentException e) {
            return new File(target.substring(FILE_SCHEME.length()));
        }
    }

    // Package-private so tests can check the URL without opening a database.
    static String jdbcUrl(ConnectionConfig config) {
        String url = config.url().orElse(null);
        if (url != null) {
            return withOptions(url, config);
        }
        String database = config.database().orElse("");
        if (database.trim().isEmpty()) {
            throw ConnectionErrors.invalidConfig(config.name(), config.key("database"),
                    "must name a database path or :memory:");
        }
        if (database.indexOf('?') >= 0) {
            // A ? would turn the rest of the path into driver parameters such as open_mode.
            throw ConnectionErrors.invalidConfig(config.name(), config.key("database"),
                    "must not contain a ? character");
        }
        if (database.startsWith(RESOURCE_PREFIX)) {
            // The driver would download or unpack the named resource and open the copy.
            throw ConnectionErrors.invalidConfig(config.name(), config.key("database"),
                    "must not start with " + RESOURCE_PREFIX);
        }
        return withOptions(URL_PREFIX + database, config);
    }

    private static String withOptions(String url, ConnectionConfig config) {
        String full = withBusyTimeout(
                withTransactionMode(withForeignKeys(url, config), config), config);
        return keepTrailingSpace(full);
    }

    // The driver trims the whole URL, which would cut the end off a file name. With parameters the
    // name ends before the ? and is safe, and a ? added there would become part of the last value.
    private static String keepTrailingSpace(String url) {
        boolean isTrimmed = url.indexOf('?') < 0 && !url.isEmpty()
                && url.charAt(url.length() - 1) <= ' ';
        return isTrimmed ? url + "?" : url;
    }

    private static String withTransactionMode(String url, ConnectionConfig config) {
        Optional<SqliteTransactionMode> mode =
                config.option(SqliteTransactionMode.KEY, SqliteTransactionMode.class);
        return mode.isPresent() ? appendOption(url, SqliteTransactionMode.KEY, mode.get().name()) : url;
    }

    private static String withBusyTimeout(String url, ConnectionConfig config) {
        OptionalLong wait = busyTimeoutMillis(config);
        return wait.isPresent()
                ? appendOption(url, BUSY_TIMEOUT, Long.toString(wait.getAsLong()))
                : url;
    }

    private static String appendOption(String url, String name, String value) {
        return hasQueryParameter(url, name) ? url : addParameter(url, name, value);
    }

    private static String addParameter(String url, String name, String value) {
        return url + (url.indexOf('?') >= 0 ? "&" : "?") + name + "=" + value;
    }

    // Only the query part counts, not a path holding the name. Like the driver, the match trims the
    // name, ignores its case and needs no value.
    private static boolean hasQueryParameter(String url, String name) {
        int query = url.indexOf('?');
        if (query < 0) {
            return false;
        }
        for (String pair : url.substring(query + 1).split("&")) {
            if (name.equalsIgnoreCase(pair.split("=", 2)[0].trim())) {
                return true;
            }
        }
        return false;
    }

    private static String withForeignKeys(String url, ConnectionConfig config) {
        if (hasQueryParameter(url, FOREIGN_KEYS)) {
            return url;
        }
        Optional<Boolean> isEnabled = config.option(FOREIGN_KEYS, boolean.class);
        return isEnabled.isPresent()
                ? appendOption(url, FOREIGN_KEYS, isEnabled.get().toString())
                : url;
    }

    // Package-private so tests can check which URLs get a single connection.
    static boolean isMemoryUrl(String url) {
        String target = urlTarget(url);
        if (target == null) {
            return false;
        }
        // The target is the part before the query; the query can carry mode=memory of a file: URI.
        return SQLiteNames.isMemoryTarget(target) || SQLiteNames.isMemoryTarget(url.substring(URL_PREFIX.length()));
    }

    // The part of a jdbc:sqlite: URL between the prefix and the query, in its original case; null for another URL.
    static String urlTarget(String url) {
        if (!isSqliteUrl(url)) {
            return null;
        }
        int query = url.indexOf('?');
        return query < 0 ? url.substring(URL_PREFIX.length()) : url.substring(URL_PREFIX.length(), query);
    }

    private static boolean isSqliteUrl(String url) {
        return url.regionMatches(true, 0, URL_PREFIX, 0, URL_PREFIX.length());
    }

    private static DataSource newDataSource(ConnectionConfig config, String url) {
        return new DriverManagerDataSource(url, config.username().orElse(null), config.password().orElse(null));
    }

    private static SingleConnectionDataSource openMemory(ConnectionConfig config, String url) {
        OptionalLong wait = busyTimeoutMillis(config);
        java.sql.Connection real;
        try {
            real = newDataSource(config, url).getConnection();
        } catch (SQLException e) {
            throw new DriverException(
                    "Cannot open the in-memory database of connection [" + config.name() + "]",
                    JdbcFailures.translate(e, XerialDialect.INSTANCE).kinds(), e);
        }
        return wait.isPresent()
                ? new SingleConnectionDataSource(config.name(), real, wait.getAsLong())
                : new SingleConnectionDataSource(config.name(), real);
    }

    // busy_timeout and lock_wait name the same wait; one of them, or both when they agree, sets it.
    private static OptionalLong busyTimeoutMillis(ConnectionConfig config) {
        OptionalLong busy = busyTimeoutOption(config);
        OptionalLong lockWait = config.lockWaitMillis();
        if (!lockWait.isPresent()) {
            return busy;
        }
        if (busy.isPresent() && busy.getAsLong() != lockWait.getAsLong()) {
            throw ConnectionErrors.invalidConfig(config.name(), config.key(LOCK_WAIT),
                    "must agree with " + BUSY_TIMEOUT + ": both name the same wait");
        }
        return lockWait;
    }

    // The driver reads the wait as a 32-bit number, so a larger one is refused rather than wrapped.
    private static OptionalLong busyTimeoutOption(ConnectionConfig config) {
        Optional<Long> busy = config.option(BUSY_TIMEOUT, long.class);
        if (busy.isPresent() && (busy.get() < 0 || busy.get() > Integer.MAX_VALUE)) {
            throw ConnectionErrors.invalidConfig(config.name(), config.key(BUSY_TIMEOUT),
                    "must be a number of milliseconds from 0 to " + Integer.MAX_VALUE);
        }
        return busy.isPresent() ? OptionalLong.of(busy.get()) : OptionalLong.empty();
    }

    private static void closeQuietly(SingleConnectionDataSource memory) {
        if (memory == null) {
            return;
        }
        try {
            memory.close();
        } catch (SQLException e) {
            LOGGER.log(Level.WARNING, "Failed to close the in-memory SQLite database", e);
        }
    }
}
