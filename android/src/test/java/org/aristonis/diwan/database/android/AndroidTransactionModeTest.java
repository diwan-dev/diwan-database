// --- about start ---
// desc: Tests that the transaction_mode option picks the begin call Android sessions use.
// --- about end ---
package org.aristonis.diwan.database.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.Optional;
import org.aristonis.diwan.contracts.config.DiwanContractsConfigException;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.exception.DatabaseConfigException;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.aristonis.diwan.database.manager.ConnectionConfig;
import org.aristonis.diwan.database.sqlite.SQLiteQuery;
import org.aristonis.diwan.database.sqlite.SQLiteSchema;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** The {@code transaction_mode} option picks how Android sessions begin a transaction. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class AndroidTransactionModeTest {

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

    private static ConnectionConfig config(String mode) {
        return TestConfigs.connection("app",
                TestConfigs.map("driver", "android", "transaction_mode", mode));
    }

    private static Connection connect(ConnectionConfig config) {
        AndroidConnector connector = AndroidConnector.of(AndroidTransactionModeTest::memoryHelper,
                SQLiteQuery::of, SQLiteSchema::of);
        return connector.connect(config, null);
    }

    private static Connection connect(String mode) {
        return connect(config(mode));
    }

    // The begin call itself is not observable without a mock library; each mode must still run and
    // commit a transaction.
    @Test
    public void modesMapToBeginCalls() {
        for (String mode : new String[] {null, "exclusive", "EXCLUSIVE", "Immediate"}) {
            Connection db = connect(mode);
            db.statement("create table t (i integer)");

            db.transaction(tx -> tx.insert("insert into t (i) values (1)"));

            assertEquals(mode, 1L, ((Number) db.scalar("select count(*) from t").get()).longValue());
        }
    }

    @Test
    public void deferredIsRefusedWithTheAndroidMessage() {
        ConnectionConfig config = config("deferred");

        DatabaseConfigException e = assertThrows(DatabaseConfigException.class, () -> connect(config));

        String key = "database.connections.app.transaction_mode";
        assertEquals(Optional.of(key), e.key());
        String message = e.getMessage();
        assertTrue(message, message.startsWith(
                "diwan.database.INVALID_CONFIG: Config key [" + key + "] "));
        assertTrue(message, message.contains("Android cannot begin a deferred transaction"));
    }

    @Test
    public void deferredIsRefusedWhateverItsCase() {
        ConnectionConfig config = config("DeFerred");

        DatabaseConfigException e = assertThrows(DatabaseConfigException.class, () -> connect(config));

        String message = e.getMessage();
        assertTrue(message, message.contains("Android cannot begin a deferred transaction"));
        TestConfigs.assertNoValue(e, "DeFerred");
    }

    @Test
    public void mixedCaseValueIsAccepted() {
        Connection db = connect("ImmEdiate");
        db.statement("create table t (i integer)");

        db.transaction(tx -> tx.insert("insert into t (i) values (1)"));

        assertEquals(1L, ((Number) db.scalar("select count(*) from t").get()).longValue());
    }

    @Test
    public void textThatIsNotExactlyAModeIsRefusedNamingTheKeyButNotTheValue() {
        for (String text : new String[] {"excluſive", "immediate ", "SECRET-xyz"}) {
            ConnectionConfig config = config(text);

            DiwanContractsConfigException e =
                    assertThrows(DiwanContractsConfigException.class, () -> connect(config));

            assertEquals("database.connections.app.transaction_mode", e.context().get("key"));
            TestConfigs.assertNoValue(e, text);
        }
    }
}
