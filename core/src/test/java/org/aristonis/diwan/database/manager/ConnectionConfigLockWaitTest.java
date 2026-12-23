// --- about start ---
// desc: Tests reading the lock_wait option of a connection config as milliseconds, with range
//   errors that never echo the value and contracts errors for text that is not a whole number.
// outline: ConnectionConfigLockWaitTest
// --- about end ---
package org.aristonis.diwan.database.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.OptionalLong;
import java.util.TreeSet;
import org.aristonis.diwan.contracts.config.DiwanContractsConfigException;
import org.aristonis.diwan.database.exception.DatabaseConfigException;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ConnectionConfigLockWaitTest {

    private static final String LOCK_WAIT_KEY = "database.connections.main.lock_wait";

    private static ConnectionConfig withLockWait(String value) {
        return TestConfigs.connection(
                "main", TestConfigs.map("driver", "sqlite", "lock_wait", value));
    }

    @Test
    void readsMillisecondsAsNumber() {
        ConnectionConfig config = withLockWait("250");

        OptionalLong wait = config.lockWaitMillis();

        assertEquals(250L, wait.getAsLong());
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "2147483647"})
    void acceptsBothBounds(String value) {
        ConnectionConfig config = withLockWait(value);

        long wait = config.lockWaitMillis().getAsLong();

        assertEquals(Long.parseLong(value), wait);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "2147483648"})
    void refusesOutOfRangeWithKeyAndNoValue(String value) {
        ConnectionConfig config = withLockWait(value);

        DatabaseConfigException failure =
                assertThrows(DatabaseConfigException.class, config::lockWaitMillis);

        assertEquals("lock_wait", failure.key().orElse(null));
        assertEquals("main", failure.connection().orElse(null));
        assertTrue(failure.getMessage().contains("main"), failure.getMessage());
        assertTrue(failure.getMessage().contains("lock_wait"), failure.getMessage());
        if (value.length() > 3) {
            // a one-digit value also occurs in stack-trace line numbers
            TestConfigs.assertNoValue(failure, value);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"5s", "500ms", "PT5S", "250\n", "250\r\n", "\t250", " 250",
        "12345678901234567890"})
    void refusesTextThatIsNotAWholeNumberWithContractsError(String value) {
        ConnectionConfig config = withLockWait(value);

        DiwanContractsConfigException failure =
                assertThrows(DiwanContractsConfigException.class, config::lockWaitMillis);

        assertEquals(LOCK_WAIT_KEY, failure.context().get("key"));
        TestConfigs.assertNoValue(failure, value);
    }

    @Test
    void isEmptyWhenOptionIsMissing() {
        ConnectionConfig config =
                TestConfigs.connection("main", TestConfigs.map("driver", "sqlite"));

        OptionalLong wait = config.lockWaitMillis();

        assertFalse(wait.isPresent());
    }

    @Test
    void isEmptyWhenStoredValueIsNull() {
        ConnectionConfig config = withLockWait(null);

        OptionalLong wait = config.lockWaitMillis();

        assertFalse(wait.isPresent());
    }

    @Test
    void refusesBuildWithoutSource() {
        ConnectionConfig.Builder builder = ConnectionConfig.builder("main").driver("sqlite")
                .optionNames(new TreeSet<>(Collections.singleton("lock_wait")));

        assertThrows(NullPointerException.class, builder::build);
    }

    @Test
    void readConfigReadsOptionsOfTheSameConnectionNotUnderRead() {
        ConnectionConfig config = TestConfigs.connection("main", TestConfigs.map(
                "driver", "sqlite", "lock_wait", "250", "read.host", "replica"));

        ConnectionConfig read = config.readConfig().orElseThrow(AssertionError::new);

        assertEquals("main", read.name());
        assertEquals(250L, read.lockWaitMillis().getAsLong());
    }
}
