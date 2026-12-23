// --- about start ---
// desc: Holds the named connection configs and the name of the default one, read from a
//   contracts config source.
// outline: CONNECTIONS, from, defaultConnection, connection, names
// --- about end ---
package org.aristonis.diwan.database.manager;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import org.aristonis.diwan.contracts.config.ConfigSource;
import org.aristonis.diwan.database.exception.DatabaseConfigException;

/**
 * The set of named connection configs and the name of the default one.
 *
 * <p>Read from a contracts {@link ConfigSource} with {@link #from(ConfigSource)}. The keys are
 * listed on that method. The config keeps no copy of the settings that drivers read: each
 * {@link ConnectionConfig} holds the source itself, and a driver reads its own options from it
 * when it connects.
 *
 * <p>Instances are immutable and safe to share between threads, as long as the source is.
 */
public final class DatabaseConfig {

    private static final String DEFAULT_KEY = "database.default";
    /** The key prefix under which every named connection is stored. */
    public static final String CONNECTIONS = "database.connections";
    private static final String READ_KEY = "read";
    private static final Set<String> READ_SIDE_KEYS = Collections.unmodifiableSet(
            new TreeSet<>(Arrays.asList(
                    "host", "port", "database", "username", "password", "url")));
    private static final Set<String> CORE_KEYS = Collections.unmodifiableSet(
            new TreeSet<>(Arrays.asList(
                    "driver", "url", "host", "port", "database", "username", "password",
                    "prefix", "strict_transactions", "thread_bound_transactions")));

    private final String defaultConnection;
    private final Map<String, ConnectionConfig> connections;

    private DatabaseConfig(String defaultConnection, Map<String, ConnectionConfig> connections) {
        this.defaultConnection = defaultConnection;
        this.connections = Collections.unmodifiableMap(new LinkedHashMap<>(connections));
    }

    /**
     * Reads the config from a contracts config source.
     *
     * <p>Values are used exactly as written: nothing is trimmed, no {@code ${NAME}} reference is
     * resolved and no case is folded. Every key is read with the getter named here, so a value
     * of the wrong form fails with the contracts error that names the key.
     *
     * <ul>
     *   <li>{@code database.default}: the default connection name, required, text;
     *   <li>{@code database.connections.<name>.driver}: required, text, not empty;
     *   <li>{@code database.connections.<name>.url}, {@code host}, {@code database},
     *       {@code username}, {@code password}: text;
     *   <li>{@code database.connections.<name>.prefix}: text, default empty;
     *   <li>{@code database.connections.<name>.port}: whole number from 1 to 65535;
     *   <li>{@code database.connections.<name>.strict_transactions} and
     *       {@code thread_bound_transactions}: {@code true} or {@code false}, default
     *       {@code true};
     *   <li>{@code database.connections.<name>.read.host}, {@code database}, {@code username},
     *       {@code password}, {@code url}: text; {@code read.port}: whole number from 1 to
     *       65535; {@code read} itself holds no value and no other key under it is allowed;
     *   <li>{@code database.connections.<name>.lock_wait} and {@code busy_timeout}: whole
     *       milliseconds; they are read by the drivers when they connect, not here;
     *   <li>any other key directly under a connection is an option that a driver reads from the
     *       source. Only its name is kept here.
     * </ul>
     *
     * <p>A missing key and a stored null both read as not set; an empty text is a value.
     *
     * <p>The source must not change during this call. It must not change afterwards either: each
     * {@link ConnectionConfig} reads its options from this same source when a driver connects,
     * and sees what the source holds at that moment.
     *
     * @param source the contracts config source, never {@code null}
     * @return the config, never {@code null}
     * @throws NullPointerException if {@code source} is {@code null}
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if a key is
     *     malformed or a value has the wrong form for its getter; the source's own errors pass
     *     through
     * @throws DatabaseConfigException if the default key is missing or names no connection, a
     *     driver is missing, a port is out of range, or the read group is not valid
     */
    public static DatabaseConfig from(ConfigSource source) {
        Objects.requireNonNull(source, "source");
        String defaultName = source.getString(DEFAULT_KEY).orElseThrow(() ->
                new DatabaseConfigException(
                        "Missing config key [" + DEFAULT_KEY + "]", null, DEFAULT_KEY));
        Map<String, ConnectionConfig> found = new LinkedHashMap<>();
        for (String name : source.keys(CONNECTIONS)) {
            found.put(name, readConnection(source, name));
        }
        if (!found.containsKey(defaultName)) {
            throw new DatabaseConfigException("Default connection [" + defaultName
                    + "] is not configured. Known connections: " + new TreeSet<>(found.keySet()),
                    defaultName, DEFAULT_KEY);
        }
        return new DatabaseConfig(defaultName, found);
    }

    private static ConnectionConfig readConnection(ConfigSource source, String name) {
        String base = CONNECTIONS + "." + name;
        ConnectionConfig.Builder out = ConnectionConfig.builder(name).source(source);
        readCore(out, source, base);
        SortedSet<String> optionNames = new TreeSet<>();
        for (String child : source.keys(base)) {
            if (READ_KEY.equals(child)) {
                readSide(out, source, name, base + "." + READ_KEY);
            } else if (!CORE_KEYS.contains(child)) {
                optionNames.add(child);
            }
        }
        return out.optionNames(optionNames).build();
    }

    private static void readCore(ConnectionConfig.Builder out, ConfigSource source, String base) {
        source.getString(base + ".driver").ifPresent(out::driver);
        source.getString(base + ".url").ifPresent(out::url);
        source.getString(base + ".host").ifPresent(out::host);
        source.getInt(base + ".port").ifPresent(out::port);
        source.getString(base + ".database").ifPresent(out::database);
        source.getString(base + ".username").ifPresent(out::username);
        source.getString(base + ".password").ifPresent(out::password);
        source.getString(base + ".prefix").ifPresent(out::prefix);
        source.getBoolean(base + ".strict_transactions").ifPresent(out::strictTransactions);
        source.getBoolean(base + ".thread_bound_transactions")
                .ifPresent(out::threadBoundTransactions);
    }

    private static void readSide(
            ConnectionConfig.Builder out, ConfigSource source, String name, String key) {
        if (source.get(key).isPresent()) {
            throw new DatabaseConfigException(
                    "Config key [" + key + "] is a group, not a value", name, key);
        }
        for (String child : source.keys(key)) {
            if (!READ_SIDE_KEYS.contains(child)) {
                String full = key + "." + child;
                throw new DatabaseConfigException(
                        "Config key [" + full + "] is not a read-side key", name, full);
            }
        }
        out.read(side -> {
            source.getString(key + ".host").ifPresent(side::host);
            source.getInt(key + ".port").ifPresent(port -> {
                ConnectionConfig.requirePort(name, key + ".port", port);
                side.port(port);
            });
            source.getString(key + ".database").ifPresent(side::database);
            source.getString(key + ".username").ifPresent(side::username);
            source.getString(key + ".password").ifPresent(side::password);
            source.getString(key + ".url").ifPresent(side::url);
        });
    }

    /**
     * Returns the name of the default connection.
     *
     * @return the name of a configured connection, never {@code null}
     */
    public String defaultConnection() {
        return defaultConnection;
    }

    /**
     * Looks up one connection config.
     *
     * @param name the connection name, may be {@code null}
     * @return the config, empty when no connection has that name
     */
    public Optional<ConnectionConfig> connection(String name) {
        return Optional.ofNullable(name == null ? null : connections.get(name));
    }

    /**
     * Returns the configured connection names.
     *
     * @return the names in natural order, unmodifiable, never {@code null}
     */
    public Set<String> names() {
        return Collections.unmodifiableSet(new TreeSet<>(connections.keySet()));
    }

    /**
     * Describes the config by its names only.
     *
     * @return the default name and the connection names, never containing a setting value
     */
    @Override
    public String toString() {
        return "DatabaseConfig{default=" + defaultConnection + ", connections=" + names() + "}";
    }
}
