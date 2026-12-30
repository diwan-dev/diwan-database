// --- about start ---
// desc: Tests that a session connection refuses a second transaction while one of its own runs.
// --- about end ---
package org.aristonis.diwan.database.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import android.database.sqlite.SQLiteDatabase;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** The refusal of a second transaction on a session connection, as on the other platforms. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class AndroidSessionSecondTransactionTest {

    private SQLiteDatabase database;
    private Connection connection;

    @Before
    public void open() {
        database = SQLiteDatabase.create(null);
        connection = Connection.builder().name("android")
                .driver(AndroidSqliteDriver.of(database)).build();
        database.execSQL("create table notes (id integer primary key, title text)");
    }

    @After
    public void closeDatabase() {
        database.close();
    }

    private long count() {
        return ((Number) connection.scalar("select count(*) from notes").get()).longValue();
    }

    @Test
    public void secondTransactionOnTheSessionIsRefusedAndNothingOfTheOuterOneIsStored() {
        DiwanDatabaseException refused = assertThrows(DiwanDatabaseException.class,
                () -> connection.session(s -> s.transaction(outer -> {
                    outer.insert("insert into notes (id, title) values (1, 'one')");
                    s.transaction(inner ->
                            inner.insert("insert into notes (id, title) values (2, 'two')"));
                    return null;
                })));

        assertEquals(DiwanDatabaseErrorCode.TRANSACTION_ALREADY_ACTIVE, refused.errorCode());
        assertEquals("no row is stored", 0L, count());
    }
}
