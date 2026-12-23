// --- about start ---
// desc: A loaded or inserted model stays on its connection after the default changes.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.aristonis.diwan.database.eloquent.FakeDb.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.exception.UniqueConstraintViolationException;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.aristonis.diwan.database.manager.DatabaseConfig;
import org.aristonis.diwan.database.manager.DatabaseManager;
import org.aristonis.diwan.database.query.QueryCursor;
import org.aristonis.diwan.database.query.QueryFactory;
import org.aristonis.diwan.database.sqlite.jdbc.SQLiteConnector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** A model stays on the connection it was loaded from or inserted into. */
// "try": an installed default resolver is closed by try-with-resources and never referenced.
@SuppressWarnings("try")
class KeptConnectionTest {

    private static final String MAIN_SEED = "1:main-one:10";
    private static final String TENANT_SEED = "1:tenant-one:20";

    /** An account of the default connection; some names make its hooks veto or fail. */
    static final class Account extends Model {
        static final ModelQuery<Account> QUERY = ModelQuery.of(Account.class, Account::new);
        QueryFactory seenOnRetrieve;

        @Override
        protected List<String> guarded() {
            return Collections.emptyList();
        }

        @Override
        protected boolean timestamps() {
            return false;
        }

        @Override
        protected void retrieved() {
            seenOnRetrieve = getQueryFactory();
        }

        @Override
        protected boolean creating() {
            return !"veto".equals(getAttribute("name"));
        }

        @Override
        protected void created() {
            if ("explode".equals(getAttribute("name"))) {
                throw new IllegalStateException("created failed");
            }
        }
    }

    /** An account whose class always names the main connection. */
    static final class Ledger extends Model {
        static final ModelQuery<Ledger> QUERY = ModelQuery.of(Ledger.class, Ledger::new);

        @Override
        protected String connectionName() {
            return "main";
        }

        @Override
        protected String table() {
            return "accounts";
        }

        @Override
        protected boolean timestamps() {
            return false;
        }
    }

    /** A soft-deleting account. */
    static final class Archive extends Model {
        static final ModelQuery<Archive> QUERY = ModelQuery.of(Archive.class, Archive::new);

        @Override
        protected String table() {
            return "accounts";
        }

        @Override
        protected boolean timestamps() {
            return false;
        }

        @Override
        protected boolean softDeletes() {
            return true;
        }
    }

    /** Where a model finds its resolver: bound to the entry, or the process default. */
    enum Lookup {
        OWN_RESOLVER, DEFAULT_RESOLVER
    }

    @TempDir
    Path dir;

    private DatabaseManager manager;

    @BeforeEach
    void open() {
        DatabaseConfig config = TestConfigs.connections("main", Map.of(
                "main", file("main"),
                "tenantB", file("tenantB")));
        manager = DatabaseManager.builder().config(config)
                .connector(new SQLiteConnector()).build();
        seed("main", "main-one", 10);
        seed("tenantB", "tenant-one", 20);
    }

    @AfterEach
    void close() {
        Account.QUERY.events().forget();
        manager.close();
    }

    private Map<String, String> file(String name) {
        String path = dir.resolve(name + ".db").toString();
        return TestConfigs.map("driver", "sqlite", "database", path);
    }

    private void seed(String connection, String name, int balance) {
        manager.connection(connection).statement(
                "create table accounts (id integer primary key autoincrement, name text unique,"
                        + " balance integer, deleted_at text)");
        manager.query(connection).table("accounts").insert(row("name", name, "balance", balance));
    }

    private void with(Lookup lookup, Consumer<ModelQuery<Account>> body) {
        ConnectionResolver resolver = ConnectionResolver.of(manager);
        if (lookup == Lookup.OWN_RESOLVER) {
            body.accept(Account.QUERY.using(resolver));
            return;
        }
        try (ConnectionResolver.Installation ignored = ConnectionResolver.setDefault(resolver)) {
            body.accept(Account.QUERY);
        }
    }

    private <R> R inTenant(Supplier<R> work) {
        return manager.usingConnection("tenantB", work);
    }

    private List<String> stored(String connection) {
        List<String> rows = new ArrayList<>();
        for (Map<String, Object> found : manager.connection(connection)
                .select("select id, name, balance from accounts order by id").toMaps()) {
            rows.add(found.get("id") + ":" + found.get("name") + ":" + found.get("balance"));
        }
        return rows;
    }

    private void assertMain(String... rows) {
        assertEquals(Arrays.asList(rows), stored("main"), "main");
    }

    private void assertTenant(String... rows) {
        assertEquals(Arrays.asList(rows), stored("tenantB"), "tenantB");
    }

    // ---- loaded models ----

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void aModelLoadedInTheBlockIsSavedThereAfterTheBlock(Lookup lookup) {
        with(lookup, accounts -> {
            Account account = inTenant(() -> accounts.query().findOrFail(1));

            account.forceFill(row("name", "renamed")).save();

            assertMain(MAIN_SEED);
            assertTenant("1:renamed:20");
        });
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void aModelLoadedInTheBlockIsDeletedThereAfterTheBlock(Lookup lookup) {
        with(lookup, accounts -> {
            Account account = inTenant(() -> accounts.query().findOrFail(1));

            account.delete();

            assertMain(MAIN_SEED);
            assertTenant();
        });
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void incrementRefreshAndFreshUseTheConnectionTheModelWasLoadedFrom(Lookup lookup) {
        with(lookup, accounts -> {
            Account account = inTenant(() -> accounts.query().findOrFail(1));

            account.increment("balance");
            assertMain(MAIN_SEED);
            assertTenant("1:tenant-one:21");

            account.refresh();
            Account fresh = account.<Account>fresh().orElseThrow(AssertionError::new);
            assertEquals("tenant-one", account.getAttribute("name"));
            assertEquals("tenant-one", fresh.getAttribute("name"));

            fresh.forceFill(row("name", "again")).save();
            assertMain(MAIN_SEED);
            assertTenant("1:again:21");
        });
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void aModelLoadedOnMainStaysOnMainWhenSavedInsideATenantBlock(Lookup lookup) {
        with(lookup, accounts -> {
            Account account = accounts.query().findOrFail(1);

            manager.usingConnection("tenantB", () -> {
                account.forceFill(row("name", "renamed")).save();
            });

            assertMain("1:renamed:10");
            assertTenant(TENANT_SEED);
        });
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void aModelMovedToAnotherThreadKeepsItsConnectionAndANewOneFollowsThatThread(Lookup lookup) {
        with(lookup, accounts -> {
            ExecutorService first = Executors.newSingleThreadExecutor();
            ExecutorService second = Executors.newSingleThreadExecutor();
            try {
                Account account = CompletableFuture
                        .supplyAsync(() -> inTenant(() -> accounts.query().findOrFail(1)), first)
                        .join();

                CompletableFuture.runAsync(() -> manager.usingConnection("main", () -> {
                    account.forceFill(row("name", "renamed")).save();
                    accounts.newModel().forceFill(row("name", "added", "balance", 1)).save();
                }), second).join();

                assertMain(MAIN_SEED, "2:added:1");
                assertTenant("1:renamed:20");
            } finally {
                first.shutdown();
                second.shutdown();
            }
        });
    }

    @Test
    void softDeleteAndRestoreAfterTheBlockRunOnTheLoadedConnection() {
        with(Lookup.DEFAULT_RESOLVER, accounts -> {
            Archive archive = inTenant(() -> Archive.QUERY.query().findOrFail(1));

            archive.delete();
            assertEquals(Arrays.asList(0, 1), Arrays.asList(trashed("main"), trashed("tenantB")));

            archive.restore();
            assertEquals(Arrays.asList(0, 0), Arrays.asList(trashed("main"), trashed("tenantB")));
        });
    }

    private int trashed(String connection) {
        return manager.connection(connection)
                .select("select id from accounts where deleted_at is not null").toMaps().size();
    }

    // ---- queries built inside the block ----

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void aQueryBuiltInTheBlockAndRunOutsideLoadsFromAndSavesToTheBlockConnection(Lookup lookup) {
        with(lookup, accounts -> {
            EloquentBuilder<Account> query = inTenant(() -> accounts.query());

            Account account = query.get().get(0);
            assertSame(manager.query("tenantB"), account.seenOnRetrieve);
            account.forceFill(row("name", "renamed")).save();

            assertMain(MAIN_SEED);
            assertTenant("1:renamed:20");
        });
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void createOnAQueryBuiltInTheBlockInsertsIntoTheBlockConnection(Lookup lookup) {
        with(lookup, accounts -> {
            EloquentBuilder<Account> query = inTenant(() -> accounts.query());

            Account created = query.create(row("name", "added", "balance", 1));
            created.forceFill(row("name", "renamed")).save();

            assertMain(MAIN_SEED);
            assertTenant(TENANT_SEED, "2:renamed:1");
        });
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void firstOrCreateAndUpdateOrCreateWriteToTheQueryConnection(Lookup lookup) {
        with(lookup, accounts -> {
            EloquentBuilder<Account> query = inTenant(() -> accounts.query());

            query.firstOrCreate(row("name", "added"), row("balance", 1));
            query.updateOrCreate(row("name", "other"), row("balance", 2));

            assertMain(MAIN_SEED);
            assertTenant(TENANT_SEED, "2:added:1", "3:other:2");
        });
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void unsavedModelsFromAQueryBuiltInTheBlockFollowTheDefaultWhenSaved(Lookup lookup) {
        with(lookup, accounts -> {
            EloquentBuilder<Account> query = inTenant(() -> accounts.query());

            query.make(row("name", "made", "balance", 1)).save();
            query.firstOrNew(row("name", "first"), row("balance", 2)).save();
            query.findOrNew(99).forceFill(row("name", "found", "balance", 3)).save();
            Account fresh = inTenant(() -> accounts.newModel());
            fresh.forceFill(row("name", "new", "balance", 4)).save();

            assertMain(MAIN_SEED, "2:made:1", "3:first:2", "4:found:3", "5:new:4");
            assertTenant(TENANT_SEED);
        });
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void chunkedLazyAndCursorModelsAreSavedOnTheQueryConnection(Lookup lookup) {
        with(lookup, accounts -> {
            EloquentBuilder<Account> query = inTenant(() -> accounts.query());
            List<Account> loaded = new ArrayList<>();

            query.chunk(1, models -> {
                models.forEach(loaded::add);
                return true;
            });
            query.lazy(1).forEach(loaded::add);
            try (QueryCursor<Account> cursor = query.cursor()) {
                cursor.forEach(loaded::add);
            }

            assertEquals(3, loaded.size());
            for (int i = 0; i < loaded.size(); i++) {
                loaded.get(i).forceFill(row("balance", 30 + i)).save();
                assertMain(MAIN_SEED);
                assertTenant("1:tenant-one:" + (30 + i));
            }
        });
    }

    // ---- inserting ----

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void aModelInsertedInTheBlockIsUpdatedThereAfterTheBlock(Lookup lookup) {
        with(lookup, accounts -> {
            Account account = accounts.newModel();
            account.forceFill(row("name", "added", "balance", 1));
            inTenant(() -> account.save());

            account.forceFill(row("name", "renamed")).save();

            assertMain(MAIN_SEED);
            assertTenant(TENANT_SEED, "2:renamed:1");
        });
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void aModelSavedOrFailedInTheBlockIsUpdatedThereAfterTheBlock(Lookup lookup) {
        with(lookup, accounts -> {
            Account account = accounts.newModel();
            account.forceFill(row("name", "added", "balance", 1));
            inTenant(() -> account.saveOrFail());

            account.forceFill(row("name", "renamed")).save();

            assertMain(MAIN_SEED);
            assertTenant(TENANT_SEED, "2:renamed:1");
        });
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void aListenerThatChangesTheDefaultMovesTheInsertAndTheKeptConnectionTogether(Lookup lookup) {
        with(lookup, accounts -> {
            Account.QUERY.events().creating(creating -> {
                manager.setDefaultConnection("tenantB");
                return true;
            });
            Account account = accounts.newModel();
            account.forceFill(row("name", "added", "balance", 1)).save();
            Account.QUERY.events().forget();
            manager.setDefaultConnection("main");

            account.forceFill(row("name", "renamed")).save();

            assertMain(MAIN_SEED);
            assertTenant(TENANT_SEED, "2:renamed:1");
        });
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void aRefusedInsertKeepsNoConnection(Lookup lookup) {
        with(lookup, accounts -> {
            Account account = accounts.newModel();
            account.forceFill(row("name", "tenant-one", "balance", 1));
            assertThrows(UniqueConstraintViolationException.class,
                    () -> inTenant(() -> account.save()));

            account.save();

            assertMain(MAIN_SEED, "2:tenant-one:1");
            assertTenant(TENANT_SEED);
        });
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void aVetoedInsertKeepsNoConnection(Lookup lookup) {
        with(lookup, accounts -> {
            Account account = accounts.newModel();
            account.forceFill(row("name", "veto", "balance", 1));
            boolean saved = inTenant(() -> account.save());
            assertFalse(saved);

            account.forceFill(row("name", "added")).save();

            assertMain(MAIN_SEED, "2:added:1");
            assertTenant(TENANT_SEED);
        });
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void aCreateVetoedOnAQueryBuiltInTheBlockKeepsNoConnection(Lookup lookup) {
        with(lookup, accounts -> {
            EloquentBuilder<Account> query = inTenant(() -> accounts.query());
            Account account = query.create(row("name", "veto", "balance", 1));

            account.forceFill(row("name", "added")).save();

            assertMain(MAIN_SEED, "2:added:1");
            assertTenant(TENANT_SEED);
        });
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void aRolledBackSaveOrFailKeepsNoConnection(Lookup lookup) {
        with(lookup, accounts -> {
            Account account = accounts.newModel();
            account.forceFill(row("name", "explode", "balance", 1));
            assertThrows(IllegalStateException.class, () -> inTenant(() -> account.saveOrFail()));
            assertTenant(TENANT_SEED);

            account.forceFill(row("name", "added")).save();

            assertMain(MAIN_SEED, "2:added:1");
            assertTenant(TENANT_SEED);
        });
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void aFailingAfterCommitListenerLeavesTheModelOnTheCommittedConnection(Lookup lookup) {
        with(lookup, accounts -> {
            Account.QUERY.events().afterCommit().saved(saved -> {
                throw new IllegalStateException("listener failed");
            });
            Account account = accounts.newModel();
            account.forceFill(row("name", "added", "balance", 1));
            assertThrows(IllegalStateException.class, () -> inTenant(() -> account.saveOrFail()));
            Account.QUERY.events().forget();

            account.forceFill(row("name", "renamed")).save();

            assertMain(MAIN_SEED);
            assertTenant(TENANT_SEED, "2:renamed:1");
        });
    }

    // ---- copies, rebinding and resolver changes ----

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void aReplicaIsSavedOnTheConnectionOfItsSource(Lookup lookup) {
        with(lookup, accounts -> {
            Account account = inTenant(() -> accounts.query().findOrFail(1));

            Account replica = account.replicate();
            replica.forceFill(row("name", "copy")).save();

            assertMain(MAIN_SEED);
            assertTenant(TENANT_SEED, "2:copy:20");
        });
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void aBoundFactoryWinsOverTheKeptConnection(Lookup lookup) {
        with(lookup, accounts -> {
            Account account = inTenant(() -> accounts.query().findOrFail(1));
            account.setConnection(manager.query("main"));

            account.forceFill(row("name", "renamed")).save();

            assertMain("1:renamed:10");
            assertTenant(TENANT_SEED);
        });
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void changingTheDefaultDoesNotMoveALoadedModel(Lookup lookup) {
        with(lookup, accounts -> {
            Account account = accounts.query().findOrFail(1);
            manager.setDefaultConnection("tenantB");

            account.forceFill(row("name", "renamed")).save();

            assertMain("1:renamed:10");
            assertTenant(TENANT_SEED);
        });
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void aPurgedConnectionIsReachedAgainByName(Lookup lookup) {
        with(lookup, accounts -> {
            Account account = inTenant(() -> accounts.query().findOrFail(1));
            manager.purge("tenantB");

            account.forceFill(row("name", "renamed")).save();

            assertMain(MAIN_SEED);
            assertTenant("1:renamed:20");
        });
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void aClassNamingItsOwnConnectionStaysOnIt(Lookup lookup) {
        ConnectionResolver resolver = ConnectionResolver.of(manager);
        try (ConnectionResolver.Installation ignored = ConnectionResolver.setDefault(resolver)) {
            ModelQuery<Ledger> ledgers =
                    lookup == Lookup.OWN_RESOLVER ? Ledger.QUERY.using(resolver) : Ledger.QUERY;
            Ledger ledger = inTenant(() -> ledgers.query().findOrFail(1));

            manager.usingConnection("tenantB", () -> {
                ledger.forceFill(row("name", "renamed")).save();
            });

            assertMain("1:renamed:10");
            assertTenant(TENANT_SEED);
        }
    }

    @Test
    void aDefaultResolverWithoutTheKeptNameRefusesInsteadOfWritingElsewhere() {
        with(Lookup.DEFAULT_RESOLVER, accounts -> {
            Account account = inTenant(() -> accounts.query().findOrFail(1));
            account.forceFill(row("name", "renamed"));
            ConnectionResolver other =
                    new ConnectionResolver().register("default", manager.query("main"));

            try (ConnectionResolver.Installation ignored = ConnectionResolver.setDefault(other)) {
                DiwanDatabaseException refused =
                        assertThrows(DiwanDatabaseException.class, account::save);

                assertEquals(DiwanDatabaseErrorCode.UNKNOWN_CONNECTION, refused.errorCode());
            }
            assertMain(MAIN_SEED);
            assertTenant(TENANT_SEED);
        });
    }
}
