// --- about start ---
// desc: Serves any database that has no dialect of its own, with the standard JDBC and SQL state
//   rules only.
// outline: INSTANCE, name, capabilities, failures, lockWait, transactionSettings
// --- about end ---
package org.aristonis.diwan.database.jdbc.spi;

import java.sql.SQLException;
import java.util.Collections;
import java.util.Optional;
import java.util.Set;
import org.aristonis.diwan.database.driver.ConstraintDetails;
import org.aristonis.diwan.database.driver.DataReason;
import org.aristonis.diwan.database.driver.DriverCapability;
import org.aristonis.diwan.database.driver.DriverFailureKind;

/**
 * Serves any database that has no dialect of its own.
 *
 * <p>It reports no capability, no lock wait and no transaction settings. The standard SQL state kinds
 * are computed by the adapter for every dialect, so this dialect adds none of its own.
 */
public final class GenericJdbcDialect implements JdbcDialect {

    /** The one instance; the dialect holds no state. */
    public static final GenericJdbcDialect INSTANCE = new GenericJdbcDialect();

    private static final JdbcFailureTranslator TRANSLATOR = new GenericTranslator();

    private GenericJdbcDialect() {
    }

    @Override
    public String name() {
        return "generic";
    }

    @Override
    public Set<DriverCapability> capabilities() {
        return Collections.emptySet();
    }

    @Override
    public JdbcFailureTranslator failures() {
        return TRANSLATOR;
    }

    @Override
    public Optional<JdbcLockWait> lockWait() {
        return Optional.empty();
    }

    @Override
    public Optional<JdbcTransactionSettings> transactionSettings() {
        return Optional.empty();
    }

    private static final class GenericTranslator implements JdbcFailureTranslator {

        @Override
        public void addKinds(SQLException e, Set<DriverFailureKind> kinds) {
            // The standard SQL state kinds are computed for every dialect.
        }

        @Override
        public ConstraintDetails constraint(SQLException e, Set<DriverFailureKind> kinds) {
            return ConstraintDetails.of(null, null, null);
        }

        @Override
        public Optional<DataReason> dataReason(SQLException e) {
            return Optional.empty();
        }

        @Override
        public Optional<String> codeName(int vendorCode) {
            return Optional.empty();
        }
    }
}
