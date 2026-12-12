// --- about start ---
// desc: Holds the SQLite rules of the JDBC adapter over the xerial driver: capabilities, script
//   splitting, stored text, the commit by auto-commit switch, lock wait and transaction settings.
// outline: INSTANCE, Provider, name, capabilities, failures, lockWait, transactionSettings,
//   splitScript, storedValue, readsTemporalTypes, commitsBySwitchingAutoCommit
// --- about end ---
package org.aristonis.diwan.database.sqlite.jdbc;

import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.aristonis.diwan.database.driver.DriverCapability;
import org.aristonis.diwan.database.jdbc.spi.JdbcDialect;
import org.aristonis.diwan.database.jdbc.spi.JdbcDialectProvider;
import org.aristonis.diwan.database.jdbc.spi.JdbcFailureTranslator;
import org.aristonis.diwan.database.jdbc.spi.JdbcLockWait;
import org.aristonis.diwan.database.jdbc.spi.JdbcTransactionSettings;
import org.aristonis.diwan.database.jdbc.spi.SqlStates;
import org.aristonis.diwan.database.sqlite.SQLiteScripts;
import org.aristonis.diwan.database.sqlite.SQLiteText;

/**
 * The SQLite rules of the JDBC adapter for the xerial SQLite JDBC driver.
 *
 * <p>The registry of core finds this dialect from the database product name through its
 * {@link Provider}, and {@link SQLiteConnector} passes {@link #INSTANCE} to the connections it opens.
 * The dialect holds no state.
 */
public final class XerialDialect implements JdbcDialect {

    /** The one instance; the dialect holds no state. */
    public static final XerialDialect INSTANCE = new XerialDialect();

    private static final String NAME = "sqlite";
    private static final Set<DriverCapability> CAPABILITIES = Collections.unmodifiableSet(
            EnumSet.of(DriverCapability.SAVEPOINT_RELEASE, DriverCapability.TRANSACTIONAL_DDL));
    private static final JdbcFailureTranslator FAILURES = new XerialFailures();

    private XerialDialect() {
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public Set<DriverCapability> capabilities() {
        return CAPABILITIES;
    }

    @Override
    public JdbcFailureTranslator failures() {
        return FAILURES;
    }

    @Override
    public Optional<JdbcLockWait> lockWait() {
        return Optional.of(SqlitePragmaLockWait.INSTANCE);
    }

    @Override
    public Optional<JdbcTransactionSettings> transactionSettings() {
        return Optional.of(new SqliteQueryOnly());
    }

    /**
     * {@inheritDoc}
     *
     * <p>The SQLite driver runs only the first statement of a string, so a script is split here.
     */
    @Override
    public List<String> splitScript(String sql) {
        return SQLiteScripts.split(sql);
    }

    /**
     * {@inheritDoc}
     *
     * <p>One text for dates and decimals on every SQLite driver, so values sort and compare.
     */
    @Override
    public Object storedValue(Object value) {
        return SQLiteText.toStorage(value);
    }

    /**
     * {@inheritDoc}
     *
     * <p>SQLite keeps dates as text, which is read as stored.
     */
    @Override
    public boolean readsTemporalTypes() {
        return false;
    }

    @Override
    public boolean commitsBySwitchingAutoCommit() {
        return true;
    }

    /**
     * Announces {@link XerialDialect} to the registry of core, which loads it through
     * {@link java.util.ServiceLoader}.
     */
    public static final class Provider implements JdbcDialectProvider {

        /** Creates the provider; the service loader calls this constructor. */
        public Provider() {
        }

        @Override
        public boolean supports(String foldedProductName) {
            return SqlStates.isSqliteName(foldedProductName);
        }

        @Override
        public JdbcDialect dialect() {
            return INSTANCE;
        }
    }
}
