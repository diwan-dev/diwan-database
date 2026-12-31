// --- about start ---
// desc: Tests that the foreign_keys, busy_timeout, lock_wait and transaction_mode options and the
//   URL settings of the SQLite connector reach the database or are refused.
// outline: SQLiteOptionFormsTest
// --- about end ---
package org.aristonis.diwan.database.sqlite.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import org.junit.jupiter.params.provider.CsvSource;

/** The options of the SQLite connector and the settings of its URL. */
class SQLiteOptionFormsTest {

    private static final String PREFIX = "database.connections.main.";

    @TempDir
    Path folder;

    // Values may be null: a stored null reads as not set.
    private ConnectionConfig config(String... optionPairs) {
        Map<String, String> keys = new LinkedHashMap<>();
        keys.put("driver", "sqlite");
        keys.put("database", folder.resolve("forms.db").toString());
        keys.putAll(TestConfigs.map(optionPairs));
        return TestConfigs.connection("main", keys);
    }

    private static Connection connect(ConnectionConfig config) {
        return new SQLiteConnector().connect(config, null);
    }

    private static long pragma(Connection db, String name) {
        return ((Number) db.scalar("pragma " + name).orElseThrow()).longValue();
    }

    // With neither option set the driver keeps its own wait of 3000 milliseconds.
    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {"-,-,3000", "0,-,0", "1234,-,1234", "-,250,250",
        "4000,4000,4000", "2147483647,-,2147483647"})
    void theWaitOptionsSetTheBusyTimeout(String busyTimeout, String lockWait, long expected) {
        ConnectionConfig config = config("busy_timeout", busyTimeout, "lock_wait", lockWait);

        assertEquals(expected, pragma(connect(config), "busy_timeout"));
    }

    @ParameterizedTest
    @CsvSource({"foreign_keys,0", "foreign_keys,SECRET-xyz", "busy_timeout,SECRET-xyz",
        "lock_wait,SECRET-xyz", "transaction_mode,SECRET-xyz"})
    void anOptionOfTheWrongFormIsRefusedNamingTheKeyButNotTheValue(String option, String value) {
        ConnectionConfig config = config(option, value);

        DiwanContractsConfigException failure =
                assertThrows(DiwanContractsConfigException.class, () -> connect(config));

        assertEquals(PREFIX + option, failure.context().get("key"));
        // A single digit is also a piece of the fixed message text.
        if (value.length() > 1) {
            TestConfigs.assertNoValue(failure, value);
        }
    }

    @Test
    void aGroupUnderAnOptionIsRefused() {
        ConnectionConfig config = config("foreign_keys.x", "1");

        DiwanContractsConfigException failure =
                assertThrows(DiwanContractsConfigException.class, () -> connect(config));

        assertEquals(PREFIX + "foreign_keys", failure.context().get("key"));
    }

    // The driver reads the wait as a 32-bit number, so a larger one is refused, never wrapped.
    @ParameterizedTest
    @CsvSource({"-100", "2147483648", "9223372036854775807"})
    void aBusyTimeoutOutOfRangeIsRefusedWithoutEchoingIt(String value) {
        ConnectionConfig config = config("busy_timeout", value);

        DatabaseConfigException failure =
                assertThrows(DatabaseConfigException.class, () -> connect(config));

        assertEquals(PREFIX + "busy_timeout", failure.key().orElse(null));
        assertEquals("main", failure.connection().orElse(null));
        TestConfigs.assertNoValue(failure, value);
    }

    @Test
    void busyTimeoutAndLockWaitThatDifferAreRefusedWithoutEchoingThem() {
        ConnectionConfig config = config("lock_wait", "5000", "busy_timeout", "4000");

        DatabaseConfigException failure =
                assertThrows(DatabaseConfigException.class, () -> connect(config));

        assertEquals(PREFIX + "lock_wait", failure.key().orElse(null));
        assertTrue(failure.getMessage().contains("must agree"), failure.getMessage());
        TestConfigs.assertNoValue(failure, "5000");
        TestConfigs.assertNoValue(failure, "4000");
    }

    @Test
    void transactionModeIsAppendedInUpperCaseWhateverItsAsciiCase() {
        ConnectionConfig file = config("database", "/tmp/z.db", "transaction_mode", "immediate");
        ConnectionConfig memory =
                config("database", ":memory:", "transaction_mode", "Exclusive");

        assertEquals("jdbc:sqlite:/tmp/z.db?transaction_mode=IMMEDIATE",
                SQLiteConnector.jdbcUrl(file));
        assertEquals("jdbc:sqlite::memory:?transaction_mode=EXCLUSIVE",
                SQLiteConnector.jdbcUrl(memory));
    }

    @Test
    void aSettingTheUrlAlreadyNamesWinsOverTheOption() {
        ConnectionConfig mode = config("url", "jdbc:sqlite:/tmp/z.db?TRANSACTION_MODE=deferred",
                "transaction_mode", "IMMEDIATE");
        ConnectionConfig wait =
                config("url", "jdbc:sqlite:/tmp/z.db?busy_timeout=9", "busy_timeout", "250");

        assertEquals("jdbc:sqlite:/tmp/z.db?TRANSACTION_MODE=deferred",
                SQLiteConnector.jdbcUrl(mode));
        assertEquals("jdbc:sqlite:/tmp/z.db?busy_timeout=9", SQLiteConnector.jdbcUrl(wait));
        String spaced = "jdbc:sqlite:/tmp/z.db?synchronous=OFF& Busy_Timeout =9";
        assertEquals(spaced,
                SQLiteConnector.jdbcUrl(config("url", spaced, "busy_timeout", "250")));
    }

    @ParameterizedTest
    @CsvSource({"busy_timeout=1234,busy_timeout,1234", "synchronous=OFF,synchronous,0"})
    void aSettingInTheUrlReachesTheDatabase(String query, String name, long expected) {
        ConnectionConfig config =
                config("url", "jdbc:sqlite:" + folder.resolve("pragma.db") + "?" + query);

        assertEquals(expected, pragma(connect(config), name));
    }

    @Test
    void theForeignKeysOptionIsAddedNextToOtherUrlSettings() {
        String url = "jdbc:sqlite:" + folder.resolve("pragma.db") + "?synchronous=NORMAL";

        Connection db = connect(config("url", url, "foreign_keys", "TRUE"));

        assertEquals(1L, pragma(db, "foreign_keys"));
        assertEquals(1L, pragma(db, "synchronous"));
    }
}
