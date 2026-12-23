// --- about start ---
// desc: Holds the named connections and the name of the default one, read from a config file or
//   from the application's config, and hands out the config of each.
// outline: from, defaultConnection, connection, names, toString
// --- about end ---
package org.aristonis.diwan.database.manager;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.aristonis.diwan.contracts.config.ConfigFile;
import org.aristonis.diwan.contracts.config.ConfigSource;
import org.aristonis.diwan.contracts.config.ConfigValues;
import org.aristonis.diwan.contracts.config.exception.DiwanContractsConfigValueInvalidException;
import org.aristonis.diwan.database.exception.DatabaseConfigException;

/**
 * The set of named connection configs and the name of the default one.
 *
 * <p>There are two ways to build it. With this library alone,
 * {@link #from(ConfigFile, ConfigSource)} reads the config file; the keys are listed on that
 * method. When the application already holds its whole config in one repository,
 * {@link #from(ConfigSource)} reads the {@code database} part of it. Both keep a fixed copy, so a
 * later change is not seen. A {@link ConnectionConfig} checks each value when it is read, so a
 * wrong value in a connection nobody uses does not fail.
 *
 * <p>Instances are safe to share between threads.
 */
public final class DatabaseConfig {

    private static final String FILE_KEY = "database";
    private static final String DEFAULT_KEY = "database.default";
    /** The key prefix under which every named connection is stored. */
    static final String CONNECTIONS = "database.connections";

    private final String defaultConnection;
    private final ConfigSource source;
    private final Set<String> names;

    private DatabaseConfig(String defaultConnection, ConfigSource source, Set<String> names) {
        this.defaultConnection = defaultConnection;
        this.source = source;
        this.names = Collections.unmodifiableSet(names);
    }

    /**
     * Reads the config from a config file.
     *
     * <p>{@link ConfigFile#values(ConfigSource)} is called once and its map is copied. Values are
     * used exactly as written: nothing is trimmed, no {@code ${NAME}} reference is resolved and
     * no case is folded. A missing key and a {@code null} value both mean not set, and no default
     * is added here. An empty text is a value.
     *
     * <p>Checked by this call: the form of every key and value type in the map, and
     * {@code database.default}, the default connection name, which is required and must name a
     * connection. A connection is every entry of {@code database.connections} that is not
     * {@code null} or empty.
     *
     * <p>The settings of a connection, all under {@code database.connections.<name>}, are checked
     * when they are read, by a getter of {@link ConnectionConfig} or by a driver:
     *
     * <ul>
     *   <li>{@code driver}: required, text, not blank;
     *   <li>{@code url}: text, not empty;
     *   <li>{@code host}, {@code database}, {@code username}, {@code password},
     *       {@code prefix}: text;
     *   <li>{@code port}: whole number from 1 to 65535;
     *   <li>{@code strict_transactions} and {@code thread_bound_transactions}: {@code true} or
     *       {@code false};
     *   <li>{@code read}: a group that allows only {@code host}, {@code database},
     *       {@code username}, {@code password} as text, {@code url} as text that is not empty,
     *       and {@code port} from 1 to 65535;
     *   <li>any other key is an option that a driver reads with
     *       {@link ConnectionConfig#option(String, Class)}.
     * </ul>
     *
     * <p>A list or group that is not empty is refused under every setting.
     *
     * @param file the config file, whose key is {@code database}, never {@code null}
     * @param env the source the file reads its environment names from, never {@code null}
     * @return the config, never {@code null}
     * @throws NullPointerException if an argument or the map of the file is {@code null}
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if
     *     {@code database.default} is not set or is a group or a list, or the map holds a key or
     *     a value type that a config may not hold; the errors of {@code env} pass through
     * @throws DatabaseConfigException if the key of the file is not {@code database}, or the
     *     default names no connection
     */
    public static DatabaseConfig from(ConfigFile file, ConfigSource env) {
        Objects.requireNonNull(file, "file");
        Objects.requireNonNull(env, "env");
        if (!FILE_KEY.equals(file.key())) {
            throw new DatabaseConfigException(
                    "The config file must have the key [" + FILE_KEY + "]", null, FILE_KEY);
        }
        Map<String, Object> values = Objects.requireNonNull(file.values(env), "values");
        Map<String, Object> copy =
                ConfigValues.copyTree(Collections.singletonMap(FILE_KEY, values));
        return from(new TreeConfigSource(copy, ""));
    }

    /**
     * Reads the config from the application's config, which holds the values of a config file such
     * as {@code DatabaseConfigFile} under {@code database}.
     *
     * <p>The keys, the checks and their moment are those of {@link #from(ConfigFile,
     * ConfigSource)}. The values are fixed by {@link ConfigSource#snapshot(String)} on this call.
     * Do not pass the source of the environment names here: it has no {@code database.default}.
     *
     * @param config the application's config, never {@code null}
     * @return the config, never {@code null}
     * @throws NullPointerException if {@code config} is {@code null}
     * @throws org.aristonis.diwan.contracts.config.DiwanContractsConfigException if
     *     {@code database.default} is not set or is a group or a list
     * @throws DatabaseConfigException if the default names no connection
     */
    public static DatabaseConfig from(ConfigSource config) {
        ConfigSource source = Objects.requireNonNull(config, "config").snapshot("");
        // The source reads a group or list as not set, which would report it as missing.
        if (!source.keys(DEFAULT_KEY).isEmpty()) {
            throw new DiwanContractsConfigValueInvalidException(DEFAULT_KEY, String.class);
        }
        String defaultName = source.require(DEFAULT_KEY);
        Set<String> names = configuredNames(source);
        if (!names.contains(defaultName)) {
            throw new DatabaseConfigException("Default connection [" + defaultName
                    + "] is not configured. Known connections: " + names,
                    defaultName, DEFAULT_KEY);
        }
        return new DatabaseConfig(defaultName, source, names);
    }

    // A source may still list a name whose value is null.
    private static Set<String> configuredNames(ConfigSource source) {
        Set<String> found = new TreeSet<>();
        for (String name : source.keys(CONNECTIONS)) {
            String key = CONNECTIONS + "." + name;
            if (source.get(key).isPresent() || !source.keys(key).isEmpty()) {
                found.add(name);
            }
        }
        return found;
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
     * Looks up one connection config. No value of the connection is read or checked by this call.
     *
     * @param name the connection name, may be {@code null}
     * @return a new config on every call, empty when no connection has that name
     * @throws DatabaseConfigException if the connection is configured under a blank name
     */
    public Optional<ConnectionConfig> connection(String name) {
        if (name == null || !names.contains(name)) {
            return Optional.empty();
        }
        return Optional.of(new ConnectionConfig(name, source));
    }

    /**
     * Returns the configured connection names, without checking any connection.
     *
     * <p>A later version of the shipped config file may add names, so ask for the connections
     * the application uses by name and do not loop over all of them.
     *
     * @return the names in natural order, unmodifiable, never {@code null}
     */
    public Set<String> names() {
        return names;
    }

    /**
     * Describes the config by its names only.
     *
     * @return the default name and the connection names, never containing a setting value
     */
    @Override
    public String toString() {
        return "DatabaseConfig{default=" + defaultConnection + ", connections=" + names + "}";
    }
}
