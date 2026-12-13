// --- about start ---
// desc: Test helpers that build database settings from maps and check that errors hide a secret.
// outline: TestConfigs, config, connection, connections, map, assertNoValue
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
import org.aristonis.diwan.database.manager.ConnectionConfig;
import org.aristonis.diwan.database.manager.DatabaseConfig;

/** Static helpers that tests use to build database settings and to check error text. */
public final class TestConfigs {

    private static final String DEFAULT_KEY = "database.default";

    private TestConfigs() {
    }

    /**
     * Builds database settings from flat full keys.
     *
     * @param fullKeys the flat dot keys and their values
     * @return the settings read from a test source over those keys
     */
    public static DatabaseConfig config(Map<String, String> fullKeys) {
        return DatabaseConfig.from(new TestConfigSource(fullKeys));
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
     * @return the settings read from a test source over those keys
     */
    public static DatabaseConfig connections(
            String defaultName, Map<String, Map<String, String>> byName) {
        Map<String, String> full = new HashMap<>();
        full.put(DEFAULT_KEY, defaultName);
        byName.forEach((name, options) -> options.forEach((option, value) ->
                full.put(DatabaseConfig.CONNECTIONS + "." + name + "." + option, value)));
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
