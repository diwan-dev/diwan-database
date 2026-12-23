// --- about start ---
// desc: Tests the typed settings (ports, the two transaction flags) when unset, of the wrong form
//   or out of range, and every setting when it holds a list or a group.
// outline: DatabaseConfigTypedKeysTest
// --- about end ---
package org.aristonis.diwan.database.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import org.aristonis.diwan.contracts.config.DiwanContractsConfigException;
import org.aristonis.diwan.contracts.error.DiwanContractsErrorCode;
import org.aristonis.diwan.database.exception.DatabaseConfigException;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DatabaseConfigTypedKeysTest {

    private static final String P = DatabaseConfig.CONNECTIONS + ".main.";
    private static final int MIN_CHECKED_LENGTH = 4;

    private static ConnectionConfig main(String key, String value) {
        Map<String, String> values = TestConfigs.map(
                "database.default", "main", P + "driver", "sqlite");
        values.put(P + key, value);
        return TestConfigs.config(values).connection("main").orElseThrow();
    }

    // The flat test keys cannot hold a list or an empty group, so the map is written by hand.
    private static ConnectionConfig holding(String key, Object value) {
        Map<String, Object> main = new LinkedHashMap<>();
        main.put("driver", "sqlite");
        if (key.startsWith("read.")) {
            main.put("read", Map.of(key.substring("read.".length()), value));
        } else {
            main.put(key, value);
        }
        return TestConfigs.tree(Map.of("default", "main", "connections", Map.of("main", main)))
                .connection("main").orElseThrow();
    }

    // Reads one setting with its getter, a read.* key from the config of the read side.
    private static Object setting(ConnectionConfig config, String key) {
        if (key.startsWith("read.")) {
            return setting(config.readConfig().orElseThrow(), key.substring("read.".length()));
        }
        return switch (key) {
            case "driver" -> config.driver();
            case "url" -> config.url();
            case "host" -> config.host();
            case "port" -> config.port();
            case "database" -> config.database();
            case "username" -> config.username();
            case "password" -> config.password();
            case "prefix" -> config.prefix();
            case "strict_transactions" -> config.strictTransactions();
            case "thread_bound_transactions" -> config.threadBoundTransactions();
            case "lock_wait" -> config.lockWaitMillis();
            case "timezone" -> config.timeZone();
            default -> config.option(key, String.class);
        };
    }

    private static void assertInvalidValue(ConnectionConfig config, String key) {
        DiwanContractsConfigException failure = assertThrows(
                DiwanContractsConfigException.class, () -> setting(config, key));

        assertEquals(DiwanContractsErrorCode.CONFIG_VALUE_INVALID, failure.errorCode());
        assertEquals(P + key, failure.context().get("key"));
    }

    private static void assertRefusedWithoutTheValue(String key, String value) {
        ConnectionConfig config = main(key, value);

        DiwanContractsConfigException failure = assertThrows(
                DiwanContractsConfigException.class, () -> setting(config, key));

        assertEquals(DiwanContractsErrorCode.CONFIG_VALUE_INVALID, failure.errorCode());
        assertEquals(P + key, failure.context().get("key"));
        if (value.length() >= MIN_CHECKED_LENGTH) {
            TestConfigs.assertNoValue(failure, value);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"port", "read.port"})
    void aPortKeyRefusesTextThatIsNotASimpleWholeNumber(String key) {
        String[] values = {" 5432s3cr3t", "5432s3cr3t\n", "5432 ", "\t5432", "5432\r\n", "+5432",
            "", "abc", "55a55", "2147483648", "-2147483649", "99999999999999999999",
            "s3cr3t-port", "\u0665\u0664\u0663\u0663"};
        for (String value : values) {
            assertRefusedWithoutTheValue(key, value);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"strict_transactions", "thread_bound_transactions"})
    void aFlagKeyRefusesTextThatIsNotTrueOrFalse(String key) {
        String[] values = {"falſe", "FALſE", "maybe", "yes", "1", "0", "on", "",
            " true", "\ttrue", "true\n", "true\r\n", "tr-s3cr3t-ue", "false "};
        for (String value : values) {
            assertRefusedWithoutTheValue(key, value);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"strict_transactions", "thread_bound_transactions"})
    void aFlagKeyAcceptsTrueAndFalseInAnyAsciiCase(String key) {
        for (String value : new String[] {"TRUE", "True", "False", "true", "FALSE"}) {
            Object actual = setting(main(key, value), key);

            assertEquals(Optional.of(value.equalsIgnoreCase("true")), actual, value);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "65535"})
    void acceptsBothPortBoundsOnBothPortKeys(String value) {
        OptionalInt expected = OptionalInt.of(Integer.parseInt(value));

        assertEquals(expected, main("port", value).port());
        assertEquals(expected, setting(main("read.port", value), "read.port"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"port", "read.port"})
    void aPortOutsideTheRangeIsADatabaseErrorNamingTheConnectionAndFullKey(String key) {
        for (String value : new String[] {"0", "-1", "65536", "70000"}) {
            ConnectionConfig config = main(key, value);

            DatabaseConfigException failure =
                    assertThrows(DatabaseConfigException.class, () -> setting(config, key));

            assertEquals(Optional.of("main"), failure.connection());
            assertEquals(Optional.of(P + key), failure.key());
            assertTrue(failure.getMessage().contains("[" + P + key + "]"), failure.getMessage());
            if (value.length() >= MIN_CHECKED_LENGTH) {
                TestConfigs.assertNoValue(failure, value);
            }
        }
    }

    @Test
    void aStoredNullMeansNotSet() {
        assertFalse(main("port", null).port().isPresent());
        assertEquals(Optional.empty(), main("prefix", null).prefix());
        assertEquals(Optional.empty(), main("strict_transactions", null).strictTransactions());
        assertEquals(Optional.empty(),
                main("thread_bound_transactions", null).threadBoundTransactions());
    }

    @ParameterizedTest
    @ValueSource(strings = {"driver", "url", "host", "port", "database", "username", "password",
        "prefix", "strict_transactions", "thread_bound_transactions", "lock_wait", "timezone",
        "sslmode", "read.url", "read.host", "read.port", "read.database", "read.username",
        "read.password"})
    void aKeyHoldingAListOrAGroupIsAnInvalidValueNamingTheKey(String key) {
        assertInvalidValue(holding(key, List.of("1")), key);
        assertInvalidValue(holding(key, Map.of("x", "1")), key);
    }

    @Test
    void anEmptyListOrGroupMeansNotSet() {
        for (Object empty : new Object[] {List.of(), Map.of()}) {
            assertEquals(OptionalInt.empty(), holding("port", empty).port());
            assertEquals(Optional.empty(), holding("password", empty).password());
            assertEquals(Optional.empty(), holding("timezone", empty).timeZone());
            assertEquals(OptionalLong.empty(), holding("lock_wait", empty).lockWaitMillis());
            assertEquals(Optional.empty(), holding("sslmode", empty).option("sslmode", int.class));
        }
    }
}
