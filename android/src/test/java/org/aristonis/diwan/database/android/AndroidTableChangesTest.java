// --- about start ---
// desc: Tests table change events over Android's SQLiteDatabase: plain writes, Diwan and app
//   transactions.
// outline: AndroidTableChangesTest
// --- about end ---
package org.aristonis.diwan.database.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.database.sqlite.SQLiteDatabase;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.event.TableChangeKind;
import org.aristonis.diwan.database.event.TablesChanged;
import org.aristonis.diwan.database.sqlite.SQLiteQuery;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** Table change events over Android's SQLiteDatabase, under Robolectric. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class AndroidTableChangesTest {

    private SQLiteDatabase database;
    private Connection connection;
    private final List<TablesChanged> events = new ArrayList<>();

    @Before
    public void open() {
        database = SQLiteDatabase.create(null);
        connection = Connection.builder().name("android").driver(AndroidSqliteDriver.of(database)).build();
        connection.statement("create table items (id integer primary key autoincrement, name text)");
        connection.statement("create table notes (id integer primary key autoincrement, body text)");
        connection.events().onTablesChanged(events::add);
    }

    @After
    public void closeDatabase() {
        while (database.inTransaction()) {
            database.endTransaction();
        }
        database.close();
    }

    @Test
    public void insertOutsideATransactionFiresOneEventRightAfter() {
        SQLiteQuery.of(connection).table("items").insert(Map.of("name", "a"));

        assertEquals(1, events.size());
        assertEquals(new LinkedHashSet<>(Arrays.asList("items")), events.get(0).tables());
        assertTrue(events.get(0).kinds("items").contains(TableChangeKind.INSERTED));
    }

    @Test
    public void dewanTransactionWithTwoTablesFiresOneMergedEventAfterCommit() {
        connection.transaction(tx -> {
            SQLiteQuery.of(tx).table("items").insert(Map.of("name", "a"));
            SQLiteQuery.of(tx).table("notes").insert(Map.of("body", "b"));
            assertTrue("nothing before the commit", events.isEmpty());
            return null;
        });

        assertEquals(1, events.size());
        assertEquals(new LinkedHashSet<>(Arrays.asList("items", "notes")), events.get(0).tables());
    }

    @Test
    public void dewanTransactionThatThrowsFiresNothing() {
        assertThrows(IllegalStateException.class, () -> connection.transaction(tx -> {
            SQLiteQuery.of(tx).table("items").insert(Map.of("name", "a"));
            throw new IllegalStateException("rule");
        }));

        assertTrue(events.isEmpty());
    }

    @Test
    public void appTransactionFiresRightAfterTheWriteBeforeItEnds() {
        database.beginTransaction();
        try {
            SQLiteQuery.of(connection).table("items").insert(Map.of("name", "a"));

            assertEquals("the event arrives before endTransaction", 1, events.size());
            assertTrue(events.get(0).touches("items"));
            database.setTransactionSuccessful();
        } finally {
            database.endTransaction();
        }

        assertEquals(1, events.size());
    }

    @Test
    public void rolledBackAppTransactionHasAlreadyFiredBecauseTheStatementRan() {
        database.beginTransaction();
        try {
            SQLiteQuery.of(connection).table("items").insert(Map.of("name", "a"));
        } finally {
            database.endTransaction();
        }

        assertEquals("the event says the statement ran, not that it committed", 1, events.size());
        assertEquals(0L, ((Number) connection.scalar("select count(*) from items").get()).longValue());
    }

    @Test
    public void deleteThatRemovesNoRowsFiresNothing() {
        SQLiteQuery.of(connection).table("items").where("name", "missing").delete();

        assertTrue(events.isEmpty());
    }
}
