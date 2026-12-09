// --- about start ---
// desc: Tests that the Android connector reads the timezone option into the connection's zone.
// --- about end ---
package org.aristonis.diwan.database.android;

import static org.junit.Assert.assertEquals;

import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.time.ZoneId;
import java.util.Optional;
import org.aristonis.diwan.database.manager.ConnectionConfig;
import org.aristonis.diwan.database.manager.DatabaseConfig;
import org.aristonis.diwan.database.manager.DatabaseManager;
import org.aristonis.diwan.database.sqlite.SQLiteQuery;
import org.aristonis.diwan.database.sqlite.SQLiteSchema;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/** The connector turns the timezone option into the connection's zone. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class AndroidConnectorTimeZoneTest {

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

    private static DatabaseManager manager(String zone) {
        ConnectionConfig.Builder builder = ConnectionConfig.builder("app").driver("android");
        if (zone != null) {
            builder.option("timezone", zone);
        }
        DatabaseConfig all = DatabaseConfig.builder().defaultConnection("app").connection(builder.build()).build();
        SQLiteOpenHelper helper = memoryHelper();
        AndroidConnector connector = AndroidConnector.of(() -> helper, SQLiteQuery::of, SQLiteSchema::of);
        return DatabaseManager.builder().config(all).connector(connector).build();
    }

    @Test
    public void theTimezoneOptionBecomesTheConnectionZone() {
        try (DatabaseManager manager = manager("Asia/Dubai")) {
            assertEquals(Optional.of(ZoneId.of("Asia/Dubai")), manager.connection("app").getTimeZone());
        }
    }

    @Test
    public void aConnectionWithoutTheOptionHasNoZone() {
        try (DatabaseManager manager = manager(null)) {
            assertEquals(Optional.empty(), manager.connection("app").getTimeZone());
        }
    }
}
