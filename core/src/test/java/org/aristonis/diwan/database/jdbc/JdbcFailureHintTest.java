// --- about start ---
// desc: Tests the hint a failure translator adds to a translated failure for a SQL state.
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.sql.SQLException;
import java.util.Optional;
import java.util.Set;
import org.aristonis.diwan.database.driver.ConstraintDetails;
import org.aristonis.diwan.database.driver.DataReason;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.aristonis.diwan.database.jdbc.spi.GenericJdbcDialect;
import org.aristonis.diwan.database.jdbc.spi.JdbcFailureTranslator;
import org.junit.jupiter.api.Test;

class JdbcFailureHintTest {

    private static final String HINT = " Run it outside a transaction.";

    private static final JdbcFailureTranslator GENERIC = GenericJdbcDialect.INSTANCE.failures();

    /** The generic rules plus a hint for one state. */
    private static JdbcFailureTranslator hintingOn(String hintedState) {
        return new JdbcFailureTranslator() {
            @Override
            public void addKinds(SQLException e, Set<DriverFailureKind> kinds) {
                GENERIC.addKinds(e, kinds);
            }

            @Override
            public ConstraintDetails constraint(SQLException e, Set<DriverFailureKind> kinds) {
                return GENERIC.constraint(e, kinds);
            }

            @Override
            public Optional<DataReason> dataReason(SQLException e) {
                return GENERIC.dataReason(e);
            }

            @Override
            public Optional<String> codeName(int vendorCode) {
                return GENERIC.codeName(vendorCode);
            }

            @Override
            public Optional<String> hint(String sqlState) {
                return hintedState.equals(sqlState) ? Optional.of(HINT) : Optional.empty();
            }
        };
    }

    @Test
    void theDefaultTranslatorGivesNoHintForAnyState() {
        assertFalse(GENERIC.hint("25001").isPresent());
        assertFalse(GENERIC.hint(null).isPresent());
    }

    @Test
    void aTranslatedFailureCarriesTheHintOfItsSqlState() {
        DriverException failure = JdbcFailures.translateWith(new SQLException("raw", "25001", 0), hintingOn("25001"));

        assertEquals(HINT, failure.hint().orElseThrow());
    }

    @Test
    void aTranslatedFailureOfAnotherStateHasNoHint() {
        DriverException failure = JdbcFailures.translateWith(new SQLException("raw", "23505", 0), hintingOn("25001"));

        assertFalse(failure.hint().isPresent());
    }

    @Test
    void aFailureWithoutSqlStateHasNoHint() {
        DriverException failure = JdbcFailures.translateWith(new SQLException("raw"), hintingOn("25001"));

        assertFalse(failure.hint().isPresent());
    }
}
