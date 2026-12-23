// --- about start ---
// desc: Tests what reading a database config file does at once: the file and default checks,
//   the one-time copy of its values and the refusal of keys a config may not hold.
// outline: DatabaseConfigFromTest, SwitchableSource
// --- about end ---
package org.aristonis.diwan.database.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.aristonis.diwan.contracts.config.ConfigFile;
import org.aristonis.diwan.contracts.config.ConfigSource;
import org.aristonis.diwan.contracts.config.DiwanContractsConfigException;
import org.aristonis.diwan.contracts.config.exception.DiwanContractsConfigKeyMalformedException;
import org.aristonis.diwan.contracts.error.DiwanContractsErrorCode;
import org.aristonis.diwan.database.config.DatabaseConfigFile;
import org.aristonis.diwan.database.exception.DatabaseConfigException;
import org.aristonis.diwan.database.fixtures.TestConfigSource;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DatabaseConfigFromTest {

    private static final String P = DatabaseConfig.CONNECTIONS + ".";

    private static ConfigSource env(String... pairs) {
        return new TestConfigSource(TestConfigs.map(pairs));
    }

    private static ConfigFile file(String key, Map<String, Object> values) {
        return new ConfigFile() {
            @Override
            public String key() {
                return key;
            }

            @Override
            public Map<String, Object> values(ConfigSource source) {
                return values;
            }
        };
    }

    private static Map<String, Object> group(Object... pairs) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            result.put((String) pairs[i], pairs[i + 1]);
        }
        return result;
    }

    private static DiwanContractsConfigException withUnused(Map<String, Object> unused) {
        Map<String, Object> connections =
                group("main", group("driver", "sqlite"), "unused", unused);
        Map<String, Object> values = group("default", "main", "connections", connections);

        return assertThrows(DiwanContractsConfigException.class, () -> TestConfigs.tree(values));
    }

    private static DatabaseConfigException databaseFailure(Map<String, String> values) {
        return assertThrows(DatabaseConfigException.class, () -> TestConfigs.config(values));
    }

    @Test
    void rejectsANullFileEnvironmentOrValues() {
        ConfigFile file = new DatabaseConfigFile();

        assertThrows(NullPointerException.class, () -> DatabaseConfig.from(null, env()));
        assertThrows(NullPointerException.class, () -> DatabaseConfig.from(file, null));
        assertThrows(NullPointerException.class, () -> DatabaseConfig.from(null));
        assertThrows(NullPointerException.class,
                () -> DatabaseConfig.from(file("database", null), env()));
    }

    @Test
    void readsTheApplicationsConfigAsItIsOnTheCall() {
        ConfigSource[] held = {env(
                "database.default", "main", P + "main.driver", "pgsql", P + "main.port", "5433",
                P + "broken.port", "abc", P + "gone", null, "mail.host", "h")};
        ConfigSource live = new ConfigSource() {
            @Override
            public Optional<String> get(String key) {
                return held[0].get(key);
            }

            @Override
            public Set<String> keys(String prefix) {
                return held[0].keys(prefix);
            }

            @Override
            public ConfigSource snapshot(String prefix) {
                return held[0].snapshot(prefix);
            }
        };

        DatabaseConfig config = DatabaseConfig.from(live);
        held[0] = env();

        assertEquals("main", config.defaultConnection());
        assertEquals("[broken, main]", config.names().toString());
        assertEquals(5433, config.connection("main").orElseThrow().port().getAsInt());
    }

    @Test
    void theEnvironmentPassedAsTheApplicationsConfigIsRefused() {
        DiwanContractsConfigException failure = assertThrows(DiwanContractsConfigException.class,
                () -> DatabaseConfig.from(env("DB_CONNECTION", "sqlite")));

        assertEquals(DiwanContractsErrorCode.CONFIG_KEY_MISSING, failure.errorCode());
        assertEquals("database.default", failure.context().get("key"));
    }

    @Test
    void rejectsAFileWithAnotherTopKey() {
        ConfigFile file = file("cache", group("default", "main"));

        DatabaseConfigException failure = assertThrows(DatabaseConfigException.class,
                () -> DatabaseConfig.from(file, env()));

        assertEquals(Optional.of("database"), failure.key());
        assertEquals(Optional.empty(), failure.connection());
    }

    @Test
    void aMissingOrNullDefaultIsAMissingKey() {
        Map<String, String> missing = TestConfigs.map(P + "main.driver", "sqlite");
        Map<String, String> stored =
                TestConfigs.map("database.default", null, P + "main.driver", "sqlite");

        for (Map<String, String> values : Arrays.asList(missing, stored)) {
            DiwanContractsConfigException failure = assertThrows(
                    DiwanContractsConfigException.class, () -> TestConfigs.config(values));

            assertEquals(DiwanContractsErrorCode.CONFIG_KEY_MISSING, failure.errorCode());
            assertEquals("database.default", failure.context().get("key"));
        }
    }

    @Test
    void aDefaultHoldingAGroupOrAListIsAnInvalidValueNamingTheKey() {
        Object[] values = {group("x", "main"), Collections.singletonList("main")};
        for (Object value : values) {
            Map<String, Object> tree = group(
                    "default", value, "connections", group("main", group("driver", "sqlite")));

            DiwanContractsConfigException failure = assertThrows(
                    DiwanContractsConfigException.class, () -> TestConfigs.tree(tree));

            assertEquals(DiwanContractsErrorCode.CONFIG_VALUE_INVALID, failure.errorCode());
            assertEquals("database.default", failure.context().get("key"));
        }
    }

    @Test
    void failsWhenTheDefaultNamesNoConnectionAndListsKnownNamesSorted() {
        Map<String, String> values = TestConfigs.map(
                "database.default", "nope",
                P + "z.driver", "sqlite", P + "a.driver", "sqlite", P + "m.driver", "sqlite");

        DatabaseConfigException failure = databaseFailure(values);

        assertTrue(failure.getMessage().contains("nope"));
        assertTrue(failure.getMessage().contains("[a, m, z]"), failure.getMessage());
        assertEquals(Optional.of("database.default"), failure.key());
    }

    @ParameterizedTest
    @ValueSource(strings = {"main\n", " main", "main ", "\tmain", "", "${HOME}"})
    void aDefaultThatIsNotExactlyAConnectionNameIsUnknown(String value) {
        Map<String, String> values =
                TestConfigs.map("database.default", value, P + "main.driver", "sqlite");

        DatabaseConfigException failure = databaseFailure(values);

        assertEquals(Optional.of("database.default"), failure.key());
    }

    @Test
    void aDefaultThatNamesANullConnectionIsUnknownAndNoneIsKnown() {
        DatabaseConfigException failure = databaseFailure(
                TestConfigs.map("database.default", "main", P + "main", null));

        assertTrue(failure.getMessage().contains("Known connections: []"));
    }

    @Test
    void aNullConnectionDoesNotExist() {
        DatabaseConfig config = TestConfigs.config(TestConfigs.map(
                "database.default", "main", P + "main.driver", "sqlite", P + "gone", null));

        assertEquals("[main]", config.names().toString());
        assertFalse(config.connection("gone").isPresent());
    }

    @Test
    void asksTheFileForItsValuesOnce() {
        AtomicInteger calls = new AtomicInteger();
        ConfigFile inner = new DatabaseConfigFile();
        ConfigFile counting = new ConfigFile() {
            @Override
            public String key() {
                return inner.key();
            }

            @Override
            public Map<String, Object> values(ConfigSource source) {
                calls.incrementAndGet();
                return inner.values(source);
            }
        };

        DatabaseConfig config = DatabaseConfig.from(counting, env());
        config.connection("pgsql").orElseThrow().host();

        assertEquals(1, calls.get());
    }

    @Test
    void aMapTheFileKeepsAndChangesLaterIsNotSeen() {
        Map<String, Object> main = group("driver", "sqlite", "database", "first");
        Map<String, Object> connections = group("main", main);
        Map<String, Object> values = group("default", "main", "connections", connections);
        DatabaseConfig config = TestConfigs.tree(values);
        ConnectionConfig built = config.connection("main").orElseThrow();

        main.put("database", "second");
        main.put("lock_wait", "900");
        connections.put("late", group("driver", "sqlite"));
        values.put("default", "late");

        assertEquals(Optional.of("first"), built.database());
        assertFalse(built.lockWaitMillis().isPresent());
        assertEquals("[main]", config.names().toString());
        assertEquals("main", config.defaultConnection());
    }

    @Test
    void aLaterChangeOfTheEnvironmentIsNotSeen() {
        SwitchableSource source = new SwitchableSource(env(
                "DB_CONNECTION", "pgsql", "DB_HOST", "first", "DB_LOCK_WAIT", "250"));
        DatabaseConfig config = DatabaseConfig.from(new DatabaseConfigFile(), source);

        source.current = env("DB_HOST", "second", "DB_PORT", "abc", "DB_LOCK_WAIT", "900");

        ConnectionConfig built = config.connection("pgsql").orElseThrow();
        assertEquals(Optional.of("first"), built.host());
        assertEquals(5432, built.port().getAsInt());
        assertEquals(250L, built.lockWaitMillis().getAsLong());
        assertEquals("pgsql", config.defaultConnection());
    }

    @Test
    void anErrorOfTheEnvironmentIsNotWrapped() {
        DiwanContractsConfigException thrown =
                new DiwanContractsConfigKeyMalformedException("DB_URL");
        SwitchableSource failing = new SwitchableSource(env()) {
            @Override
            public Optional<String> get(String key) {
                throw thrown;
            }
        };

        DiwanContractsConfigException failure = assertThrows(DiwanContractsConfigException.class,
                () -> DatabaseConfig.from(new DatabaseConfigFile(), failing));

        assertSame(thrown, failure);
    }

    @ParameterizedTest
    @ValueSource(strings = {"a.b", ""})
    void aDottedOrEmptyKeyInAnUnusedConnectionFailsAtOnceNamingTheFullKey(String key) {
        DiwanContractsConfigException failure = withUnused(group("driver", "sqlite", key, "1"));

        assertEquals(DiwanContractsErrorCode.CONFIG_KEY_MALFORMED, failure.errorCode());
        assertEquals(P + "unused." + key, failure.context().get("key"));
    }

    // The contracts depth error carries the limit and the depth, and no key.
    @Test
    void aMapThatHoldsItselfInAnUnusedConnectionFailsAtOnceAsTooDeep() {
        Map<String, Object> self = new HashMap<>(Collections.singletonMap("driver", "sqlite"));
        self.put("again", self);

        DiwanContractsConfigException failure = withUnused(self);

        assertEquals(DiwanContractsErrorCode.CONFIG_KEY_TOO_DEEP, failure.errorCode());
        assertEquals(ConfigSource.DEFAULT_MAX_KEY_DEPTH,
                ((Number) failure.context().get("limit")).intValue());
    }

    /** A source whose content can be replaced after it was handed over. */
    private static class SwitchableSource implements ConfigSource {

        private volatile ConfigSource current;

        SwitchableSource(ConfigSource current) {
            this.current = current;
        }

        @Override
        public ConfigSource snapshot(String prefix) {
            return current.snapshot(prefix);
        }

        @Override
        public Optional<String> get(String key) {
            return current.get(key);
        }

        @Override
        public Set<String> keys(String prefix) {
            return current.keys(prefix);
        }
    }
}
