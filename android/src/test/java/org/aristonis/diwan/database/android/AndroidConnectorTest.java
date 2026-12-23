// --- about start ---
// desc: Tests that the Android connector builds named connections over the application's helper
//   and passes the set prefix and transaction flags on.
// --- about end ---
package org.aristonis.diwan.database.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.aristonis.diwan.contracts.config.DiwanContractsConfigException;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.TransactionScope;
import org.aristonis.diwan.database.exception.DatabaseConfigException;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.aristonis.diwan.database.manager.ConnectionConfig;
import org.aristonis.diwan.database.manager.DatabaseConfig;
import org.aristonis.diwan.database.manager.DatabaseManager;
import org.aristonis.diwan.database.seeding.Seeding;
import org.aristonis.diwan.database.migrations.Migrator;
import org.aristonis.diwan.database.migrations.Migration;
import org.aristonis.diwan.database.schema.Schema;
import org.aristonis.diwan.database.seeding.SeedContext;
import org.aristonis.diwan.database.seeding.Seeder;
import org.aristonis.diwan.database.sqlite.SQLiteQuery;
import org.aristonis.diwan.database.sqlite.SQLiteSchema;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** The connector builds named connections over the application's helper. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class AndroidConnectorTest {

    private static SQLiteOpenHelper memoryHelper() {
        // A null name gives a private in-memory database.
        return new SQLiteOpenHelper(RuntimeEnvironment.getApplication(), null, null, 1) {
            @Override
            public void onCreate(SQLiteDatabase db) {
            }

            @Override
            public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
            }
        };
    }

    private static DatabaseManager manager(AndroidConnector connector) {
        DatabaseConfig all = TestConfigs.connections("app", Map.of("app", TestConfigs.map("driver", "android")));
        return DatabaseManager.builder().config(all).connector(connector).build();
    }

    private static Migration users() {
        return new Migration() {
            @Override
            public String name() {
                return "2026_01_users";
            }

            @Override
            public void up(Schema schema) {
                schema.create("users", t -> {
                    t.id();
                    t.string("name");
                });
            }

            @Override
            public void down(Schema schema) {
                schema.drop("users");
            }
        };
    }

    private static Seeder seeder() {
        return new Seeder() {
            @Override
            protected void run(SeedContext context) {
                context.query().table("users").insert(Map.of("name", "Ann"));
            }
        };
    }

    @Test
    public void explicitFactoriesMigrateAndSeedThroughTheManager() {
        SQLiteOpenHelper helper = memoryHelper();
        try (DatabaseManager manager = manager(AndroidConnector.of(() -> helper, SQLiteQuery::of, SQLiteSchema::of))) {
            Migrator.of(manager, "app").add(users()).build().run();
            Seeding.run(manager, AndroidConnectorTest::seeder);

            assertEquals(1, manager.query().table("users").count());
        }
    }

    @Test
    public void theHelperIsAskedOnlyWhenTheConnectionIsFirstUsed() {
        AtomicInteger asked = new AtomicInteger();
        SQLiteOpenHelper helper = memoryHelper();
        Supplier<SQLiteOpenHelper> supplier = () -> {
            asked.incrementAndGet();
            return helper;
        };
        try (DatabaseManager manager = manager(AndroidConnector.of(supplier, SQLiteQuery::of, SQLiteSchema::of))) {
            assertEquals(0, asked.get());

            manager.query();
            manager.query();

            assertEquals(1, asked.get());
        }
    }

    @Test
    public void aSetPrefixAndBothFlagsReachTheConnection() {
        SQLiteOpenHelper helper = memoryHelper();
        AndroidConnector connector =
                AndroidConnector.of(() -> helper, SQLiteQuery::of, SQLiteSchema::of);
        ConnectionConfig config = TestConfigs.connection("app", TestConfigs.map(
                "driver", "android", "prefix", "x_",
                "strict_transactions", "false", "thread_bound_transactions", "false"));

        Connection db = connector.connect(config, null);

        assertEquals("x_", db.getTablePrefix());
        // Accepted only with strict mode off, because this scope never binds its thread.
        try (TransactionScope scope = db.beginTransaction()) {
            assertTrue(db.scalar("select 1").isPresent());
            scope.commit();
        }
        // A bound thread would see the depth of its own transaction here.
        int level = db.transaction(tx -> db.transactionLevel());
        assertEquals(0, level);
    }

    @Test
    public void theDriverNameIsAndroid() {
        assertEquals("android", AndroidConnector.of(AndroidConnectorTest::memoryHelper, SQLiteQuery::of, SQLiteSchema::of)
                .driver());
    }

    @Test(expected = NullPointerException.class)
    public void aNullHelperSupplierIsRefused() {
        AndroidConnector.of(null, SQLiteQuery::of, SQLiteSchema::of);
    }

    @Test
    public void aReadSideIsRefusedWithAnErrorNamingTheConnection() {
        AtomicInteger asked = new AtomicInteger();
        Supplier<SQLiteOpenHelper> supplier = () -> {
            asked.incrementAndGet();
            return memoryHelper();
        };
        AndroidConnector connector = AndroidConnector.of(supplier, SQLiteQuery::of, SQLiteSchema::of);
        ConnectionConfig config = TestConfigs.connection("app",
                TestConfigs.map("driver", "android", "read.database", "secret-db"));

        DatabaseConfigException thrown = assertThrows(DatabaseConfigException.class,
                () -> connector.connect(config, null));

        String key = "database.connections.app.read";
        assertEquals(Optional.of(key), thrown.key());
        String message = thrown.getMessage();
        assertTrue(message, message.startsWith(
                "diwan.database.INVALID_CONFIG: Config key [" + key + "] "));
        TestConfigs.assertNoValue(thrown, "secret-db");
        assertEquals(0, asked.get());
    }

    @Test
    public void aGroupUnderAnOptionIsRefused() {
        AndroidConnector connector = AndroidConnector.of(
                AndroidConnectorTest::memoryHelper, SQLiteQuery::of, SQLiteSchema::of);
        ConnectionConfig config = TestConfigs.connection(
                "app", TestConfigs.map("driver", "android", "lock_wait.x", "1"));

        DiwanContractsConfigException thrown = assertThrows(
                DiwanContractsConfigException.class, () -> connector.connect(config, null));

        assertEquals("database.connections.app.lock_wait", thrown.context().get("key"));
    }

    @Test
    public void aConnectionWithoutAReadSideIsBuiltAndAsksTheHelperOnce() {
        AtomicInteger asked = new AtomicInteger();
        Supplier<SQLiteOpenHelper> supplier = () -> {
            asked.incrementAndGet();
            return memoryHelper();
        };
        AndroidConnector connector = AndroidConnector.of(supplier, SQLiteQuery::of, SQLiteSchema::of);
        ConnectionConfig config = TestConfigs.connection("app", TestConfigs.map("driver", "android"));

        connector.connect(config, null);

        assertEquals(1, asked.get());
    }
}
