// --- about start ---
// desc: Tests the config of the read side: which values override the base, when there is none and
//   what a read group may not hold.
// outline: ConnectionConfigReadSideTest
// --- about end ---
package org.aristonis.diwan.database.manager;

import static org.aristonis.diwan.database.fixtures.TestConfigs.connection;
import static org.aristonis.diwan.database.fixtures.TestConfigs.map;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.aristonis.diwan.database.exception.DatabaseConfigException;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ConnectionConfigReadSideTest {

    private static final String PREFIX_KEY = DatabaseConfig.CONNECTIONS + ".main.";

    private static ConnectionConfig withRead(String... extra) {
        Map<String, String> keys = map("driver", "pgsql", "host", "w", "port", "5432",
                "database", "app", "username", "u", "password", "p");
        keys.putAll(map(extra));
        return connection("main", keys);
    }

    private static ConnectionConfig readOf(String... extra) {
        return withRead(extra).readConfig().orElseThrow();
    }

    // The flat test keys cannot hold a list or an empty group, so the map is written by hand.
    private static ConnectionConfig holdingRead(Object read) {
        Map<String, Object> main = new LinkedHashMap<>();
        main.put("driver", "pgsql");
        main.put("read", read);
        return TestConfigs.tree(Map.of("default", "main", "connections", Map.of("main", main)))
                .connection("main").orElseThrow();
    }

    private static void assertRefused(ConnectionConfig config, String key) {
        DatabaseConfigException failure =
                assertThrows(DatabaseConfigException.class, config::readConfig);

        assertEquals(Optional.of("main"), failure.connection());
        assertEquals(Optional.of(PREFIX_KEY + key), failure.key());
    }

    @Test
    void readValuesOverrideEveryBaseValueTheyName() {
        ConnectionConfig view = readOf("read.host", "r", "read.port", "5433",
                "read.database", "replica", "read.username", "ro", "read.password", "rp");

        assertEquals(Optional.of("r"), view.host());
        assertEquals(5433, view.port().getAsInt());
        assertEquals(Optional.of("replica"), view.database());
        assertEquals(Optional.of("ro"), view.username());
        assertEquals(Optional.of("rp"), view.password());
    }

    @Test
    void theReadSideKeepsEverythingItDoesNotSet() {
        ConnectionConfig config = withRead(
                "prefix", "t_", "k", "v", "lock_wait", "250", "read.host", "r");

        ConnectionConfig view = config.readConfig().orElseThrow();

        assertEquals("main", view.name());
        assertEquals("pgsql", view.driver());
        assertEquals(Optional.of("r"), view.host());
        assertEquals(5432, view.port().getAsInt());
        assertEquals(Optional.of("app"), view.database());
        assertEquals(Optional.of("u"), view.username());
        assertEquals(Optional.of("p"), view.password());
        assertEquals(Optional.of("t_"), view.prefix());
        assertEquals(Optional.of("v"), view.option("k", String.class));
        assertEquals(250L, view.lockWaitMillis().getAsLong());
        assertEquals(PREFIX_KEY + "read.host", view.key("host"));
        assertEquals(PREFIX_KEY + "port", view.key("port"));
        assertEquals(PREFIX_KEY + "host", config.key("host"));
        assertTrue(view.readConfig().isEmpty());
        assertEquals(Optional.of("w"), config.host());
    }

    @Test
    void aReadGroupThatSetsNothingIsNoReadSide() {
        List<ConnectionConfig> configs = List.of(
                withRead(),
                withRead("read.host", null, "read.port", null, "read.database", null,
                        "read.username", null, "read.password", null, "read.url", null),
                withRead("read.foo", null),
                holdingRead(List.of()),
                holdingRead(Map.of()),
                holdingRead(Map.of("host", List.of())));

        for (ConnectionConfig config : configs) {
            assertTrue(config.readConfig().isEmpty(), config.toString());
        }
    }

    @Test
    void anUnknownNullKeyBesideAReadValueIsNoError() {
        ConnectionConfig view = readOf("read.foo", null, "read.host", "r");

        assertEquals(Optional.of("r"), view.host());
    }

    @ParameterizedTest
    @CsvSource({"read.host, r", "read.port, 5433", "read.database, replica"})
    void aReadServerOrDatabaseDropsTheBaseUrl(String key, String value) {
        ConnectionConfig view = readOf("url", "jdbc:postgresql://w/app", key, value);

        assertTrue(view.url().isEmpty());
    }

    @Test
    void aReadUrlReplacesTheBaseUrl() {
        ConnectionConfig view = readOf(
                "url", "jdbc:postgresql://w/app", "read.url", "jdbc:postgresql://r/app");

        assertEquals(Optional.of("jdbc:postgresql://r/app"), view.url());
    }

    @Test
    void aReadSideWithOnlyCredentialsKeepsTheBaseUrl() {
        ConnectionConfig view =
                readOf("url", "jdbc:postgresql://w/app", "read.username", "ro");

        assertEquals(Optional.of("jdbc:postgresql://w/app"), view.url());
        assertEquals(Optional.of("ro"), view.username());
    }

    @Test
    void anEmptyReadTextIsAValue() {
        ConnectionConfig view = readOf("read.host", "", "read.password", "");

        assertEquals(Optional.of(""), view.host());
        assertEquals(Optional.of(""), view.password());
    }

    @Test
    void anEmptyReadUrlIsRefusedWhenItIsRead() {
        ConnectionConfig view = readOf("read.url", "");

        DatabaseConfigException failure = assertThrows(DatabaseConfigException.class, view::url);

        assertEquals(Optional.of(PREFIX_KEY + "read.url"), failure.key());
    }

    @ParameterizedTest
    @CsvSource({"read.foo, read.foo", "read.foo.bar, read.foo", "read, read"})
    void anUnknownReadKeyOrAPlainReadValueIsRefused(String stored, String named) {
        assertRefused(withRead(stored, "x"), named);
    }

    @Test
    void aListAsTheReadGroupIsAnUnknownReadKey() {
        assertRefused(holdingRead(List.of("x")), "read.0");
    }

    @Test
    void theTextFormHasNoReadPart() {
        String text = withRead("read.host", "replica.local").toString();

        assertFalse(text.contains("read"), text);
        assertFalse(text.contains("replica.local"), text);
    }
}
