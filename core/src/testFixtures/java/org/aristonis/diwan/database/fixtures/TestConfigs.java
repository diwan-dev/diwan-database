// --- about start ---
// desc: Test helpers that build database settings from maps and check that errors hide a secret.
// outline: TestConfigs, config, tree, connection, connections, map, assertNoValue
// --- about end ---
package org.aristonis.diwan.database.fixtures;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.aristonis.diwan.contracts.config.ConfigFile;
import org.aristonis.diwan.contracts.config.ConfigSource;
import org.aristonis.diwan.database.manager.ConnectionConfig;
import org.aristonis.diwan.database.manager.DatabaseConfig;

/** Static helpers that tests use to build database settings and to check error text. */
public final class TestConfigs {

    private static final String FILE_KEY = "database";
    private static final String FILE_PREFIX = FILE_KEY + ".";
    private static final String DEFAULT_KEY = "database.default";
    private static final String CONNECTIONS = "database.connections";

    private TestConfigs() {
    }

    /**
     * Builds database settings from flat full keys.
     *
     * @param fullKeys the flat dot keys under {@code database} and their values; a null value is
     *     kept
     * @return the settings read from a config file that holds those keys as a nested map
     * @throws IllegalArgumentException if a key is not under {@code database}, or one key holds
     *     both a value and children
     */
    public static DatabaseConfig config(Map<String, String> fullKeys) {
        return tree(nest(fullKeys));
    }

    /**
     * Builds database settings from a nested map, for values that flat keys cannot hold.
     *
     * @param values the map the config file returns, which may hold lists and groups
     * @return the settings read from a config file that returns that map
     */
    public static DatabaseConfig tree(Map<String, Object> values) {
        ConfigFile file = new ConfigFile() {
            @Override
            public String key() {
                return FILE_KEY;
            }

            @Override
            public Map<String, Object> values(ConfigSource env) {
                return values;
            }
        };
        return DatabaseConfig.from(
                file, new TestConfigSource(Collections.<String, String>emptyMap()));
    }

    /**
     * Builds one named connection from option keys that are relative to that connection.
     *
     * @param name the connection name, also made the default connection
     * @param keys the option keys under the connection and their values; a null value is kept
     * @return the settings of that connection
     */
    public static ConnectionConfig connection(String name, Map<String, String> keys) {
        return connections(name, Map.of(name, keys)).connection(name).orElseThrow();
    }

    /**
     * Builds settings with several named connections.
     *
     * @param defaultName the name of the default connection
     * @param byName the option keys and values of each connection, by connection name
     * @return the settings read from a config file that holds those keys
     */
    public static DatabaseConfig connections(
            String defaultName, Map<String, Map<String, String>> byName) {
        Map<String, String> full = new HashMap<>();
        full.put(DEFAULT_KEY, defaultName);
        byName.forEach((name, options) -> options.forEach((option, value) ->
                full.put(CONNECTIONS + "." + name + "." + option, value)));
        return config(full);
    }

    /**
     * Builds a map from alternating keys and values, in the given order.
     *
     * @param keyValuePairs the keys and values, key first; a value may be null
     * @return the map of those pairs
     * @throws IllegalArgumentException if the count of arguments is odd
     */
    public static Map<String, String> map(String... keyValuePairs) {
        if (keyValuePairs.length % 2 != 0) {
            throw new IllegalArgumentException("map needs key and value pairs");
        }
        Map<String, String> result = new LinkedHashMap<>();
        for (int i = 0; i < keyValuePairs.length; i += 2) {
            result.put(keyValuePairs[i], keyValuePairs[i + 1]);
        }
        return result;
    }

    /**
     * Fails when a secret appears anywhere in an error.
     *
     * <p>It looks at the message and text of the error, of every cause and suppressed error, and
     * at the printed stack trace.
     *
     * @param error the error to inspect
     * @param secret the text that must not appear
     * @throws AssertionError if the secret appears in any of those texts
     */
    public static void assertNoValue(Throwable error, String secret) {
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        check(error, secret, seen);
        StringWriter trace = new StringWriter();
        error.printStackTrace(new PrintWriter(trace));
        if (trace.toString().contains(secret)) {
            throw new AssertionError("the stack trace holds the secret value");
        }
    }

    private static Map<String, Object> nest(Map<String, String> fullKeys) {
        Map<String, Object> root = new LinkedHashMap<>();
        fullKeys.forEach((key, value) -> put(root, key, value));
        return root;
    }

    @SuppressWarnings("unchecked")
    private static void put(Map<String, Object> root, String key, String value) {
        if (!key.startsWith(FILE_PREFIX)) {
            throw new IllegalArgumentException("key [" + key + "] is not under " + FILE_KEY);
        }
        String[] parts = key.substring(FILE_PREFIX.length()).split("\\.", -1);
        Map<String, Object> node = root;
        for (int i = 0; i < parts.length - 1; i++) {
            Object child = node.get(parts[i]);
            if (child == null) {
                child = new LinkedHashMap<String, Object>();
                node.put(parts[i], child);
            } else if (!(child instanceof Map)) {
                throw clash(key);
            }
            node = (Map<String, Object>) child;
        }
        String leaf = parts[parts.length - 1];
        if (!(node.get(leaf) instanceof Map)) {
            node.put(leaf, value);
        } else if (value != null) {
            throw clash(key);
        }
    }

    private static IllegalArgumentException clash(String key) {
        return new IllegalArgumentException(
                "a key on the path of [" + key + "] holds both a value and children");
    }

    private static void check(Throwable error, String secret, Set<Throwable> seen) {
        if (error == null || !seen.add(error)) {
            return;
        }
        String message = error.getMessage();
        if (message != null && message.contains(secret)) {
            throw new AssertionError("an error message holds the secret value");
        }
        if (error.toString().contains(secret)) {
            throw new AssertionError("an error text holds the secret value");
        }
        check(error.getCause(), secret, seen);
        for (Throwable suppressed : error.getSuppressed()) {
            check(suppressed, secret, seen);
        }
    }
}
