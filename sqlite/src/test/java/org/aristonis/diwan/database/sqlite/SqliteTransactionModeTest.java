// --- about start ---
// desc: Tests reading the transaction_mode connection option: unset, stored null, ASCII letter
//   case, and the texts the contracts reader refuses.
// --- about end ---
package org.aristonis.diwan.database.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Optional;
import org.aristonis.diwan.contracts.config.DiwanContractsConfigException;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.aristonis.diwan.database.manager.ConnectionConfig;
import org.junit.jupiter.api.Test;

class SqliteTransactionModeTest {

    private static final String FULL_KEY = "database.connections.main.transaction_mode";

    private static ConnectionConfig config(String mode) {
        return TestConfigs.connection("main",
                TestConfigs.map("driver", "sqlite", "database", "x.db",
                        SqliteTransactionMode.KEY, mode));
    }

    @Test
    void theKeyIsTransactionMode() {
        assertEquals("transaction_mode", SqliteTransactionMode.KEY);
    }

    @Test
    void anUnsetOptionGivesNoMode() {
        ConnectionConfig config = TestConfigs.connection("main",
                TestConfigs.map("driver", "sqlite", "database", "x.db"));

        assertEquals(Optional.empty(), SqliteTransactionMode.from(config));
    }

    @Test
    void aStoredNullGivesNoMode() {
        assertEquals(Optional.empty(), SqliteTransactionMode.from(config(null)));
    }

    @Test
    void eachModeIsReadInAnyAsciiLetterCase() {
        assertEquals(Optional.of(SqliteTransactionMode.DEFERRED),
                SqliteTransactionMode.from(config("Deferred")));
        assertEquals(Optional.of(SqliteTransactionMode.IMMEDIATE),
                SqliteTransactionMode.from(config("IMMEDIATE")));
        assertEquals(Optional.of(SqliteTransactionMode.IMMEDIATE),
                SqliteTransactionMode.from(config("immediate")));
        assertEquals(Optional.of(SqliteTransactionMode.EXCLUSIVE),
                SqliteTransactionMode.from(config("Exclusive")));
    }

    @Test
    void aTextThatIsNotExactlyAModeIsRefusedNamingTheKeyButNotTheValue() {
        String[] texts = {"excluſive", "ımmediate", "exclusive ", "exclusive\n",
            "\texclusive", "+immediate"};
        for (String text : texts) {
            DiwanContractsConfigException failure =
                    assertThrows(DiwanContractsConfigException.class,
                            () -> SqliteTransactionMode.from(config(text)));

            assertEquals(FULL_KEY, failure.context().get("key"));
            TestConfigs.assertNoValue(failure, text);
        }
    }

    @Test
    void anEmptyValueIsRefusedNamingTheKey() {
        DiwanContractsConfigException failure = assertThrows(DiwanContractsConfigException.class,
                () -> SqliteTransactionMode.from(config("")));

        assertEquals(FULL_KEY, failure.context().get("key"));
    }

    @Test
    void aNullConfigIsRefused() {
        assertThrows(NullPointerException.class, () -> SqliteTransactionMode.from(null));
    }
}
