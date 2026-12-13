// --- about start ---
// desc: Tests that reading a database config does not depend on the default locale, using
//   Turkish where upper and lower case of i differ from the usual rule.
// outline: TurkishLocaleConfigTest
// --- about end ---
package org.aristonis.diwan.database.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Locale;
import java.util.Map;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;

@Isolated
class TurkishLocaleConfigTest {

    private static final String P = DatabaseConfig.CONNECTIONS + ".";

    private static void underTurkish(Runnable body) {
        Locale saved = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            body.run();
        } finally {
            Locale.setDefault(saved);
        }
        assertEquals(saved, Locale.getDefault());
    }

    @Test
    void readsTheFlagsInAsciiCaseWhateverTheDefaultLocale() {
        underTurkish(() -> {
            Map<String, String> values = TestConfigs.map(
                    "database.default", "main", P + "main.driver", "sqlite",
                    P + "main.strict_transactions", "TRUE",
                    P + "main.thread_bound_transactions", "False");

            ConnectionConfig main = TestConfigs.config(values).connection("main").get();

            assertTrue(main.strictTransactions());
            assertFalse(main.threadBoundTransactions());
        });
    }

    @Test
    void keepsTheDriverTextAndMatchesTheDefaultNameExactly() {
        underTurkish(() -> {
            Map<String, String> values = TestConfigs.map(
                    "database.default", "main", P + "main.driver", "sqlite");

            DatabaseConfig config = TestConfigs.config(values);

            assertEquals("main", config.defaultConnection());
            assertEquals("sqlite", config.connection("main").get().driver());
        });
    }

    @Test
    void findsAConnectionNamedImmediateByItsExactName() {
        underTurkish(() -> {
            Map<String, String> values = TestConfigs.map(
                    "database.default", "immediate", P + "immediate.driver", "sqlite");

            DatabaseConfig config = TestConfigs.config(values);

            assertTrue(config.connection("immediate").isPresent());
            assertFalse(config.connection("ımmediate").isPresent());
            assertEquals("[immediate]", config.names().toString());
        });
    }

    @Test
    void restoresTheDefaultLocaleAfterTheBodyFails() {
        Locale before = Locale.getDefault();

        try {
            underTurkish(() -> {
                throw new IllegalStateException("probe");
            });
        } catch (IllegalStateException expected) {
            // the restore check below is the point of the test
        }

        assertEquals(before, Locale.getDefault());
    }
}
