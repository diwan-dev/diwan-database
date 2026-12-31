// --- about start ---
// desc: Tests that a lock wait sets the busy timeout for one transaction and restores it after.
// --- about end ---
package org.aristonis.diwan.database.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.time.Duration;
import org.aristonis.diwan.contracts.config.DiwanContractsConfigException;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.TransactionOptions;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.aristonis.diwan.database.manager.ConnectionConfig;
import org.aristonis.diwan.database.sqlite.SQLiteQuery;
import org.aristonis.diwan.database.sqlite.SQLiteSchema;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** A lock wait sets {@code PRAGMA busy_timeout} for one transaction, and the connection option sets it for all. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class AndroidLockWaitTest {

    private static SQLiteOpenHelper memoryHelper() {
        return new SQLiteOpenHelper(RuntimeEnvironment.getApplication(), null, null, 1) {
            @Override
            public void onCreate(SQLiteDatabase db) {
            }

            @Override
            public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
            }
        };
    }

    private static ConnectionConfig config(String lockWait) {
        return TestConfigs.connection("app",
                TestConfigs.map("driver", "android", "lock_wait", lockWait));
    }

    private static Connection connect(ConnectionConfig config) {
        AndroidConnector connector = AndroidConnector.of(AndroidLockWaitTest::memoryHelper,
                SQLiteQuery::of, SQLiteSchema::of);
        return connector.connect(config, null);
    }

    private static Connection connect(String lockWait) {
        return connect(config(lockWait));
    }

    private static long busyTimeout(Connection connection) {
        return ((Number) connection.scalar("pragma busy_timeout").get()).longValue();
    }

    @Test
    public void busyTimeoutIsSetInsideAndRestoredAfterCommit() {
        Connection db = connect((String) null);
        long before = busyTimeout(db);

        long inside = db.transaction(tx -> busyTimeout(tx), TransactionOptions.lockWait(Duration.ofMillis(1234)));

        assertEquals("inside the transaction", 1234L, inside);
        assertEquals("after commit", before, busyTimeout(db));
    }

    @Test
    public void busyTimeoutIsRestoredAfterAThrowingCallback() {
        Connection db = connect((String) null);
        long before = busyTimeout(db);

        assertThrows(IllegalStateException.class, () -> db.transaction(tx -> {
            throw new IllegalStateException("boom");
        }, TransactionOptions.lockWait(Duration.ofMillis(1234))));

        assertEquals("after rollback", before, busyTimeout(db));
    }

    @Test
    public void statementLockWaitIsRefusedWithTheSqliteMessage() {
        Connection db = connect((String) null);
        DiwanDatabaseException e = assertThrows(DiwanDatabaseException.class,
                () -> AndroidSqliteDriver.of(memoryHelper()).open().statementLockWait(100));
        assertEquals(DiwanDatabaseErrorCode.UNSUPPORTED_BY_DRIVER, e.errorCode());

        assertTrue(e.getMessage(), e.getMessage().contains("not supported by SQLite"));
        assertEquals("the connection still works", 1L, ((Number) db.scalar("select 1").get()).longValue());
    }

    @Test
    public void exactDecimalDigitsIsFifteen() {
        assertEquals("driver", 15, AndroidSqliteDriver.of(memoryHelper()).exactDecimalDigits().getAsInt());
        assertEquals("session", 15, AndroidSqliteDriver.of(memoryHelper()).open().exactDecimalDigits().getAsInt());
    }

    @Test
    public void lockWaitOptionSetsTheBusyTimeoutOnOpenInMilliseconds() {
        assertEquals(5000L, busyTimeout(connect("5000")));
        assertEquals(250L, busyTimeout(connect("250")));
    }

    @Test
    public void noLockWaitSetsNoBusyTimeoutPragma() {
        Context context = RuntimeEnvironment.getApplication();
        SQLiteOpenHelper helper = new SQLiteOpenHelper(context, null, null, 1) {
            @Override
            public void onCreate(SQLiteDatabase db) {
            }

            @Override
            public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
            }

            @Override
            public void onOpen(SQLiteDatabase db) {
                // A wait of the helper's own: it survives only if the connector runs no pragma.
                AndroidSqliteSession.writeBusyTimeout(db, 4321L);
            }
        };
        AndroidConnector connector =
                AndroidConnector.of(() -> helper, SQLiteQuery::of, SQLiteSchema::of);

        Connection db = connector.connect(config((String) null), null);

        assertEquals(4321L, busyTimeout(db));
    }

    @Test
    public void largestLockWaitIsPassedUnchanged() {
        assertEquals(2147483647L, busyTimeout(connect("2147483647")));
    }

    @Test
    public void durationTextLockWaitIsRefusedNamingTheKeyButNotTheValue() {
        ConnectionConfig config = config("5s");

        DiwanContractsConfigException e =
                assertThrows(DiwanContractsConfigException.class, () -> connect(config));

        assertEquals("database.connections.app.lock_wait", e.context().get("key"));
        TestConfigs.assertNoValue(e, "5s");
    }
}
