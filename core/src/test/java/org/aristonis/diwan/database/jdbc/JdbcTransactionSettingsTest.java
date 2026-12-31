// --- about start ---
// desc: Tests that the generic dialect of core offers no transaction-setting strategy.
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.aristonis.diwan.database.jdbc.spi.GenericJdbcDialect;
import org.junit.jupiter.api.Test;

class JdbcTransactionSettingsTest {

    @Test
    void theGenericDialectGetsNoStrategy() {
        assertTrue(GenericJdbcDialect.INSTANCE.transactionSettings().isEmpty());
    }
}
