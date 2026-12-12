// --- about start ---
// desc: Tests reading the transaction_mode connection option: unset, any case, surrounding
//   spaces, the default locale and an unknown value.
// --- about end ---
package org.aristonis.diwan.database.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Locale;
import java.util.Optional;
import org.aristonis.diwan.database.exception.DatabaseConfigException;
import org.aristonis.diwan.database.manager.ConnectionConfig;
import org.junit.jupiter.api.Test;

class SqliteTransactionModeTest {

    private static ConnectionConfig config(String mode) {
        ConnectionConfig.Builder builder = ConnectionConfig.builder("main").driver("sqlite")
                .database("x.db");
        if (mode != null) {
            builder.option(SqliteTransactionMode.KEY, mode);
        }
        return builder.build();
    }

    @Test
    void theKeyIsTransactionMode() {
        assertEquals("transaction_mode", SqliteTransactionMode.KEY);
    }

    @Test
    void anUnsetOptionGivesNoMode() {
        assertFalse(SqliteTransactionMode.from(config(null)).isPresent());
    }

    @Test
    void eachModeIsReadInAnyCaseAndWithSurroundingSpaces() {
        assertEquals(Optional.of(SqliteTransactionMode.DEFERRED),
                SqliteTransactionMode.from(config("deferred")));
        assertEquals(Optional.of(SqliteTransactionMode.IMMEDIATE),
                SqliteTransactionMode.from(config(" IMMEDIATE ")));
        assertEquals(Optional.of(SqliteTransactionMode.EXCLUSIVE),
                SqliteTransactionMode.from(config("Exclusive")));
    }

    @Test
    void theDefaultLocaleDoesNotChangeTheReading() {
        Locale saved = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));

            assertEquals(Optional.of(SqliteTransactionMode.IMMEDIATE),
                    SqliteTransactionMode.from(config("immediate")));
            assertEquals(Optional.of(SqliteTransactionMode.DEFERRED),
                    SqliteTransactionMode.from(config("DEFERRED")));
        } finally {
            Locale.setDefault(saved);
        }
    }

    @Test
    void anUnknownValueIsRefusedNamingTheConnectionAndKeyButNotTheValue() {
        DatabaseConfigException failure = assertThrows(DatabaseConfigException.class,
                () -> SqliteTransactionMode.from(config("eager")));

        assertEquals("diwan.database.INVALID_CONFIG: Connection [main] option transaction_mode must be one "
                + "of deferred, immediate, exclusive", failure.getMessage());
        assertEquals(Optional.of("main"), failure.connection());
        assertEquals(Optional.of("transaction_mode"), failure.key());
    }

    @Test
    void aNullConfigIsRefused() {
        assertThrows(NullPointerException.class, () -> SqliteTransactionMode.from(null));
    }
}
