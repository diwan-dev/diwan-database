// --- about start ---
// desc: Tests that passwords and secret-looking values are masked in string forms and masks,
//   and never appear in a config error.
// outline: SecretMaskingTest
// --- about end ---
package org.aristonis.diwan.database.manager;

import static org.aristonis.diwan.database.fixtures.TestConfigs.assertNoValue;
import static org.aristonis.diwan.database.fixtures.TestConfigs.connection;
import static org.aristonis.diwan.database.fixtures.TestConfigs.connections;
import static org.aristonis.diwan.database.fixtures.TestConfigs.map;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.Map;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class SecretMaskingTest {

    private static final String PASSWORD = "zq-marker-pw";
    private static final String URL_PASSWORD = "zq-marker-url";

    @Test
    void toStringHidesThePasswordAndTheOneInTheUrl() {
        ConnectionConfig config = connection("main", map("driver", "pgsql", "username", "u",
                "password", "hunter2", "url", "postgresql://u:hunter3@h/db"));

        String text = config.toString();

        assertFalse(text.contains("hunter"), text);
        assertTrue(text.contains("password=***"), text);
        assertTrue(text.contains("username=u"), text);
        assertTrue(text.contains("postgresql://u:***@h/db"), text);
    }

    @Test
    void toStringListsOptionNamesAndNeverTheirValues() {
        ConnectionConfig config = connection("main", map("driver", "x",
                "ssl_password", "hunter2", "apiToken", "tok3n", "sslmode", "require"));

        String text = config.toString();

        assertFalse(text.contains("hunter2"));
        assertFalse(text.contains("tok3n"));
        assertFalse(text.contains("require"));
        assertTrue(text.contains("options=["), text);
        assertTrue(text.contains("sslmode"), text);
        assertTrue(text.contains("ssl_password"), text);
        assertTrue(text.contains("apiToken"), text);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "a=1;pwd=hunter2;b=2 | a=1;pwd=***",
        "PASSWORD=hunter2 | PASSWORD=***",
        "a=1;sslpassword=hunter2;b=2 | a=1;sslpassword=***",
        "jdbc:x://h/db?sslpassword=abc&ssl=true | jdbc:x://h/db?sslpassword=***&ssl=true",
        "jdbc:x://h/db?ssl_key_password=abc | jdbc:x://h/db?ssl_key_password=***",
        "jdbc:x://h/db?PGPASSWORD=abc | jdbc:x://h/db?PGPASSWORD=***",
        "jdbc:x://h/db?secret=abc | jdbc:x://h/db?secret=***",
        "jdbc:x://h/db?token=abc | jdbc:x://h/db?token=***",
        "jdbc:x://h/db?password=a&b | jdbc:x://h/db?password=***&b",
        "jdbc:x://h/db?user=u&password=my pass | jdbc:x://h/db?user=u&password=***",
        "jdbc:x://h/db?password=my pass&ssl=true | jdbc:x://h/db?password=***&ssl=true",
        "jdbc:x://h/db?password=a b&ssl=true&token=c d "
                + "| jdbc:x://h/db?password=***&ssl=true&token=***",
        "jdbc:x://h/db?password=ab;cdef | jdbc:x://h/db?password=***",
        "jdbc:x://h/db?password=ab;cdef&ssl=true | jdbc:x://h/db?password=***&ssl=true",
        "retry with password=ab;cdef now | retry with password=*** now",
        "retry with url?token=ab;cdef&ssl=true | retry with url?token=***&ssl=true",
        "postgresql://u:hunter2@h/db | postgresql://u:***@h/db",
        "jdbc:postgresql://u:@h/db | jdbc:postgresql://u:***@h/db",
        "jdbc:postgresql://u:p@ss@host:5432/db | jdbc:postgresql://u:***@host:5432/db",
        "jdbc:postgresql://u:p@ss@host/db?email=a@b | jdbc:postgresql://u:***@host/db?email=a@b",
        "jdbc:postgresql://u:p/ss?w#rd@host/db | jdbc:postgresql://u:***@host/db",
        "jdbc:postgresql://u:a/b#c%d:e@h/db | jdbc:postgresql://u:***@h/db",
        "jdbc:postgresql://u:ab?c=d@h/d | jdbc:postgresql://u:***@h/d",
        "jdbc:postgresql://u:a@b?c=d@h/d | jdbc:postgresql://u:***@h/d",
        "jdbc:postgresql://u:a b@h/d | jdbc:postgresql://u:***@h/d",
        "jdbc:x://h:5432/db?password=ab@cd | jdbc:x://h:***",
        "jdbc:x://u:a b?password=z@h | jdbc:x://u:***",
        "jdbc:x://h/db?proxy=http://u:hunter2@p | jdbc:x://h/db?proxy=http://u:***@p"
    })
    void maskHidesEverySecretInAText(String text, String expected) {
        assertEquals(expected, ConnectionConfig.mask(text));
    }

    @ParameterizedTest
    @ValueSource(strings = {"jdbc:sqlite:app.db", "jdbc:x://h/db?user=bob",
        "jdbc:postgresql://host:5432/db?ssl=true&applicationName=app",
        "Connection to h:5432 refused"})
    void maskLeavesATextWithoutASecretUnchanged(String text) {
        assertEquals(text, ConnectionConfig.mask(text));
    }

    @Test
    void maskReturnsNullForNull() {
        assertNull(ConnectionConfig.mask(null));
    }

    @Test
    void maskHandlesAVeryLongUserInfoPasswordWithoutFailing() {
        String secret = "x".repeat(200_000);

        String masked = ConnectionConfig.mask("jdbc:postgresql://user:" + secret + "@host/db");
        String unclosed = ConnectionConfig.mask("jdbc:postgresql://user:" + secret);

        assertEquals("jdbc:postgresql://user:***@host/db", masked);
        assertTrue(unclosed.startsWith("jdbc:postgresql://user:"),
                "the text without @ stays as given");
    }

    @Test
    void maskFinishesOnAUrlThatRepeatsItsSeparators() {
        String url = "jdbc:x://h/db?" + "@h/".repeat(50_000);

        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> ConnectionConfig.mask(url));
    }

    @Test
    void noConfigErrorHoldsAPasswordOrAUrlPassword() {
        String key = DatabaseConfig.CONNECTIONS + ".main.";
        String[][] breakages = {
            {key + "port", "abc"}, {key + "port", "70000"}, {key + "read.port", "abc"},
            {key + "strict_transactions", "maybe"}, {key + "read.foo", "1"},
            {key + "read.url", ""}, {key + "driver", " "}, {key + "driver", null},
            {key + "password.x", PASSWORD}, {key + "lock_wait", "abc"},
            {key + "lock_wait", "0"}, {key + "timezone", "Mars/Olympus"},
            {"database.default", "nope"}, {key + ".x", "1"}
        };

        for (String[] breakage : breakages) {
            Map<String, String> values = secretValues();
            if (breakage[0].endsWith("password.x")) {
                values.remove(key + "password");
            }
            values.put(breakage[0], breakage[1]);

            RuntimeException failure = assertThrows(
                    RuntimeException.class, () -> readEverything(values), breakage[0]);

            assertNoValue(failure, PASSWORD);
            assertNoValue(failure, URL_PASSWORD);
        }
    }

    private static void readEverything(Map<String, String> values) {
        ConnectionConfig main = TestConfigs.config(values).connection("main").orElseThrow();
        main.driver();
        main.url();
        main.password();
        main.port();
        main.strictTransactions();
        main.lockWaitMillis();
        main.timeZone();
        main.readConfig().ifPresent(view -> {
            view.url();
            view.port();
        });
    }

    @Test
    void noStringFormHoldsAPasswordOrAUrlPassword() {
        DatabaseConfig config = TestConfigs.config(secretValues());
        ConnectionConfig main = config.connection("main").orElseThrow();
        ConnectionConfig view = main.readConfig().orElseThrow();

        String text = String.join(" ", config.toString(), main.toString(), view.toString());

        assertFalse(text.contains(PASSWORD), "a string form holds the password");
        assertFalse(text.contains(URL_PASSWORD), "a string form holds the URL password");
    }

    private static Map<String, String> secretValues() {
        String key = DatabaseConfig.CONNECTIONS + ".main.";
        String url = "jdbc:postgresql://u:" + URL_PASSWORD + "@h/db";
        return map("database.default", "main", key + "driver", "pgsql",
                key + "url", url, key + "password", PASSWORD,
                key + "read.url", url, key + "read.password", PASSWORD);
    }

    @Test
    void managerErrorsNameConnectionsAndDriversButNeverTheirSettings() {
        DatabaseConfig secret = connections("main", Map.of("main", map("driver", "ghost",
                "password", "hunter2", "url", "jdbc:x://h?password=hunter2")));
        DatabaseManager manager = DatabaseManager.builder()
                .config(secret)
                .connector(new FakeConnector("fake")).build();

        DiwanDatabaseException driver =
                assertThrows(DiwanDatabaseException.class, manager::connection);
        assertEquals(DiwanDatabaseErrorCode.NO_CONNECTOR_REGISTERED, driver.errorCode());
        DiwanDatabaseException name = assertThrows(
                DiwanDatabaseException.class, () -> manager.connection("nope"));
        assertEquals(DiwanDatabaseErrorCode.UNKNOWN_CONNECTION, name.errorCode());

        assertFalse(driver.getMessage().contains("hunter2"));
        assertFalse(name.getMessage().contains("hunter2"));
    }
}
