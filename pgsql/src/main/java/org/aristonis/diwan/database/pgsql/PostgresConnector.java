// --- about start ---
// desc: Connects to PostgreSQL: builds the JDBC URL, sessions, query, schema and migration lock.
// outline: PostgresConnector, DRIVER, driver, connect, query, schema, lock, jdbcUrl
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.time.ZoneId;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.ConnectionBuilder;
import org.aristonis.diwan.database.exception.DatabaseConfigException;
import org.aristonis.diwan.database.exception.internal.ConnectionErrors;
import org.aristonis.diwan.database.exception.internal.QueryErrors;
import org.aristonis.diwan.database.jdbc.DriverManagerDataSource;
import org.aristonis.diwan.database.manager.ConnectionConfig;
import org.aristonis.diwan.database.manager.Connector;
import org.aristonis.diwan.database.manager.MigrationLock;
import org.aristonis.diwan.database.query.QueryFactory;
import org.aristonis.diwan.database.schema.Schema;

/**
 * The {@link Connector} for PostgreSQL, driver name {@code pgsql}.
 *
 * <p>A connection is described either by a {@code url}, used as given, or by {@code host},
 * {@code port} and {@code database}. Without a {@code port} the URL holds none, so the
 * PostgreSQL JDBC driver uses its own default. The {@code sslmode} option and the
 * {@code search_path} option (also spelled {@code schema}) are added to the URL as the
 * {@code sslmode} and {@code currentSchema} parameters of the PostgreSQL JDBC driver, unless the
 * URL already sets them. Each value is read from the connection's config and used as it
 * is stored, with no trimming; an option stored as null or missing adds nothing, and an empty
 * value is added as an empty parameter. The user name and password are never put in the URL;
 * they go to the driver separately. The PostgreSQL JDBC driver must be on the application's class path.
 *
 * <p>The {@code lock_wait} option, a whole number of milliseconds such as {@code 5000}, sets the
 * {@code lock_timeout} of every session through the {@code options} parameter of the URL; a value the
 * URL already has in {@code options} is kept and the setting is added after it.
 *
 * <p>The optional {@code timezone} option, an IANA name such as {@code UTC} or an offset such as
 * {@code +03:00}, is shared by every driver: it is the zone models read and write wall time in. On
 * PostgreSQL it also runs {@code SET TIME ZONE} on every connection handed out (one statement per
 * checkout), whether the data source is built from the settings or supplied. An offset such as
 * {@code +03:00} means UTC+3. A pool that resets sessions ({@code DISCARD ALL} or {@code RESET ALL})
 * undoes the session setting, so with such a pool set the zone in the pool's init SQL or on the
 * server instead.
 *
 * <p>The migration lock is a {@link PostgresMigrationLock} over the connection's data source. The
 * optional {@code migration_lock} option names that lock; connections that name the same lock wait
 * for each other. Without the option the lock keeps its own name,
 * {@link PostgresMigrationLock#DEFAULT_NAME}. The name is used as it is stored, so a name with
 * spaces or a line break around it keeps them, and a blank value, one of only whitespace, is
 * refused.
 *
 * <p>A table prefix, strict transactions and thread-bound transactions are passed on only when
 * set; otherwise the {@link ConnectionBuilder} keeps its own defaults.
 *
 * <p>The connection is built with {@link PostgresDialect}, on the write and the read side, so the
 * database is not detected from its product name.
 *
 * <p>Instances hold no state and are safe to share across threads.
 */
public final class PostgresConnector implements Connector {

    /** The driver name this connector answers to. */
    public static final String DRIVER = "pgsql";

    private static final Pattern OPTIONS_PARAMETER = Pattern.compile("[?&]options=");
    private static final String MIGRATION_LOCK_OPTION = "migration_lock";
    private static final String URL_PREFIX = "jdbc:postgresql://";

    /**
     * Creates a connector.
     */
    public PostgresConnector() {
    }

    @Override
    public String driver() {
        return DRIVER;
    }

    /**
     * {@inheritDoc}
     *
     * @throws DatabaseConfigException if neither {@code url} nor {@code host} and
     *     {@code database} are set, the {@code host} is not a plain host name or address, the
     *     {@code timezone} option is not a valid zone, or {@code lock_wait} is outside 1 to
     *     2147483647 milliseconds; the message and the key name the full config key, under
     *     {@code read} for a value that the read side sets itself
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if a setting it
     *     reads has the wrong form or is a list or group that is not empty
     */
    @Override
    public Connection connect(ConnectionConfig config, DataSource dataSource) {
        ConnectionBuilder builder = Connection.builder().name(config.name())
                .dataSource(sourceOf(config, dataSource))
                .dialect(PostgresDialect.INSTANCE);
        config.prefix().ifPresent(builder::tablePrefix);
        config.strictTransactions().ifPresent(builder::strictTransactions);
        config.threadBoundTransactions().ifPresent(builder::threadBoundTransactions);
        config.timeZone().ifPresent(builder::timeZone);
        config.readConfig().ifPresent(read -> builder.readDataSource(sourceOf(read, null)));
        return builder.build();
    }

    @Override
    public QueryFactory query(Connection connection) {
        return PostgresQuery.of(connection);
    }

    @Override
    public Schema schema(Connection connection) {
        return PostgresSchema.of(connection);
    }

    /**
     * {@inheritDoc}
     *
     * @return a {@link PostgresMigrationLock} named by the {@code migration_lock} option as
     *     stored, or with the lock's own default name when the option is missing or stored as
     *     null, over the supplied data source or over a new one built from the settings when none
     *     is supplied
     * @throws DatabaseConfigException if the {@code migration_lock} option is blank, or the
     *     settings are not valid for the data source built from them
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if a setting it
     *     reads has the wrong form or is a list or group that is not empty
     */
    @Override
    public Optional<MigrationLock> lock(ConnectionConfig config, DataSource dataSource) {
        DataSource source = sourceOf(config, dataSource);
        Optional<String> name = lockNameOf(config);
        return Optional.of(name.isPresent()
                ? new PostgresMigrationLock(source, name.get())
                : new PostgresMigrationLock(source));
    }

    private static Optional<String> lockNameOf(ConnectionConfig config) {
        Optional<String> name = config.option(MIGRATION_LOCK_OPTION, String.class);
        // Blank is judged on a trimmed copy only; the name itself is kept as written.
        if (name.isPresent() && name.get().trim().isEmpty()) {
            throw ConnectionErrors.invalidConfig(config.name(), config.key(MIGRATION_LOCK_OPTION),
                    "must not be blank");
        }
        return name;
    }

    private static DataSource sourceOf(ConnectionConfig config, DataSource dataSource) {
        Optional<ZoneId> zone = config.timeZone();
        DataSource source = dataSource != null ? dataSource
                : new DriverManagerDataSource(jdbcUrl(config),
                        config.username().orElse(null), config.password().orElse(null));
        return zone.<DataSource>map(z -> new SessionTimeZoneDataSource(source, z)).orElse(source);
    }

    // Package-private so tests can check the URL without a server.
    static String jdbcUrl(ConnectionConfig config) {
        String base = config.url().orElseGet(() -> hostUrl(config));
        base = withParameter(base, "sslmode", config.option("sslmode", String.class).orElse(null));
        String schema = config.option("search_path", String.class)
                .orElseGet(() -> config.option("schema", String.class).orElse(null));
        return withLockTimeout(withParameter(base, "currentSchema", schema), config);
    }

    private static String withLockTimeout(String url, ConnectionConfig config) {
        OptionalLong millis = config.lockWaitMillis();
        if (!millis.isPresent()) {
            return url;
        }
        return withServerSetting(url, "-c lock_timeout=" + millis.getAsLong());
    }

    // Adds one "-c name=value" setting to the options parameter, after any value the URL already has.
    private static String withServerSetting(String url, String setting) {
        int start = optionsValueStart(url);
        if (start < 0) {
            return url + (url.indexOf('?') >= 0 ? "&" : "?") + "options=" + encode(setting);
        }
        int end = url.indexOf('&', start);
        int stop = end < 0 ? url.length() : end;
        return url.substring(0, stop) + "%20" + encode(setting) + url.substring(stop);
    }

    // The index just after "options=" in the query, or -1 when the URL has no such parameter.
    private static int optionsValueStart(String url) {
        Matcher matcher = OPTIONS_PARAMETER.matcher(url);
        return matcher.find() ? matcher.end() : -1;
    }

    private static String hostUrl(ConnectionConfig config) {
        String host = config.host().orElseThrow(() -> ConnectionErrors.invalidConfig(
                config.name(), config.key("host"), "must be set when no url is set"));
        requireSafeHost(host, config);
        String database = config.database().orElse("");
        if (database.trim().isEmpty()) {
            throw ConnectionErrors.invalidConfig(config.name(), config.key("database"),
                    "must be set and not blank when no url is set");
        }
        String hostText = host.indexOf(':') >= 0 && !host.startsWith("[") ? "[" + host + "]" : host;
        OptionalInt port = config.port();
        String portText = port.isPresent() ? ":" + port.getAsInt() : "";
        return URL_PREFIX + hostText + portText + "/" + encode(database);
    }

    // The host goes into the URL unencoded, so a value that could open a path, a query, a
    // fragment or a credential part is refused. A comma separates hosts; "%" is allowed only
    // inside brackets, for an IPv6 zone id.
    private static void requireSafeHost(String host, ConnectionConfig config) {
        boolean isSafe = !host.isEmpty();
        for (String entry : host.split(",", -1)) {
            isSafe = isSafe && isSafeHostEntry(entry);
        }
        if (!isSafe) {
            throw ConnectionErrors.invalidConfig(config.name(), config.key("host"),
                    "is not a plain host name or address");
        }
    }

    private static boolean isSafeHostEntry(String entry) {
        boolean isBracketed = entry.length() > 2 && entry.startsWith("[") && entry.endsWith("]");
        String text = isBracketed ? entry.substring(1, entry.length() - 1) : entry;
        if (text.isEmpty()) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            boolean isBad = c <= ' ' || c == 0x7f || Character.isWhitespace(c)
                    || "/?#&;=@\\[]".indexOf(c) >= 0 || (c == '%' && !isBracketed);
            if (isBad) {
                return false;
            }
        }
        return true;
    }

    private static String withParameter(String url, String name, String value) {
        if (value == null || hasParameter(url, name)) {
            return url;
        }
        return url + (url.indexOf('?') >= 0 ? "&" : "?") + name + "=" + encode(value);
    }

    private static boolean hasParameter(String url, String name) {
        int query = url.indexOf('?');
        return query >= 0 && url.substring(query).matches("(?s).*[?&]" + name + "=.*");
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8").replace("+", "%20");
        } catch (UnsupportedEncodingException e) {
            throw QueryErrors.utf8Unavailable("UTF-8 is always supported", e);
        }
    }
}
