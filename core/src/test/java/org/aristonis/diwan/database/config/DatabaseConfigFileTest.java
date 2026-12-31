// --- about start ---
// desc: Tests the database config file: its approved tree, its env names and its fresh maps.
// outline: DatabaseConfigFileTest, emptyEnvGivesTheApprovedTree, envNameReachesItsKeyAsText
// --- about end ---
package org.aristonis.diwan.database.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;

import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.contracts.testing.config.ConfigFileContract;
import org.aristonis.diwan.database.fixtures.TestConfigSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DatabaseConfigFileTest {

    @Test
    void passesTheConfigFileContract() {
        new ConfigFileContract(DatabaseConfigFile::new).verifyAll();
    }

    @Test
    void emptyEnvGivesTheApprovedTree() {
        Map<String, Object> sqlite = group(
                "driver", "sqlite",
                "url", null,
                "database", null,
                "prefix", "",
                "foreign_keys", "true",
                "lock_wait", null,
                "busy_timeout", null,
                "transaction_mode", null,
                "timezone", null,
                "strict_transactions", "true",
                "thread_bound_transactions", "true",
                "read", group("url", null, "database", null));
        Map<String, Object> pgsql = group(
                "driver", "pgsql",
                "url", null,
                "host", "127.0.0.1",
                "port", "5432",
                "database", null,
                "username", null,
                "password", null,
                "prefix", "",
                "lock_wait", null,
                "sslmode", null,
                "search_path", null,
                "schema", null,
                "migration_lock", "diwan-migrations",
                "timezone", null,
                "strict_transactions", "true",
                "thread_bound_transactions", "true",
                "read", group(
                        "url", null,
                        "host", null,
                        "port", null,
                        "database", null,
                        "username", null,
                        "password", null));
        Map<String, Object> android = group(
                "driver", "android",
                "prefix", "",
                "lock_wait", null,
                "transaction_mode", null,
                "timezone", null,
                "strict_transactions", "true",
                "thread_bound_transactions", "true");
        Map<String, Object> expected = group(
                "default", "sqlite",
                "connections", group("sqlite", sqlite, "pgsql", pgsql, "android", android));

        Map<String, Object> values = valuesFor(Map.of());

        assertEquals(expected, values);
        // The printed form follows entry order at every level, which map equality ignores.
        assertEquals(expected.toString(), values.toString());
    }

    @ParameterizedTest
    @CsvSource({
        "DB_CONNECTION, pgsql, default",
        "DB_URL, jdbc:sqlite:app.db, connections.sqlite.url",
        "DB_URL, jdbc:postgresql://db/app, connections.pgsql.url",
        "DB_DATABASE, app, connections.sqlite.database",
        "DB_DATABASE, app, connections.pgsql.database",
        "DB_HOST, db.example, connections.pgsql.host",
        "DB_PORT, 6543, connections.pgsql.port",
        "DB_USERNAME, app_user, connections.pgsql.username",
        "DB_PASSWORD, secret, connections.pgsql.password",
        "DB_FOREIGN_KEYS, false, connections.sqlite.foreign_keys",
        "DB_LOCK_WAIT, 7000, connections.sqlite.lock_wait",
        "DB_LOCK_WAIT, 7000, connections.pgsql.lock_wait",
        "DB_LOCK_WAIT, 7000, connections.android.lock_wait",
        "DB_SSLMODE, require, connections.pgsql.sslmode",
        "DB_TIMEZONE, Africa/Cairo, connections.sqlite.timezone",
        "DB_TIMEZONE, Africa/Cairo, connections.pgsql.timezone",
        "DB_TIMEZONE, Africa/Cairo, connections.android.timezone"
    })
    void envNameReachesItsKeyAsText(String name, String text, String path) {
        Map<String, Object> values = valuesFor(Map.of(name, text));

        assertEquals(text, at(values, path));
    }

    @ParameterizedTest
    @CsvSource({"abc", "''"})
    void badPortArrivesAsWrittenWithoutAnError(String text) {
        Map<String, Object> values = valuesFor(Map.of("DB_PORT", text));

        assertEquals(text, at(values, "connections.pgsql.port"));
    }

    @Test
    void passwordSpelledNullStaysText() {
        Map<String, Object> values = valuesFor(Map.of("DB_PASSWORD", "null"));

        assertEquals("null", at(values, "connections.pgsql.password"));
    }

    @Test
    void eachCallGivesANewEqualMapInTheSameOrder() {
        DatabaseConfigFile file = new DatabaseConfigFile();
        TestConfigSource env = new TestConfigSource(Map.of());

        Map<String, Object> first = file.values(env);
        Map<String, Object> second = file.values(env);

        assertEquals(first, second);
        // The printed form follows entry order at every level, which map equality ignores.
        assertEquals(first.toString(), second.toString());
        assertNotSame(first, second);
        assertNotSame(first.get("connections"), second.get("connections"));
    }

    private static Map<String, Object> valuesFor(Map<String, String> env) {
        return new DatabaseConfigFile().values(new TestConfigSource(env));
    }

    private static Map<String, Object> group(Object... keysAndValues) {
        Map<String, Object> group = new LinkedHashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            group.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        return group;
    }

    private static Object at(Map<String, Object> values, String path) {
        Object node = values;
        for (String segment : path.split("\\.")) {
            node = ((Map<?, ?>) node).get(segment);
        }
        return node;
    }
}
