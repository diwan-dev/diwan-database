// --- about start ---
// desc: Tests the typed core keys (ports and the two transaction flags) against odd text:
//   whitespace, line terminators, signs, overflow, look-alike letters and source errors.
// outline: DatabaseConfigTypedKeysTest
// --- about end ---
package org.aristonis.diwan.database.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.aristonis.diwan.contracts.config.ConfigSource;
import org.aristonis.diwan.contracts.config.DiwanContractsConfigException;
import org.aristonis.diwan.contracts.config.exception.DiwanContractsConfigKeyMalformedException;
import org.aristonis.diwan.contracts.error.DiwanContractsErrorCode;
import org.aristonis.diwan.database.exception.DatabaseConfigException;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DatabaseConfigTypedKeysTest {

    private static final String P = DatabaseConfig.CONNECTIONS + ".main.";
    private static final int MIN_CHECKED_LENGTH = 4;

    private static Map<String, String> with(String key, String value) {
        Map<String, String> values = TestConfigs.map(
                "database.default", "main",
                P + "driver", "sqlite");
        values.put(P + key, value);
        return values;
    }

    private static ConnectionConfig main(String key, String value) {
        return TestConfigs.config(with(key, value)).connection("main").orElseThrow();
    }

    private static DiwanContractsConfigException refused(String key, String value) {
        DiwanContractsConfigException failure = assertThrows(DiwanContractsConfigException.class,
                () -> TestConfigs.config(with(key, value)));

        assertEquals(DiwanContractsErrorCode.CONFIG_VALUE_INVALID, failure.errorCode());
        assertEquals(P + key, failure.context().get("key"));
        assertFalse(((Object) failure) instanceof DiwanDatabaseException);
        if (value.length() >= MIN_CHECKED_LENGTH) {
            TestConfigs.assertNoValue(failure, value);
        }
        return failure;
    }

    @ParameterizedTest
    @ValueSource(strings = {"port", "read.port"})
    void aPortKeyRefusesTextThatIsNotASimpleWholeNumber(String key) {
        String[] values = {" 5432s3cr3t", "\t5432s3cr3t", "5432s3cr3t\n", "5432s3cr3t\r\n",
            "+5432", "", "abc", "2147483648", "99999999999999999999", "-2147483649",
            "5432s3cr3t", "s3cr3t-port"};
        for (String value : values) {
            refused(key, value);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"port", "read.port"})
    void aPortKeyRefusesPlainDigitsWithTrailingAndLeadingBlanks(String key) {
        for (String value : new String[] {"5432 ", "\t5432", "5432\n", "5432\r\n"}) {
            refused(key, value);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"strict_transactions", "thread_bound_transactions"})
    void aFlagKeyRefusesTextThatIsNotTrueOrFalse(String key) {
        String[] values = {"falſe", "FALſE", "yes", "1", "0", "on", "",
            " true", "\ttrue", "true\n", "true\r\n", "tr-s3cr3t-ue", "false "};
        for (String value : values) {
            refused(key, value);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"strict_transactions", "thread_bound_transactions"})
    void aFlagKeyAcceptsTrueAndFalseInAnyAsciiCase(String key) {
        for (String value : new String[] {"TRUE", "False", "true", "FALSE"}) {
            ConnectionConfig config = main(key, value);
            boolean expected = value.equalsIgnoreCase("true");
            boolean actual = key.equals("strict_transactions")
                    ? config.strictTransactions() : config.threadBoundTransactions();

            assertEquals(expected, actual, value);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "65535"})
    void acceptsBothPortBoundsOnBothPortKeys(String value) {
        ConnectionConfig config = TestConfigs.config(
                with("port", value)).connection("main").orElseThrow();
        Map<String, String> withRead = with("read.port", value);
        ReadSide side = TestConfigs.config(withRead).connection("main").orElseThrow()
                .read().orElseThrow();

        assertEquals(Integer.parseInt(value), config.port().getAsInt());
        assertEquals(Integer.parseInt(value), side.port().getAsInt());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "65536", "70000"})
    void aPortOutsideTheRangeIsADatabaseErrorNamingTheConnectionAndKey(String value) {
        DatabaseConfigException failure = assertThrows(DatabaseConfigException.class,
                () -> TestConfigs.config(with("port", value)));

        assertEquals("main", failure.connection().get());
        assertEquals("port", failure.key().get());
        if (value.length() >= MIN_CHECKED_LENGTH) {
            TestConfigs.assertNoValue(failure, value);
        }
    }

    @Test
    void aStoredNullAndAMissingPortBothMeanNoPort() {
        Map<String, String> missing = TestConfigs.map(
                "database.default", "main", P + "driver", "sqlite");

        assertFalse(main("port", null).port().isPresent());
        assertFalse(TestConfigs.config(missing).connection("main").get().port().isPresent());
    }

    @Test
    void aStoredNullAndAMissingFlagKeepTheDefaultTrue() {
        ConnectionConfig stored = TestConfigs.config(TestConfigs.map(
                "database.default", "main", P + "driver", "sqlite",
                P + "strict_transactions", null, P + "thread_bound_transactions", null))
                .connection("main").orElseThrow();
        ConnectionConfig missing = TestConfigs.config(TestConfigs.map(
                "database.default", "main", P + "driver", "sqlite"))
                .connection("main").orElseThrow();

        assertTrue(stored.strictTransactions());
        assertTrue(stored.threadBoundTransactions());
        assertTrue(missing.strictTransactions());
        assertTrue(missing.threadBoundTransactions());
    }

    @Test
    void aStoredNullReadPortLeavesNoReadSide() {
        assertFalse(main("read.port", null).read().isPresent());
    }

    @Test
    void aMalformedKeyErrorFromGetPassesThroughUnwrapped() {
        ConfigSource failing = new ConfigSource() {
            @Override
            public ConfigSource snapshot(String prefix) {
                throw new UnsupportedOperationException();
            }

            @Override
            public Optional<String> get(String key) {
                throw new DiwanContractsConfigKeyMalformedException(key);
            }

            @Override
            public Set<String> keys(String prefix) {
                return Collections.emptySet();
            }
        };

        DiwanContractsConfigException failure = assertThrows(DiwanContractsConfigException.class,
                () -> DatabaseConfig.from(failing));

        assertEquals(DiwanContractsErrorCode.CONFIG_KEY_MALFORMED, failure.errorCode());
    }

    @Test
    void aMalformedKeyErrorFromKeysPassesThroughUnwrapped() {
        ConfigSource failing = new ConfigSource() {
            @Override
            public ConfigSource snapshot(String prefix) {
                throw new UnsupportedOperationException();
            }

            @Override
            public Optional<String> get(String key) {
                return "database.default".equals(key) ? Optional.of("main") : Optional.empty();
            }

            @Override
            public Set<String> keys(String prefix) {
                throw new DiwanContractsConfigKeyMalformedException(prefix);
            }
        };

        DiwanContractsConfigException failure = assertThrows(DiwanContractsConfigException.class,
                () -> DatabaseConfig.from(failing));

        assertEquals(DiwanContractsErrorCode.CONFIG_KEY_MALFORMED, failure.errorCode());
    }
}
