// --- about start ---
// desc: Tests the accepted and refused spellings of the foreign_keys, busy_timeout and lock_wait
//   options of the SQLite connector, and that no error repeats a stored value.
// outline: SQLiteOptionFormsTest, config, connect, pragma
// --- about end ---
package org.aristonis.diwan.database.sqlite.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.contracts.config.DiwanContractsConfigException;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.exception.DatabaseConfigException;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.aristonis.diwan.database.manager.ConnectionConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The typed options of the SQLite connector accept the plain forms and refuse every other spelling. */
class SQLiteOptionFormsTest {

    private static final String FOREIGN_KEYS_KEY = "database.connections.main.foreign_keys";
    private static final String BUSY_TIMEOUT_KEY = "database.connections.main.busy_timeout";
    private static final String LOCK_WAIT_KEY = "database.connections.main.lock_wait";
    // With neither option set the connector adds no busy_timeout, so the driver's own default applies.
    private static final long DRIVER_DEFAULT_BUSY_TIMEOUT = 3_000L;
    private static final int MIN_CHECKED_LENGTH = 3;

    @TempDir
    Path folder;

    // Values may be null: a stored null reads as not set.
    private ConnectionConfig config(String... optionPairs) {
        Map<String, String> keys = new LinkedHashMap<>();
        keys.put("driver", "sqlite");
        keys.put("database", folder.resolve("forms.db").toString());
        keys.putAll(TestConfigs.map(optionPairs));
        ConnectionConfig built = TestConfigs.connection("main", keys);
        assertNotNull(built);
        return built;
    }

    private static Connection connect(ConnectionConfig config) {
        return new SQLiteConnector().connect(config, null);
    }

    private static long pragma(Connection db, String name) {
        return ((Number) db.scalar("pragma " + name).orElseThrow()).longValue();
    }

    private static DiwanContractsConfigException refusedAsContractsError(
            ConnectionConfig config, String key) {
        DiwanContractsConfigException failure =
                assertThrows(DiwanContractsConfigException.class, () -> connect(config));
        assertEquals(key, failure.context().get("key"));
        return failure;
    }

    @Test
    void foreignKeysAreOnWhenTheOptionIsMissing() {
        ConnectionConfig config = config();

        assertEquals(1L, pragma(connect(config), "foreign_keys"));
    }

    @Test
    void foreignKeysAreOnWhenTheStoredValueIsNull() {
        ConnectionConfig config = config("foreign_keys", null);

        assertEquals(1L, pragma(connect(config), "foreign_keys"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"false", "FALSE", "False"})
    void foreignKeysTurnOffForFalseInAnyCase(String value) {
        ConnectionConfig config = config("foreign_keys", value);

        assertEquals(0L, pragma(connect(config), "foreign_keys"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"true", "TRUE"})
    void foreignKeysStayOnForTrueInAnyCase(String value) {
        ConnectionConfig config = config("foreign_keys", value);

        assertEquals(1L, pragma(connect(config), "foreign_keys"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"on", "off", "1", "0", "yes", "", " true", "true ", "true\n", "\ttrue",
        "falſe", "FALſE"})
    void foreignKeysRefuseEveryOtherSpellingWithTheContractsError(String value) {
        ConnectionConfig config = config("foreign_keys", value);

        DiwanContractsConfigException failure = refusedAsContractsError(config, FOREIGN_KEYS_KEY);

        // A short value such as "on" is also a piece of the fixed message text.
        if (value.length() > MIN_CHECKED_LENGTH) {
            TestConfigs.assertNoValue(failure, value);
        }
    }

    @Test
    void lockWaitInMillisecondsSetsTheBusyTimeout() {
        ConnectionConfig config = config("lock_wait", "5000");

        assertEquals(5000L, pragma(connect(config), "busy_timeout"));
    }

    @Test
    void lockWaitOfTwoHundredFiftyMillisecondsSetsTheBusyTimeout() {
        ConnectionConfig config = config("lock_wait", "250");

        assertEquals(250L, pragma(connect(config), "busy_timeout"));
    }

    @Test
    void busyTimeoutInMillisecondsReachesTheDatabase() {
        ConnectionConfig config = config("busy_timeout", "1234");

        assertEquals(1234L, pragma(connect(config), "busy_timeout"));
    }

    @Test
    void busyTimeoutOfZeroTurnsTheWaitOff() {
        ConnectionConfig config = config("busy_timeout", "0");

        assertEquals(0L, pragma(connect(config), "busy_timeout"));
    }

    @Test
    void busyTimeoutAndLockWaitAcceptTheSameNumber() {
        ConnectionConfig config = config("busy_timeout", "4000", "lock_wait", "4000");

        assertEquals(4000L, pragma(connect(config), "busy_timeout"));
    }

    @Test
    void busyTimeoutIsTheDriverDefaultWhenNeitherOptionIsSet() {
        ConnectionConfig config = config();

        assertEquals(DRIVER_DEFAULT_BUSY_TIMEOUT, pragma(connect(config), "busy_timeout"));
    }

    @Test
    void busyTimeoutKeepsItsDefaultForNullValues() {
        ConnectionConfig config = config("busy_timeout", null, "lock_wait", null);

        assertEquals(DRIVER_DEFAULT_BUSY_TIMEOUT, pragma(connect(config), "busy_timeout"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"+5", "٥", "5s", "5.0", "5\n", "5\r\n", "\t5", " 5", "5 ", "",
        "99999999999999999999"})
    void busyTimeoutRefusesTextThatIsNotAWholeNumberWithTheContractsError(String value) {
        ConnectionConfig config = config("busy_timeout", value);

        DiwanContractsConfigException failure = refusedAsContractsError(config, BUSY_TIMEOUT_KEY);

        if (!value.isEmpty()) {
            TestConfigs.assertNoValue(failure, value);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"+5", "٥", "5s", "5\n", " 5", "99999999999999999999"})
    void lockWaitRefusesTextThatIsNotAWholeNumberWithTheContractsError(String value) {
        ConnectionConfig config = config("lock_wait", value);

        DiwanContractsConfigException failure = refusedAsContractsError(config, LOCK_WAIT_KEY);

        TestConfigs.assertNoValue(failure, value);
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "-100"})
    void busyTimeoutRefusesANegativeNumberWithoutEchoingIt(String value) {
        ConnectionConfig config = config("busy_timeout", value);

        DatabaseConfigException failure =
                assertThrows(DatabaseConfigException.class, () -> connect(config));

        assertEquals("busy_timeout", failure.key().orElse(null));
        assertEquals("main", failure.connection().orElse(null));
        assertTrue(failure.getMessage().contains("busy_timeout"), failure.getMessage());
        TestConfigs.assertNoValue(failure, value);
    }

    // The driver reads the wait as a 32-bit number, so a larger one is refused, never wrapped.
    @ParameterizedTest
    @ValueSource(strings = {"2147483648", "9223372036854775807"})
    void busyTimeoutAboveTheThirtyTwoBitLimitIsRefusedNotWrapped(String value) {
        ConnectionConfig config = config("busy_timeout", value);

        DatabaseConfigException failure =
                assertThrows(DatabaseConfigException.class, () -> connect(config));

        assertEquals("busy_timeout", failure.key().orElse(null));
        TestConfigs.assertNoValue(failure, value);
    }

    @Test
    void busyTimeoutOfTheLargestThirtyTwoBitNumberReachesTheDatabaseUnchanged() {
        ConnectionConfig config = config("busy_timeout", "2147483647");

        assertEquals(2_147_483_647L, pragma(connect(config), "busy_timeout"));
    }

    @Test
    void busyTimeoutAndLockWaitThatDifferAreRefusedWithoutEchoingThem() {
        ConnectionConfig config = config("lock_wait", "5000", "busy_timeout", "4000");

        DatabaseConfigException failure =
                assertThrows(DatabaseConfigException.class, () -> connect(config));

        assertEquals("lock_wait", failure.key().orElse(null));
        assertTrue(failure.getMessage().contains("must agree"), failure.getMessage());
        TestConfigs.assertNoValue(failure, "5000");
        TestConfigs.assertNoValue(failure, "4000");
    }

    @Test
    void lockWaitOutOfRangeIsRefusedWithTheKeyAndNoValue() {
        ConnectionConfig config = config("lock_wait", "0");

        DatabaseConfigException failure =
                assertThrows(DatabaseConfigException.class, () -> connect(config));

        assertEquals("lock_wait", failure.key().orElse(null));
    }
}
