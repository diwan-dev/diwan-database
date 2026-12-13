// --- about start ---
// desc: Tests the read side of a connection config: which values override the base and how.
// --- about end ---
package org.aristonis.diwan.database.manager;

import static org.aristonis.diwan.database.fixtures.TestConfigs.assertNoValue;
import static org.aristonis.diwan.database.fixtures.TestConfigs.connection;
import static org.aristonis.diwan.database.fixtures.TestConfigs.map;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.aristonis.diwan.database.exception.DatabaseConfigException;
import org.junit.jupiter.api.Test;

class ConnectionConfigReadSideTest {

    private static final String PREFIX_KEY = DatabaseConfig.CONNECTIONS + ".main.";

    private static Map<String, String> baseKeys() {
        return map("driver", "pgsql", "host", "w", "port", "5432", "database", "app",
                "username", "u", "password", "p");
    }

    private static ConnectionConfig withRead(String... extra) {
        Map<String, String> keys = new java.util.LinkedHashMap<>(baseKeys());
        keys.putAll(map(extra));
        return connection("main", keys);
    }

    @Test
    void readHoldsOnlyTheValuesTheKeysSet() {
        ConnectionConfig config = withRead("read.host", "r");

        ReadSide side = config.read().orElseThrow();

        assertEquals("r", side.host().orElseThrow());
        assertTrue(side.port().isEmpty());
        assertTrue(side.database().isEmpty());
        assertTrue(side.username().isEmpty());
        assertTrue(side.password().isEmpty());
        assertTrue(side.url().isEmpty());
    }

    @Test
    void readConfigLaysReadValuesOverTheBase() {
        ConnectionConfig config = withRead("prefix", "t_", "k", "v", "read.host", "r");

        ConnectionConfig effective = config.readConfig().orElseThrow();

        assertEquals("r", effective.host().orElseThrow());
        assertEquals(5432, effective.port().getAsInt());
        assertEquals("app", effective.database().orElseThrow());
        assertEquals("u", effective.username().orElseThrow());
        assertEquals("p", effective.password().orElseThrow());
        assertEquals("pgsql", effective.driver());
        assertEquals("t_", effective.prefix());
        assertEquals("v", effective.source().getString(PREFIX_KEY + "k").orElseThrow());
        assertTrue(effective.read().isEmpty());
    }

    @Test
    void readValuesOverrideEveryBaseValueTheyName() {
        ConnectionConfig config = withRead("read.host", "r", "read.port", "5433",
                "read.database", "replica", "read.username", "ro", "read.password", "rp");

        ConnectionConfig effective = config.readConfig().orElseThrow();

        assertEquals("r", effective.host().orElseThrow());
        assertEquals(5433, effective.port().getAsInt());
        assertEquals("replica", effective.database().orElseThrow());
        assertEquals("ro", effective.username().orElseThrow());
        assertEquals("rp", effective.password().orElseThrow());
    }

    @Test
    void readKeysStoredAsNullLeaveReadEmpty() {
        ConnectionConfig config = withRead("read.host", null, "read.port", null);

        assertTrue(config.read().isEmpty());
        assertTrue(config.readConfig().isEmpty());
    }

    @Test
    void configWithoutReadKeysHasNoReadSide() {
        ConnectionConfig config = withRead();

        assertTrue(config.read().isEmpty());
        assertTrue(config.readConfig().isEmpty());
    }

    @Test
    void readHostDropsTheBaseUrl() {
        ConnectionConfig config = withRead("url", "jdbc:postgresql://w/app", "read.host", "r");

        ConnectionConfig effective = config.readConfig().orElseThrow();

        assertTrue(effective.url().isEmpty());
        assertEquals("r", effective.host().orElseThrow());
    }

    @Test
    void readPortDropsTheBaseUrl() {
        ConnectionConfig config = withRead("url", "jdbc:postgresql://w/app", "read.port", "5433");

        assertTrue(config.readConfig().orElseThrow().url().isEmpty());
    }

    @Test
    void readDatabaseDropsTheBaseUrl() {
        ConnectionConfig config = withRead("url", "jdbc:postgresql://w/app", "read.database", "replica");

        assertTrue(config.readConfig().orElseThrow().url().isEmpty());
    }

    @Test
    void readUrlReplacesTheBaseUrl() {
        ConnectionConfig config = withRead("url", "jdbc:postgresql://w/app",
                "read.url", "jdbc:postgresql://r/app");

        assertEquals("jdbc:postgresql://r/app", config.readConfig().orElseThrow().url().orElseThrow());
    }

    @Test
    void readWithOnlyCredentialsInheritsTheBaseUrl() {
        ConnectionConfig config = withRead("url", "jdbc:postgresql://w/app", "read.username", "ro");

        ConnectionConfig effective = config.readConfig().orElseThrow();

        assertEquals("jdbc:postgresql://w/app", effective.url().orElseThrow());
        assertEquals("ro", effective.username().orElseThrow());
    }

    @Test
    void toStringNeverShowsReadSecrets() {
        ConnectionConfig config = withRead("read.password", "s3cret",
                "read.url", "jdbc:postgresql://r/app?password=s3cret");

        assertFalse(config.toString().contains("s3cret"));
        assertFalse(config.read().orElseThrow().toString().contains("s3cret"));
    }

    @Test
    void readPortZeroIsRejected() {
        DatabaseConfigException failure = assertThrows(DatabaseConfigException.class,
                () -> withRead("read.port", "0"));

        assertTrue(failure.key().orElseThrow().endsWith("read.port"));
    }

    @Test
    void readPortAboveRangeIsRejectedWithoutTheValue() {
        DatabaseConfigException failure = assertThrows(DatabaseConfigException.class,
                () -> withRead("read.port", "70000"));

        assertTrue(failure.key().orElseThrow().endsWith("read.port"));
        assertNoValue(failure, "70000");
    }
}
