// --- about start ---
// desc: Tests the Android migration lock: a lock file for a file database, none for an in-memory
//   one.
// --- about end ---
package org.aristonis.diwan.database.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.io.File;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.aristonis.diwan.contracts.config.DiwanContractsConfigException;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.exception.DatabaseConfigException;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.aristonis.diwan.database.manager.ConnectionConfig;
import org.aristonis.diwan.database.manager.MigrationLock;
import org.aristonis.diwan.database.migrations.Migration;
import org.aristonis.diwan.database.migrations.Migrator;
import org.aristonis.diwan.database.schema.Schema;
import org.aristonis.diwan.database.sqlite.FileMigrationLock;
import org.aristonis.diwan.database.sqlite.SQLiteQuery;
import org.aristonis.diwan.database.sqlite.SQLiteSchema;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** The Android connector's migration lock: a lock file beside a file database, none for an in-memory one. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class AndroidMigrationLockTest {

    private static final String DATABASE_NAME = "lock.db";

    private static SQLiteOpenHelper helper(String name) {
        return new SQLiteOpenHelper(RuntimeEnvironment.getApplication(), name, null, 1) {
            @Override
            public void onCreate(SQLiteDatabase db) {
            }

            @Override
            public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
            }
        };
    }

    private static ConnectionConfig config(String lockWait) {
        return TestConfigs.connection("app", TestConfigs.map("driver", "android", "lock_wait", lockWait));
    }

    private static AndroidConnector connector(SQLiteOpenHelper helper) {
        return AndroidConnector.of(() -> helper, SQLiteQuery::of, SQLiteSchema::of);
    }

    private static Migration probe(Runnable duringUp) {
        return new Migration() {
            @Override
            public String name() {
                return "2026_01_probe";
            }

            @Override
            public void up(Schema schema) {
                duringUp.run();
            }

            @Override
            public void down(Schema schema) {
            }
        };
    }

    @Test
    public void fileDatabaseHasALockFileHeldDuringARun() {
        SQLiteOpenHelper helper = helper(DATABASE_NAME);
        AndroidConnector connector = connector(helper);
        Connection db = connector.connect(config(null), null);
        MigrationLock lock = connector.lock(config(null), null).get();
        File database = RuntimeEnvironment.getApplication().getDatabasePath(DATABASE_NAME);
        File lockFile = new File(database.getPath() + ".migrate.lock");
        AtomicBoolean isLockFilePresent = new AtomicBoolean();
        AtomicReference<RuntimeException> second = new AtomicReference<>();
        Migration migration = probe(() -> {
            isLockFilePresent.set(lockFile.exists());
            try {
                new FileMigrationLock(() -> database, 0, TimeUnit.MILLISECONDS).acquire();
            } catch (DiwanDatabaseException e) {
                second.set(e);
            }
        });

        Migrator.builder(SQLiteSchema.of(db)).add(migration).lock(lock).build().run();

        assertTrue("the lock file exists during the run", isLockFilePresent.get());
        assertTrue("a second holder is refused", second.get() != null);
        assertTrue(second.get().getMessage(), second.get().getMessage().contains(".migrate.lock"));
        assertTrue("the lock file stays", lockFile.exists());
        helper.close();
    }

    @Test
    public void lockIsFreeAfterTheRun() {
        SQLiteOpenHelper helper = helper(DATABASE_NAME);
        AndroidConnector connector = connector(helper);
        Connection db = connector.connect(config("1000"), null);
        MigrationLock lock = connector.lock(config("1000"), null).get();
        Migrator.builder(SQLiteSchema.of(db)).add(probe(() -> { })).lock(lock).build().run();
        File database = RuntimeEnvironment.getApplication().getDatabasePath(DATABASE_NAME);

        FileMigrationLock again = new FileMigrationLock(() -> database, 0, TimeUnit.MILLISECONDS);
        again.acquire();
        again.release();

        helper.close();
    }

    // Runs acquire() aside, so a wait that is far too long fails the test instead of stalling it.
    private static Thread acquiring(
            MigrationLock lock, AtomicReference<RuntimeException> failure) {
        Thread thread = new Thread(() -> {
            try {
                lock.acquire();
                lock.release();
            } catch (RuntimeException e) {
                failure.set(e);
            }
        });
        thread.setDaemon(true);
        thread.start();
        return thread;
    }

    private static FileMigrationLock holder(SQLiteOpenHelper helper) {
        File database = new File(helper.getReadableDatabase().getPath());
        FileMigrationLock holder = new FileMigrationLock(() -> database);
        holder.acquire();
        return holder;
    }

    @Test
    public void withoutLockWaitTheLockKeepsItsOwnWait() throws InterruptedException {
        SQLiteOpenHelper helper = helper(DATABASE_NAME);
        MigrationLock lock = connector(helper).lock(config(null), null).get();
        FileMigrationLock holder = holder(helper);
        AtomicReference<RuntimeException> failure = new AtomicReference<>();

        Thread waiter = acquiring(lock, failure);
        waiter.join(1_000);
        boolean isStillWaiting = waiter.isAlive();
        holder.release();
        waiter.join(10_000);

        assertTrue("still waiting while the file is held", isStillWaiting);
        assertFalse("took the lock once it was free", waiter.isAlive());
        assertEquals(null, failure.get());
        helper.close();
    }

    @Test
    public void lockWaitIsTheLockWaitInMilliseconds() throws InterruptedException {
        SQLiteOpenHelper helper = helper(DATABASE_NAME);
        MigrationLock lock = connector(helper).lock(config("100"), null).get();
        FileMigrationLock holder = holder(helper);
        AtomicReference<RuntimeException> failure = new AtomicReference<>();

        Thread waiter = acquiring(lock, failure);
        waiter.join(10_000);
        boolean isStillWaiting = waiter.isAlive();
        holder.release();

        assertFalse("gave up after 100 milliseconds", isStillWaiting);
        assertEquals(DiwanDatabaseErrorCode.MIGRATION_LOCK_TIMEOUT,
                ((DiwanDatabaseException) failure.get()).errorCode());
        helper.close();
    }

    @Test
    public void lockWaitOutOfRangeNamesTheFullKeyButNotTheValue() {
        AndroidConnector connector = connector(helper(DATABASE_NAME));
        ConnectionConfig config = config("-7777");
        String key = "database.connections.app.lock_wait";

        DatabaseConfigException fromConnect =
                assertThrows(DatabaseConfigException.class, () -> connector.connect(config, null));
        DatabaseConfigException fromLock =
                assertThrows(DatabaseConfigException.class, () -> connector.lock(config, null));

        for (DatabaseConfigException e : new DatabaseConfigException[] {fromConnect, fromLock}) {
            assertEquals(Optional.of(key), e.key());
            assertTrue(e.getMessage(), e.getMessage().startsWith(
                "diwan.database.INVALID_CONFIG: Config key [" + key + "] "));
            TestConfigs.assertNoValue(e, "-7777");
        }
    }

    @Test
    public void helperWithoutADatabaseNameHasNoLock() {
        AndroidConnector connector = connector(helper(null));

        assertFalse(connector.lock(config(null), null).isPresent());
        assertEquals("no lock for an in-memory helper, with a lock_wait too", false,
                connector.lock(config("2000"), null).isPresent());
    }

    @Test
    public void badLockWaitIsRefusedWhenTheLockIsBuilt() {
        AndroidConnector connector = connector(helper(DATABASE_NAME));

        assertThrows(DiwanContractsConfigException.class,
                () -> connector.lock(config("soon"), null));
    }
}
