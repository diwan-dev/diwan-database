// --- about start ---
// desc: Tests the settings of a connection config: typed core keys, unset keys, the driver,
//   literal text, driver options, names and the text form.
// outline: DatabaseConfigTest
// --- about end ---
package org.aristonis.diwan.database.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.aristonis.diwan.contracts.config.DiwanContractsConfigException;
import org.aristonis.diwan.contracts.error.DiwanContractsErrorCode;
import org.aristonis.diwan.database.exception.DatabaseConfigException;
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

    private static ConnectionConfig connection(Map<String, String> values, String name) {
        return TestConfigs.config(values).connection(name).orElseThrow(AssertionError::new);
    }

    private static ConnectionConfig main(Map<String, String> values) {
        return connection(values, "main");
    }

    @Test
    void readsEveryCoreSettingWithItsType() {
        ConnectionConfig main = main(base());

        assertEquals("main", main.name());
        assertEquals("pgsql", main.driver());
        assertEquals(Optional.of("db.local"), main.host());
        assertEquals(5433, main.port().getAsInt());
        assertEquals(Optional.of("app"), main.database());
        assertEquals(Optional.of("app_user"), main.username());
        assertEquals(Optional.of("s3cret"), main.password());
        assertEquals(Optional.of("x_"), main.prefix());
        assertEquals(Optional.of(false), main.strictTransactions());
    }

    @Test
    void addsNoDefaultWhenOptionalKeysAreAbsent() {
        ConnectionConfig cache = connection(base(), "cache");

        assertEquals(Optional.empty(), cache.url());
        assertEquals(Optional.empty(), cache.prefix());
        assertEquals(Optional.empty(), cache.strictTransactions());
        assertEquals(Optional.empty(), cache.threadBoundTransactions());
        assertFalse(cache.port().isPresent());
        assertFalse(cache.password().isPresent());
        assertEquals("ConnectionConfig{name=cache, driver=sqlite, database=:memory:, options=[]}",
                cache.toString());
    }

    @Test
    void aDriverThatIsMissingNullOrNotInAGroupIsAMissingKey() {
        Map<String, String> missing = base();
        missing.remove(P + "main.driver");
        Map<String, String> stored = with(P + "main.driver", null);
        Map<String, String> plainEntry = with(P + "other", "sqlite");

        for (ConnectionConfig config : new ConnectionConfig[] {
                main(missing), main(stored), connection(plainEntry, "other")}) {
            DiwanContractsConfigException failure =
                    assertThrows(DiwanContractsConfigException.class, config::driver);

            assertEquals(DiwanContractsErrorCode.CONFIG_KEY_MISSING, failure.errorCode());
            assertEquals(P + config.name() + ".driver", failure.context().get("key"));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "\n", " ", "\r\n"})
    void refusesAnEmptyOrBlankDriver(String driver) {
        ConnectionConfig main = main(with(P + "main.driver", driver));

        DatabaseConfigException failure =
                assertThrows(DatabaseConfigException.class, main::driver);

        assertEquals(Optional.of("main"), failure.connection());
        assertEquals(Optional.of(P + "main.driver"), failure.key());
        assertTrue(failure.getMessage().startsWith("diwan.database.INVALID_CONFIG: Config key ["),
                failure.getMessage());
    }

    @Test
    void keepsTextExactlyAsWritten() {
        ConnectionConfig main = main(with(
                P + "main.host", " db.local\n", P + "main.prefix", "\tx_ ",
                P + "main.database", "", P + "main.username", "${HOME}",
                P + "main.password", ""));

        assertEquals(Optional.of(" db.local\n"), main.host());
        assertEquals(Optional.of("\tx_ "), main.prefix());
        assertEquals(Optional.of(""), main.database());
        assertEquals(Optional.of("${HOME}"), main.username());
        assertEquals(Optional.of(""), main.password());
    }

    @Test
    void anEmptyUrlIsRefused() {
        ConnectionConfig main = main(with(P + "main.url", ""));

        DatabaseConfigException failure = assertThrows(DatabaseConfigException.class, main::url);

        assertEquals(Optional.of("main"), failure.connection());
        assertEquals(Optional.of(P + "main.url"), failure.key());
    }

    @Test
    void readsADriverOptionByTypeUnderItsFullKey() {
        ConnectionConfig main = main(with(P + "main.retries", "3"));

        assertEquals(P + "main.retries", main.key("retries"));
        assertEquals(Optional.of(3), main.option("retries", int.class));
        assertEquals(Optional.empty(), main.option("absent", String.class));
        DiwanContractsConfigException failure = assertThrows(DiwanContractsConfigException.class,
                () -> main.option("sslmode", int.class));
        assertEquals(P + "main.sslmode", failure.context().get("key"));
    }

    @Test
    void aCustomConnectorReadsItsOwnOptionFromTheConfig() {
        FakeConnector connector = new FakeConnector("fake");
        DatabaseManager manager = DatabaseManager.builder()
                .config(TestConfigs.config(TestConfigs.map(
                        "database.default", "main", P + "main.driver", "fake",
                        P + "main.my_option", "value-x")))
                .connector(connector).build();

        manager.connection();

        ConnectionConfig seen = connector.lastConfig();
        assertEquals(Optional.of("value-x"), seen.option("my_option", String.class));
    }

    @Test
    void listsOptionNamesSortedWithoutNullOnesAndTheReadGroup() {
        ConnectionConfig main = main(with(
                P + "main.z", "1", P + "main.a", "2", P + "main.m", "3", P + "main.10", "4",
                P + "main.2", "5", P + "main.sslmode", null, P + "main.read.host", "r"));

        String text = main.toString();

        assertTrue(text.contains("options=[10, 2, a, m, z]"), text);
    }

    @Test
    void toStringShowsTheStoredTextAndNeverThrows() {
        Map<String, String> values = with(
                P + "main.port", "abc", P + "main.strict_transactions", "maybe",
                P + "main.read", "x", P + "main.driver", null, P + "other", "sqlite");

        String broken = main(values).toString();
        String plain = connection(values, "other").toString();

        assertTrue(broken.contains("port=abc, "), broken);
        assertTrue(broken.contains("strict_transactions=maybe"), broken);
        assertEquals("ConnectionConfig{name=other, options=[]}", plain);
    }

    @Test
    void namesAreSortedAsPlainStringsAndCannotBeChanged() {
        Map<String, String> values = TestConfigs.map("database.default", "1");
        for (String name : new String[] {"a2", "10", "01", "a10", "2", "1"}) {
            values.put(P + name + ".driver", "sqlite");
        }

        DatabaseConfig config = TestConfigs.config(values);
        Set<String> names = config.names();

        assertEquals("[01, 1, 10, 2, a10, a2]", names.toString());
        assertEquals("DatabaseConfig{default=1, connections=[01, 1, 10, 2, a10, a2]}",
                config.toString());
        assertThrows(UnsupportedOperationException.class, () -> names.add("x"));
        assertThrows(UnsupportedOperationException.class, () -> names.remove("1"));
    }

    @Test
    void connectionLookupOfAnUnknownNameIsEmpty() {
        DatabaseConfig config = TestConfigs.config(base());

        assertFalse(config.connection("zzz").isPresent());
        assertFalse(config.connection("main.driver").isPresent());
        assertFalse(config.connection(null).isPresent());
    }
}
