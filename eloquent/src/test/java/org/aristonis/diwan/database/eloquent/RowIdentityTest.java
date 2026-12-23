// --- about start ---
// desc: Tests is() and isNot() by row: connection, table and key.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.aristonis.diwan.database.eloquent.FakeDb.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.aristonis.diwan.database.manager.ConnectionConfig;
import org.aristonis.diwan.database.manager.Connector;
import org.aristonis.diwan.database.manager.DatabaseConfig;
import org.aristonis.diwan.database.manager.DatabaseManager;
import org.aristonis.diwan.database.manager.MigrationLock;
import org.aristonis.diwan.database.query.QueryFactory;
import org.aristonis.diwan.database.schema.Schema;
import org.aristonis.diwan.database.sqlite.jdbc.SQLiteConnector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Two models are the same row when connection, table and key agree. */
// "try": an installed default resolver is closed by try-with-resources and never referenced.
@SuppressWarnings("try")
class RowIdentityTest {

    /** An account of the default connection. */
    static final class Account extends Model {
        static final ModelQuery<Account> QUERY = ModelQuery.of(Account.class, Account::new);

        @Override
        protected List<String> guarded() {
            return Collections.emptyList();
        }

        @Override
        protected boolean timestamps() {
            return false;
        }
    }

    /** The same columns on another table. */
    static final class Archive extends Model {
        static final ModelQuery<Archive> QUERY = ModelQuery.of(Archive.class, Archive::new);
    }

    /** The accounts table, with a class that names the connection {@code tenantB}. */
    static final class TenantAccount extends Model {
        static final ModelQuery<TenantAccount> QUERY =
                ModelQuery.of(TenantAccount.class, TenantAccount::new);

        @Override
        protected String connectionName() {
            return "tenantB";
        }

        @Override
        protected String table() {
            return "accounts";
        }
    }

    /** A price keyed by product and level. */
    static final class Price extends Model {
        static final ModelQuery<Price> QUERY = ModelQuery.of(Price.class, Price::new);

        @Override
        protected List<String> compositeKey() {
            return Arrays.asList("product_id", "level_id");
        }
    }

    /** The SQLite connector, counting the connections it is asked to build. */
    private static final class CountingConnector implements Connector {
        private final SQLiteConnector delegate = new SQLiteConnector();
        final AtomicInteger connects = new AtomicInteger();

        @Override
        public String driver() {
            return delegate.driver();
        }

        @Override
        public Connection connect(ConnectionConfig config, DataSource dataSource) {
            connects.incrementAndGet();
            return delegate.connect(config, dataSource);
        }

        @Override
        public QueryFactory query(Connection connection) {
            return delegate.query(connection);
        }

        @Override
        public Schema schema(Connection connection) {
            return delegate.schema(connection);
        }

        @Override
        public Optional<MigrationLock> lock(ConnectionConfig config, DataSource dataSource) {
            return delegate.lock(config, dataSource);
        }

        @Override
        public void close(Connection connection) {
            delegate.close(connection);
        }
    }

    @TempDir
    Path dir;

    private final CountingConnector connector = new CountingConnector();
    private final FakeDb fake = new FakeDb();
    private DatabaseManager manager;

    @BeforeEach
    void open() {
        DatabaseConfig config = TestConfigs.connections("main", Map.of(
                "main", file("main"),
                "tenantB", file("tenantB")));
        manager = DatabaseManager.builder().config(config).connector(connector).build();
    }

    @AfterEach
    void close() {
        manager.close();
    }

    private Map<String, String> file(String name) {
        String path = dir.resolve(name + ".db").toString();
        return TestConfigs.map("driver", "sqlite", "database", path);
    }

    private void seed(String connection) {
        manager.connection(connection).statement(
                "create table accounts (id integer primary key, name text)");
        manager.query(connection).table("accounts").insert(row("id", 1, "name", connection));
    }

    private <M extends Model> M keyed(M model, Object key) {
        model.setAttribute("id", key);
        return model;
    }

    private Account account(Object key) {
        return keyed(Account.QUERY.on(fake.db).newModel(), key);
    }

    private Price price(Object product, Object level) {
        Price price = Price.QUERY.on(fake.db).newModel();
        price.setAttribute("product_id", product);
        price.setAttribute("level_id", level);
        return price;
    }

    private static void assertSameRow(Model first, Model second) {
        assertTrue(first.is(second));
        assertTrue(second.is(first));
        assertFalse(first.isNot(second));
        assertEquals(RowIdentity.of(first), RowIdentity.of(second));
        assertEquals(RowIdentity.of(first).hashCode(), RowIdentity.of(second).hashCode());
    }

    private static void assertOtherRow(Model first, Model second) {
        assertFalse(first.is(second));
        assertFalse(second.is(first));
        assertTrue(first.isNot(second));
    }

    // ---- connection ----

    @Test
    void rowsOfTwoDatabasesLoadedInBlocksDiffer() {
        seed("main");
        seed("tenantB");
        ModelQuery<Account> accounts = Account.QUERY.using(ConnectionResolver.of(manager));

        Account first = manager.usingConnection("main", () -> accounts.query().findOrFail(1));
        Account second = manager.usingConnection("tenantB", () -> accounts.query().findOrFail(1));

        assertOtherRow(first, second);
        assertNotEquals(RowIdentity.of(first), RowIdentity.of(second));
    }

    @Test
    void aRowReadThroughTheResolverAndInATransactionIsTheSame() {
        seed("main");
        Account resolved = Account.QUERY.using(ConnectionResolver.of(manager)).query()
                .findOrFail(1);

        Account inTransaction = manager.connection("main").transaction(transaction ->
                Account.QUERY.on(manager.query("main").on(transaction)).query().findOrFail(1));

        assertSameRow(resolved, inTransaction);
    }

    @Test
    void theBoundConnectionDecidesOverTheClassName() {
        QueryFactory main = manager.query("main");

        TenantAccount named = keyed(TenantAccount.QUERY.on(main).newModel(), 1);

        assertSameRow(named, keyed(Account.QUERY.on(main).newModel(), 1));
    }

    @Test
    void aRegisteredNameStandsForItsConnection() {
        ConnectionResolver resolver =
                new ConnectionResolver().register("default", manager.query("main"));

        Account registered = keyed(Account.QUERY.using(resolver).newModel(), 1);

        assertSameRow(registered, keyed(Account.QUERY.on(manager.query("main")).newModel(), 1));
    }

    @Test
    void aModelWithoutAResolverIsOnItsClassName() {
        TenantAccount unbound = keyed(new TenantAccount(), 1);

        assertSameRow(unbound, keyed(new TenantAccount(), 1));
        assertOtherRow(unbound, keyed(new Account(), 1));
    }

    @Test
    void comparingBuildsNoConnection() {
        ConnectionResolver resolver = ConnectionResolver.of(manager);
        try (ConnectionResolver.Installation ignored = ConnectionResolver.setDefault(resolver)) {
            Account bound = keyed(Account.QUERY.using(resolver).newModel(), 1);
            assertSameRow(keyed(new Account(), 1), bound);
            assertSameRow(keyed(new Account(), 1), keyed(new Account(), 1));
            assertOtherRow(keyed(new Account(), 1), keyed(new TenantAccount(), 1));
        }

        assertEquals(0, connector.connects.get());
    }

    @Test
    void comparingRunsNoStatement() {
        assertSameRow(account(1), account(1));

        assertTrue(fake.calls.isEmpty());
    }

    @Test
    void aClosedManagerDoesNotFailTheComparison() {
        seed("tenantB");
        ModelQuery<Account> accounts = Account.QUERY.using(ConnectionResolver.of(manager));
        Account loaded = manager.usingConnection("tenantB", () -> accounts.query().findOrFail(1));
        Account unsaved = keyed(accounts.newModel(), 1);
        manager.close();

        assertOtherRow(loaded, unsaved);
        assertSameRow(unsaved, keyed(accounts.newModel(), 1));
        assertSameRow(loaded, keyed(TenantAccount.QUERY.using(ConnectionResolver.of(manager))
                .newModel(), 1));
    }

    @Test
    void anUnknownNameDoesNotFailTheComparison() {
        ConnectionResolver empty = new ConnectionResolver();

        TenantAccount unknown = keyed(TenantAccount.QUERY.using(empty).newModel(), 1);

        assertSameRow(unknown, keyed(TenantAccount.QUERY.using(empty).newModel(), 1));
        assertOtherRow(unknown, keyed(Account.QUERY.using(empty).newModel(), 1));
    }

    // ---- unsaved models ----

    @Test
    void aModelIsItselfBeforeAndAfterTheSave() {
        Account account = Account.QUERY.on(fake.db).newModel();
        assertTrue(account.is(account));
        assertFalse(account.isNot(account));

        account.save();

        assertTrue(account.is(account));
        assertFalse(account.isNot(account));
    }

    @Test
    void twoModelsWithoutAKeyNeverMatch() {
        Account first = Account.QUERY.on(fake.db).newModel();

        assertNull(RowIdentity.of(first));
        assertOtherRow(first, Account.QUERY.on(fake.db).newModel());
        assertOtherRow(first, account(1));
        assertFalse(first.is(null));
    }

    @Test
    void unsavedModelsWithTheSameKeyMatch() {
        assertSameRow(account(5), account(5));
    }

    // ---- keys and tables ----

    @Test
    void wholeNumberKeysCompareByValue() {
        assertSameRow(account(1), account(1L));
    }

    @Test
    void aTextKeyIsNotANumberKey() {
        assertOtherRow(account(1), account("1"));
    }

    @Test
    void zeroIsAKey() {
        assertSameRow(account(0), account(0L));
    }

    @Test
    void decimalKeysOfDifferentScaleDiffer() {
        assertOtherRow(account(new BigDecimal("1.0")), account(new BigDecimal("1.00")));
        assertSameRow(account(new BigDecimal("1.0")), account(new BigDecimal("1.0")));
    }

    @Test
    void compositeKeysCompareByEveryPart() {
        assertSameRow(price(1, 2), price(1L, 2L));
        assertOtherRow(price(1, 2), price(1, 3));
    }

    @Test
    void theSameKeyOnAnotherTableIsAnotherRow() {
        assertOtherRow(account(1), keyed(Archive.QUERY.on(fake.db).newModel(), 1));
    }

    // ---- equals and hashCode of the model ----

    @Test
    void modelsStayEqualByObject() {
        Account first = account(1);

        assertNotEquals(first, account(1));
    }

    @Test
    void aModelPutInASetBeforeTheSaveIsStillFoundAfterIt() {
        Account account = Account.QUERY.on(fake.db).newModel();
        Set<Account> seen = new HashSet<>(Collections.singletonList(account));

        account.save();

        assertTrue(seen.contains(account));
    }
}
