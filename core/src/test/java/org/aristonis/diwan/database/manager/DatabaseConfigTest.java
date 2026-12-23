// --- about start ---
// desc: Tests reading a database config from a contracts config source: typed core keys,
//   defaults, option names, the read group, ordering, literal text and source errors.
// outline: DatabaseConfigTest, SwitchableSource
// --- about end ---
package org.aristonis.diwan.database.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.aristonis.diwan.contracts.config.ConfigSource;
import org.aristonis.diwan.contracts.config.DiwanContractsConfigException;
import org.aristonis.diwan.contracts.config.exception.DiwanContractsConfigKeyMalformedException;
import org.aristonis.diwan.contracts.error.DiwanContractsErrorCode;
import org.aristonis.diwan.database.exception.DatabaseConfigException;
import org.aristonis.diwan.database.fixtures.TestConfigSource;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DatabaseConfigTest {

    private static final String P = DatabaseConfig.CONNECTIONS + ".";

    private static Map<String, String> base() {
        return TestConfigs.map(
                "database.default", "main",
                P + "main.driver", "pgsql",
                P + "main.host", "db.local",
                P + "main.port", "5433",
                P + "main.database", "app",
                P + "main.username", "app_user",
                P + "main.password", "s3cret",
                P + "main.prefix", "x_",
                P + "main.strict_transactions", "false",
                P + "main.sslmode", "require",
                P + "cache.driver", "sqlite",
                P + "cache.database", ":memory:");
    }

    private static Map<String, String> with(String... pairs) {
        Map<String, String> values = base();
        values.putAll(TestConfigs.map(pairs));
        return values;
    }

    private static DatabaseConfigException databaseFailure(Map<String, String> values) {
        return assertThrows(DatabaseConfigException.class, () -> TestConfigs.config(values));
    }

    private static DiwanContractsConfigException contractsFailure(Map<String, String> values) {
        return assertThrows(DiwanContractsConfigException.class, () -> TestConfigs.config(values));
    }

    private static ConnectionConfig main(Map<String, String> values) {
        return TestConfigs.config(values).connection("main").orElseThrow(AssertionError::new);
    }

    @Test
    void readsTypedCoreKeysAndKeepsOnlyOptionNames() {
        DatabaseConfig config = TestConfigs.config(base());

        ConnectionConfig main = config.connection("main").orElseThrow(AssertionError::new);

        assertEquals("main", config.defaultConnection());
        assertEquals("pgsql", main.driver());
        assertEquals("db.local", main.host().get());
        assertEquals(5433, main.port().getAsInt());
        assertEquals("app", main.database().get());
        assertEquals("app_user", main.username().get());
        assertEquals("s3cret", main.password().get());
        assertEquals("x_", main.prefix());
        assertFalse(main.strictTransactions());
        assertTrue(main.toString().contains("options=[sslmode]"), main.toString());
        assertFalse(main.toString().contains("require"));
        assertEquals("[cache, main]", config.names().toString());
    }

    @Test
    void appliesDefaultsWhenOptionalKeysAreAbsent() {
        ConnectionConfig cache = TestConfigs.config(base()).connection("cache").get();

        assertEquals("", cache.prefix());
        assertTrue(cache.strictTransactions());
        assertTrue(cache.threadBoundTransactions());
        assertFalse(cache.port().isPresent());
        assertFalse(cache.password().isPresent());
        assertTrue(cache.toString().contains("options=[]"), cache.toString());
    }

    @Test
    void rejectsANullSource() {
        assertThrows(NullPointerException.class, () -> DatabaseConfig.from(null));
    }

    @Test
    void failsWhenTheDefaultKeyIsMissingOrStoredNull() {
        Map<String, String> missing = base();
        missing.remove("database.default");
        Map<String, String> stored = with("database.default", null);

        for (Map<String, String> values : java.util.Arrays.asList(missing, stored)) {
            DatabaseConfigException failure = databaseFailure(values);

            assertEquals("database.default", failure.key().get());
            assertFalse(failure.connection().isPresent());
            assertTrue(failure.getMessage().contains("database.default"));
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
        assertEquals("database.default", failure.key().get());
    }

    @ParameterizedTest
    @ValueSource(strings = {"main\n", " main", "main ", "\tmain", "", "${HOME}"})
    void aDefaultThatIsNotExactlyAConnectionNameIsUnknown(String value) {
        DatabaseConfigException failure = databaseFailure(with("database.default", value));

        assertEquals("database.default", failure.key().get());
        assertTrue(failure.getMessage().contains("Known connections"));
    }

    @Test
    void failsWhenNoConnectionIsConfigured() {
        DatabaseConfigException failure =
                databaseFailure(TestConfigs.map("database.default", "main"));

        assertTrue(failure.getMessage().contains("Known connections: []"));
    }

    @Test
    void namesTheConnectionAndKeyWhenTheDriverIsMissing() {
        Map<String, String> values = base();
        values.remove(P + "cache.driver");

        DatabaseConfigException failure = databaseFailure(values);

        assertEquals("cache", failure.connection().get());
        assertEquals("driver", failure.key().get());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "\n", " ", "\r\n"})
    void refusesAnEmptyOrBlankDriver(String driver) {
        DatabaseConfigException failure = databaseFailure(with(P + "main.driver", driver));

        assertEquals("main", failure.connection().get());
        assertEquals("driver", failure.key().get());
    }

    @Test
    void refusesADriverThatIsStoredNull() {
        DatabaseConfigException failure = databaseFailure(with(P + "main.driver", null));

        assertEquals("driver", failure.key().get());
    }

    @Test
    void keepsStringValuesExactlyAsWrittenWithoutTrimming() {
        ConnectionConfig main = main(with(
                P + "main.host", " db.local\n", P + "main.prefix", "\tx_ ",
                P + "main.database", ""));

        assertEquals(" db.local\n", main.host().get());
        assertEquals("\tx_ ", main.prefix());
        assertEquals("", main.database().get());
    }

    @Test
    void leavesReferenceTextLiteral() {
        ConnectionConfig main = main(with(P + "main.password", "${HOME}"));

        assertEquals("${HOME}", main.password().get());
        assertEquals("${HOME}", main.source().getString(P + "main.password").get());
    }

    @Test
    void aStoredNullPortMeansNoPort() {
        assertFalse(main(with(P + "main.port", null)).port().isPresent());
    }

    @Test
    void aMissingPortMeansNoPort() {
        Map<String, String> values = base();
        values.remove(P + "main.port");

        assertFalse(main(values).port().isPresent());
    }

    @Test
    void anEmptyPortIsAContractsErrorNamingTheKey() {
        DiwanContractsConfigException failure = contractsFailure(with(P + "main.port", ""));

        assertEquals(P + "main.port", failure.context().get("key"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"\u0665\u0664\u0663\u0663", "55a55", "+5432", " 5432", "5432\n",
        "99999999999999999999"})
    void aPortThatIsNotASimpleWholeNumberIsAContractsErrorWithoutTheValue(String value) {
        DiwanContractsConfigException failure = contractsFailure(with(P + "main.port", value));

        assertEquals(P + "main.port", failure.context().get("key"));
        TestConfigs.assertNoValue(failure, value);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "65536", "-1"})
    void aPortOutOfRangeIsADatabaseErrorNamingTheConnection(String value) {
        DatabaseConfigException failure = databaseFailure(with(P + "main.port", value));

        assertEquals("main", failure.connection().get());
        assertEquals("port", failure.key().get());
        if (value.length() > 3) {
            // a short value also occurs in stack-trace line numbers
            TestConfigs.assertNoValue(failure, value);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "65535"})
    void acceptsBothPortBounds(String value) {
        ConnectionConfig main = main(with(P + "main.port", value));

        assertEquals(Integer.parseInt(value), main.port().getAsInt());
    }

    @ParameterizedTest
    @ValueSource(strings = {"maybe", "yes", "1", "on", "", "true\n", " true", "fal\u017fe",
        "FAL\u017fE"})
    void aBooleanKeyThatIsNotTrueOrFalseIsAContractsError(String value) {
        for (String key : new String[] {"strict_transactions", "thread_bound_transactions"}) {
            DiwanContractsConfigException failure =
                    contractsFailure(with(P + "main." + key, value));

            assertEquals(P + "main." + key, failure.context().get("key"));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"true", "TRUE", "True"})
    void readsTrueInAnyAsciiCase(String value) {
        ConnectionConfig main = main(with(
                P + "main.strict_transactions", value,
                P + "main.thread_bound_transactions", value));

        assertTrue(main.strictTransactions());
        assertTrue(main.threadBoundTransactions());
    }

    @Test
    void aStoredNullBooleanKeepsTheDefault() {
        ConnectionConfig main = main(with(
                P + "main.strict_transactions", null, P + "main.thread_bound_transactions", null));

        assertTrue(main.strictTransactions());
        assertTrue(main.threadBoundTransactions());
    }

    @Test
    void readsTheThreadBoundKeyAsFalse() {
        ConnectionConfig main = main(with(P + "main.thread_bound_transactions", "FALSE"));

        assertFalse(main.threadBoundTransactions());
    }

    @Test
    void connectionLookupOfAnUnknownNameIsEmpty() {
        DatabaseConfig config = TestConfigs.config(base());

        assertFalse(config.connection("zzz").isPresent());
        assertFalse(config.connection(null).isPresent());
    }

    @Test
    void aDottedFlatNameIsWalkedByLevelAndBecomesTwoLevels() {
        Map<String, String> values = TestConfigs.map(
                "database.default", "a",
                P + "a.driver", "sqlite", P + "a.b.driver", "sqlite");

        DatabaseConfig config = TestConfigs.config(values);

        assertEquals("[a]", config.names().toString());
        assertTrue(config.connection("a").get().toString().contains("options=[b]"));
        assertFalse(config.connection("a.b").isPresent());
    }

    @Test
    void aConnectionWithOnlyADottedDriverKeyHasNoDriver() {
        Map<String, String> values = TestConfigs.map(
                "database.default", "a", P + "a.b.driver", "sqlite");

        DatabaseConfigException failure = databaseFailure(values);

        assertEquals("a", failure.connection().get());
        assertEquals("driver", failure.key().get());
    }

    @Test
    void sortsNumericLookingNamesAsPlainStrings() {
        Map<String, String> values = TestConfigs.map("database.default", "1");
        for (String name : new String[] {"a2", "10", "01", "a10", "2", "1"}) {
            values.put(P + name + ".driver", "sqlite");
        }

        DatabaseConfig config = TestConfigs.config(values);

        assertEquals("[01, 1, 10, 2, a10, a2]", config.names().toString());
        assertTrue(config.connection("10").isPresent());
    }

    @Test
    void sortsOptionNamesNumericLookingAndInsertedOutOfOrder() {
        Map<String, String> values = with(
                P + "main.z", "1", P + "main.a", "2", P + "main.m", "3", P + "main.10", "4",
                P + "main.2", "5");

        String text = main(values).toString();

        assertTrue(text.contains("options=[10, 2, a, m, sslmode, z]"), text);
    }

    @Test
    void namesAreSortedWhateverTheInsertionOrder() {
        Map<String, String> values = TestConfigs.map("database.default", "a");
        for (String name : new String[] {"z", "a", "m"}) {
            values.put(P + name + ".driver", "sqlite");
        }

        DatabaseConfig config = TestConfigs.config(values);

        assertEquals("[a, m, z]", config.names().toString());
        assertTrue(config.toString().contains("connections=[a, m, z]"));
    }

    @Test
    void theSetOfNamesCannotBeChanged() {
        Set<String> names = TestConfigs.config(base()).names();

        assertThrows(UnsupportedOperationException.class, () -> names.add("x"));
        assertThrows(UnsupportedOperationException.class, () -> names.remove("main"));
        assertEquals("[cache, main]", TestConfigs.config(base()).names().toString());
    }

    @Test
    void doesNotCopyOptionValuesIntoTheConfigText() {
        ConnectionConfig main = main(with(P + "main.sslmode", "very-secret-mode"));

        TestConfigs.assertNoValue(new RuntimeException(main.toString()), "very-secret-mode");
        TestConfigs.assertNoValue(new RuntimeException(main.toString()), "s3cret");
    }

    @Test
    void readsTheReadGroupKeysIntoTheReadSide() {
        ReadSide side = main(with(
                P + "main.read.host", "replica.local", P + "main.read.port", "6543",
                P + "main.read.database", "app_ro", P + "main.read.username", "reader",
                P + "main.read.password", "ro-pass", P + "main.read.url", "jdbc:x://r/app_ro"))
                .read().get();

        assertEquals("replica.local", side.host().get());
        assertEquals(6543, side.port().getAsInt());
        assertEquals("app_ro", side.database().get());
        assertEquals("reader", side.username().get());
        assertEquals("ro-pass", side.password().get());
        assertEquals("jdbc:x://r/app_ro", side.url().get());
    }

    @Test
    void theReadGroupIsNotAnOptionName() {
        ConnectionConfig main = main(with(P + "main.read.host", "replica.local"));

        assertTrue(main.toString().contains("options=[sslmode]"), main.toString());
    }

    @Test
    void withoutReadKeysTheReadSideIsEmpty() {
        assertFalse(main(base()).read().isPresent());
    }

    @Test
    void storedNullReadKeysLeaveNoReadSide() {
        ConnectionConfig main = main(with(P + "main.read.host", null, P + "main.read.port", null));

        assertFalse(main.read().isPresent());
    }

    @Test
    void anEmptyReadHostIsAValueAndTheReadUrlToo() {
        ReadSide side = main(with(P + "main.read.host", "", P + "main.read.url", "")).read().get();

        assertEquals("", side.host().get());
        assertEquals("", side.url().get());
    }

    @Test
    void aReadPortOutOfRangeNamesTheReadPortKey() {
        DatabaseConfigException failure = databaseFailure(with(P + "main.read.port", "70000"));

        assertEquals("main", failure.connection().get());
        assertTrue(failure.key().get().endsWith("read.port"), failure.key().get());
        TestConfigs.assertNoValue(failure, "70000");
    }

    @Test
    void aBadReadPortIsAContractsErrorWithoutTheValue() {
        DiwanContractsConfigException failure =
                contractsFailure(with(P + "main.read.port", "abc"));

        assertEquals(P + "main.read.port", failure.context().get("key"));
        TestConfigs.assertNoValue(failure, "abc");
    }

    @Test
    void anUnknownReadKeyIsRejectedNamingTheKey() {
        DatabaseConfigException failure = databaseFailure(with(P + "main.read.foo", "1"));

        assertEquals("main", failure.connection().get());
        assertEquals(P + "main.read.foo", failure.key().get());
    }

    @Test
    void aNestedUnknownReadKeyIsRejectedNamingTheFirstLevel() {
        DatabaseConfigException failure = databaseFailure(with(P + "main.read.foo.bar", "1"));

        assertEquals(P + "main.read.foo", failure.key().get());
    }

    @Test
    void aValueOnTheReadKeyItselfIsRejected() {
        DatabaseConfigException failure = databaseFailure(with(P + "main.read", "x"));

        assertEquals("main", failure.connection().get());
        assertEquals(P + "main.read", failure.key().get());
    }

    @Test
    void readFailuresNeverContainTheReadPassword() {
        Map<String, String> badKey = with(
                P + "main.read.password", "ro-secret-value", P + "main.read.foo", "1");
        Map<String, String> badPort = with(
                P + "main.read.password", "ro-secret-value", P + "main.read.port", "70000");

        TestConfigs.assertNoValue(databaseFailure(badKey), "ro-secret-value");
        TestConfigs.assertNoValue(databaseFailure(badPort), "ro-secret-value");
    }

    @Test
    void aCustomConnectorReadsCoreKeysAndItsOptionFromTheSource() {
        ConnectionConfig config =
                main(with(P + "main.my_option", "value-x", P + "main.port", "6000"));

        String seen = config.host().get() + ":" + config.port().getAsInt() + ":"
                + config.source().getString(DatabaseConfig.CONNECTIONS + "." + config.name()
                        + ".my_option").get();

        assertEquals("db.local:6000:value-x", seen);
    }

    @Test
    void aSourceKeyListedButReadingEmptyIsNotSet() {
        TestConfigSource inner = new TestConfigSource(with(
                P + "main.read.host", "r", P + "main.extra", "v"));
        ConfigSource torn = new ConfigSource() {
            @Override
            public ConfigSource snapshot(String prefix) {
                throw new UnsupportedOperationException();
            }

            @Override
            public Optional<String> get(String key) {
                return key.endsWith(".host") ? Optional.empty() : inner.get(key);
            }

            @Override
            public Set<String> keys(String prefix) {
                return inner.keys(prefix);
            }
        };

        ConnectionConfig main = DatabaseConfig.from(torn).connection("main").get();

        assertFalse(main.host().isPresent());
        assertFalse(main.read().isPresent());
        assertEquals("pgsql", main.driver());
    }

    @Test
    void aLaterChangeOfTheSourceIsSeenByTheConnectionConfig() {
        SwitchableSource source = new SwitchableSource(new TestConfigSource(with(
                P + "main.lock_wait", "250")));
        ConnectionConfig main = DatabaseConfig.from(source).connection("main").get();
        assertEquals(250L, main.lockWaitMillis().getAsLong());

        source.current = new TestConfigSource(with(P + "main.lock_wait", "900"));

        assertEquals(900L, main.lockWaitMillis().getAsLong());
    }

    @Test
    void anEmptySegmentInAConnectionKeyPassesTheContractsErrorThrough() {
        for (String key : new String[] {P + ".host", P + "main..port"}) {
            DiwanContractsConfigException failure = contractsFailure(with(key, "1"));

            assertEquals(DiwanContractsErrorCode.CONFIG_KEY_MALFORMED, failure.errorCode());
        }
    }

    @Test
    void aSourceErrorIsNotWrapped() {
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
                return java.util.Collections.emptySet();
            }
        };

        assertThrows(DiwanContractsConfigException.class, () -> DatabaseConfig.from(failing));
    }

    /** A source whose content can be replaced after it was handed over. */
    private static final class SwitchableSource implements ConfigSource {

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
