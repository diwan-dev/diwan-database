// --- about start ---
// desc: Tests that passwords and secret-looking values are masked in string forms and masks.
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

import java.util.Map;
import java.time.Duration;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class SecretMaskingTest {

    @Test
    void toStringHidesThePassword() {
        ConnectionConfig config = connection("main",
                map("driver", "pgsql", "host", "h", "username", "u", "password", "hunter2"));

        String text = config.toString();

        assertFalse(text.contains("hunter2"));
        assertTrue(text.contains("password=***"));
        assertTrue(text.contains("username=u"));
    }

    @Test
    void toStringMasksAPasswordInsideTheUrl() {
        ConnectionConfig config = connection("main", map("driver", "pgsql",
                "url", "jdbc:postgresql://h/db?user=u&password=hunter2&ssl=true"));

        String text = config.toString();

        assertFalse(text.contains("hunter2"));
        assertTrue(text.contains("password=***&ssl=true"));
    }

    @Test
    void toStringMasksTheUserInfoPasswordOfAUrl() {
        ConnectionConfig config = connection("main",
                map("driver", "pgsql", "url", "postgresql://u:hunter2@h/db"));

        assertFalse(config.toString().contains("hunter2"));
        assertTrue(config.toString().contains("postgresql://u:***@h/db"));
    }

    @Test
    void maskHidesAPasswordThatContainsAnAtSignUpToTheLastAt() {
        assertEquals("jdbc:postgresql://u:***@host:5432/db",
                ConnectionConfig.mask("jdbc:postgresql://u:p@ss@host:5432/db"));
    }

    @Test
    void maskKeepsHostAndQueryWhenThePasswordHasAnAtSign() {
        assertEquals("jdbc:postgresql://u:***@host/db?email=a@b",
                ConnectionConfig.mask("jdbc:postgresql://u:p@ss@host/db?email=a@b"));
    }

    @Test
    void maskStillHidesAPlainUserInfoPassword() {
        assertEquals("postgresql://u:***@h/db", ConnectionConfig.mask("postgresql://u:hunter2@h/db"));
    }

    @Test
    void readSideToStringMasksAnAtSignPasswordInItsUrl() {
        ReadSide side = connection("main", map("driver", "pgsql",
                "read.url", "jdbc:postgresql://u:hun@ter2@replica/db")).read().orElseThrow();

        assertFalse(side.toString().contains("hun@ter2"));
        assertFalse(side.toString().contains("ter2"));
        assertTrue(side.toString().contains("u:***@replica/db"));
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

    @Test
    void aSecretPutInAnOptionNeverReachesToString() {
        ConnectionConfig config = connection("main", map("driver", "x", "sslmode", "hunter2"));

        assertFalse(config.toString().contains("hunter2"));
        assertTrue(config.toString().contains("sslmode"));
    }

    @Test
    void aTimeZoneErrorNeverHoldsTheValue() {
        ConnectionConfig config = connection("main", map("driver", "x", "timezone", "hunter2/zone"));

        DiwanDatabaseException failure = assertThrows(DiwanDatabaseException.class, config::timeZone);

        assertNoValue(failure, "hunter2/zone");
    }

    @Test
    void maskReturnsNullForNullAndKeepsPlainText() {
        assertNull(ConnectionConfig.mask(null));
        assertEquals("jdbc:sqlite:app.db", ConnectionConfig.mask("jdbc:sqlite:app.db"));
    }

    @Test
    void maskHandlesEveryPasswordSpelling() {
        assertEquals("a=1;pwd=***;b=2", ConnectionConfig.mask("a=1;pwd=hunter2;b=2"));
        assertEquals("PASSWORD=***", ConnectionConfig.mask("PASSWORD=hunter2"));
    }

    @Test
    void maskHidesEverySecretNamedParameter() {
        for (String key : new String[] {"sslpassword", "ssl_key_password", "PGPASSWORD", "secret", "token"}) {
            String masked = ConnectionConfig.mask("jdbc:x://h/db?" + key + "=abc&ssl=true");

            assertFalse(masked.contains("abc"), masked);
            assertEquals("jdbc:x://h/db?" + key + "=***&ssl=true", masked);
        }
    }

    @Test
    void maskKeepsAParameterThatIsNotASecretName() {
        assertEquals("jdbc:x://h/db?user=bob", ConnectionConfig.mask("jdbc:x://h/db?user=bob"));
    }

    @Test
    void maskHidesTheSecretPartOfAValueCutByAnAmpersand() {
        String masked = ConnectionConfig.mask("jdbc:x://h/db?password=a&b");

        assertFalse(masked.contains("=a"), masked);
        assertEquals("jdbc:x://h/db?password=***&b", masked);
    }

    @Test
    void maskHidesSemicolonSeparatedSecretNames() {
        assertEquals("a=1;sslpassword=***;b=2", ConnectionConfig.mask("a=1;sslpassword=hunter2;b=2"));
    }

    @Test
    void maskHidesAUserInfoPasswordThatHoldsSlashQuestionMarkAndHash() {
        String masked = ConnectionConfig.mask("jdbc:postgresql://user:p/ss?w#rd@host/db");

        assertFalse(masked.contains("p/ss"), masked);
        assertFalse(masked.contains("w#rd"), masked);
        assertEquals("jdbc:postgresql://user:***@host/db", masked);
    }

    @Test
    void maskHandlesAVeryLongUserInfoPasswordWithoutFailing() {
        String secret = "x".repeat(200_000);

        String masked = ConnectionConfig.mask("jdbc:postgresql://user:" + secret + "@host/db");
        String unclosed = ConnectionConfig.mask("jdbc:postgresql://user:" + secret);

        assertEquals("jdbc:postgresql://user:***@host/db", masked);
        assertTrue(unclosed.startsWith("jdbc:postgresql://user:"), "the text without @ stays as given");
    }

    @Test
    void maskLeavesANormalUrlUnchanged() {
        String url = "jdbc:postgresql://host:5432/db?ssl=true&applicationName=app";

        assertEquals(url, ConnectionConfig.mask(url));
    }

    @Test
    void databaseConfigToStringListsNamesOnly() {
        DatabaseConfig config = connections("a",
                Map.of("a", map("driver", "x", "password", "hunter2")));

        assertFalse(config.toString().contains("hunter2"));
        assertTrue(config.toString().contains("a"));
    }

    @Test
    void managerErrorsNameConnectionsAndDriversButNeverTheirSettings() {
        DatabaseConfig secret = connections("main", Map.of("main", map("driver", "ghost",
                "password", "hunter2", "url", "jdbc:x://h?password=hunter2")));
        DatabaseManager manager = DatabaseManager.builder()
                .config(secret)
                .connector(new FakeConnector("fake")).build();

        DiwanDatabaseException driver = assertThrows(DiwanDatabaseException.class, manager::connection);
        assertEquals(DiwanDatabaseErrorCode.NO_CONNECTOR_REGISTERED, driver.errorCode());
        DiwanDatabaseException name = assertThrows(DiwanDatabaseException.class, () -> manager.connection("nope"));
        assertEquals(DiwanDatabaseErrorCode.UNKNOWN_CONNECTION, name.errorCode());

        assertFalse(driver.getMessage().contains("hunter2"));
        assertFalse(name.getMessage().contains("hunter2"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "a=1;pwd=hunter2;b=2 | a=1;pwd=***;b=2",
        "PASSWORD=hunter2 | PASSWORD=***",
        "a=1;sslpassword=hunter2;b=2 | a=1;sslpassword=***;b=2",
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
    void maskFinishesOnAUrlThatRepeatsItsSeparators() {
        String url = "jdbc:x://h/db?" + "@h/".repeat(50_000);

        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> ConnectionConfig.mask(url));
    }
}
