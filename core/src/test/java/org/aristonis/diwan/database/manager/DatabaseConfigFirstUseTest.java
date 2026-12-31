// --- about start ---
// desc: Tests that a connection is checked only when its settings are read: a wrong one that is
//   not in use harms nothing and a failure repeats.
// outline: DatabaseConfigFirstUseTest
// --- about end ---
package org.aristonis.diwan.database.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.Supplier;
import org.aristonis.diwan.contracts.config.DiwanContractsConfigException;
import org.aristonis.diwan.contracts.error.DiwanContractsErrorCode;
import org.aristonis.diwan.database.config.DatabaseConfigFile;
import org.aristonis.diwan.database.fixtures.TestConfigSource;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DatabaseConfigFirstUseTest {

    private static final String PORT_KEY = DatabaseConfig.CONNECTIONS + ".pgsql.port";

    private static DatabaseConfig shipped(String... envPairs) {
        return DatabaseConfig.from(
                new DatabaseConfigFile(), new TestConfigSource(TestConfigs.map(envPairs)));
    }

    // The pgsql connector reads the port while it connects, as a real driver does.
    private static DatabaseManager managerOf(DatabaseConfig config) {
        return DatabaseManager.builder().config(config)
                .connector(new FakeConnector("sqlite"),
                        new FakeConnector("pgsql").beforeConnect(ConnectionConfig::port))
                .build();
    }

    private static void assertBadPort(Runnable use) {
        DiwanContractsConfigException failure =
                assertThrows(DiwanContractsConfigException.class, use::run);

        assertEquals(DiwanContractsErrorCode.CONFIG_VALUE_INVALID, failure.errorCode());
        assertEquals(PORT_KEY, failure.context().get("key"));
    }

    @Test
    void aLookupReadsNoValueAndGivesANewObjectEachTime() {
        DatabaseConfig config = shipped("DB_PORT", "abc");

        ConnectionConfig first = config.connection("pgsql").orElseThrow();
        ConnectionConfig second = config.connection("pgsql").orElseThrow();

        assertNotSame(first, second);
        assertBadPort(first::port);
        assertBadPort(second::port);
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", ""})
    void aBadPortFailsOnlyTheConnectionThatReadsItOnEveryTry(String port) {
        DatabaseManager manager = managerOf(shipped("DB_CONNECTION", "pgsql", "DB_PORT", port));

        assertBadPort(manager::connection);
        assertBadPort(manager::connection);
        assertEquals("sqlite", manager.connection("sqlite").getName());
    }

    @Test
    void lookingUpABrokenConnectionByNameDoesNotThrow() {
        DatabaseConfig config = shipped("DB_PORT", "abc");
        DatabaseManager manager = managerOf(config);

        assertEquals("[android, pgsql, sqlite]", config.names().toString());
        assertTrue(manager.hasConnection("pgsql"));
        manager.setDefaultConnection("pgsql");
        assertEquals("pgsql", manager.getDefaultConnection());
        manager.setDefaultConnection("sqlite");
        Supplier<String> current = manager::getDefaultConnection;
        assertEquals("pgsql", manager.usingConnection("pgsql", current));
        manager.purge("pgsql");
        assertTrue(manager.getConnections().isEmpty());
    }
}
