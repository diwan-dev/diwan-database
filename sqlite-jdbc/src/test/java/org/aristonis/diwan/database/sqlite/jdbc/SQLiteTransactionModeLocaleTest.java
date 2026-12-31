// --- about start ---
// desc: Tests that the transaction_mode option is read the same under the Turkish locale, where
//   upper and lower case of i differ from the usual rule.
// outline: SQLiteTransactionModeLocaleTest
// --- about end ---
package org.aristonis.diwan.database.sqlite.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Locale;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.aristonis.diwan.database.manager.ConnectionConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;

/** Changes the default locale, so no other test may run beside it. */
@Isolated
class SQLiteTransactionModeLocaleTest {

    @Test
    void transactionModeIsPassedInAsciiUpperCaseUnderTheTurkishLocale() {
        ConnectionConfig config = TestConfigs.connection("main", TestConfigs.map(
                "driver", "sqlite", "database", "/tmp/z.db", "transaction_mode", "immediate"));
        Locale saved = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));

            assertEquals("jdbc:sqlite:/tmp/z.db?transaction_mode=IMMEDIATE",
                    SQLiteConnector.jdbcUrl(config));
        } finally {
            Locale.setDefault(saved);
        }
    }
}
