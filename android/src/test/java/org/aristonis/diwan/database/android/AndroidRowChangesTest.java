// --- about start ---
// desc: Tests the row hook over Android's SQLiteDatabase: the keys of each write, and the hook
//   inside Diwan and app transactions.
// outline: AndroidRowChangesTest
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
import org.aristonis.diwan.database.event.RowChangeKind;
import org.aristonis.diwan.database.event.RowsChanged;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.query.QueryFactory;
import org.aristonis.diwan.database.sqlite.SQLiteQuery;
import org.aristonis.diwan.database.sqlite.SQLiteVersion;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * Row hooks over Android's SQLiteDatabase, under Robolectric. The hook writes one change_log row
 * per change, and fails when {@code isLogFailing} is set.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class AndroidRowChangesTest {

    private SQLiteDatabase database;
    private Connection connection;
    private QueryFactory query;
    private final List<RowsChanged> changes = new ArrayList<>();
    private boolean isLogFailing;

    @Before
    public void open() {
        database = SQLiteDatabase.create(null);
        connection = Connection.builder().name("android").driver(AndroidSqliteDriver.of(database))
                .build();
        connection.statement("create table items (id integer primary key autoincrement,"
                + " code text unique, name text)");
        connection.statement("create table change_log (id integer primary key autoincrement,"
                + " entry text)");
        connection.events().onRowsChanged((tx, change) -> {
            assertTrue("the hook runs in a transaction", database.inTransaction());
            changes.add(change);
            SQLiteQuery.of(tx).table("change_log").insert(Map.of("entry", change.table()));
            if (isLogFailing) {
                throw new IllegalStateException("log failed");
            }
        });
        query = SQLiteQuery.of(connection);
    }

    @After
    public void closeDatabase() {
        while (database.inTransaction()) {
            database.endTransaction();
        }
        database.close();
    }

    @Test
    public void insertReportsTheNewKey() {
        query.table("items").insert(Map.of("name", "a"));

        assertChange(RowChangeKind.INSERTED, 1L);
    }

    @Test
    public void listInsertReportsEveryKeyInOneChange() {
        query.table("items").insert(List.of(Map.of("name", "a"), Map.of("name", "b")));

        assertChange(RowChangeKind.INSERTED, 1L, 2L);
    }

    @Test
    public void insertGetIdReportsTheKeyItReturns() {
        query.table("items").insert(Map.of("name", "a"));
        changes.clear();

        Object id = query.table("items").insertGetId(Map.of("name", "b"));

        assertEquals(2L, ((Number) id).longValue());
        assertChange(RowChangeKind.INSERTED, 2L);
    }

    @Test
    public void updateReportsTheMatchedKeyAndColumns() {
        seed();

        query.table("items").where("name", "b").update(Map.of("name", "c"));

        assertChange(RowChangeKind.UPDATED, 2L);
        assertEquals(new LinkedHashSet<>(Arrays.asList("name")), changes.get(0).columns());
    }

    @Test
    public void deleteReportsTheRemovedKey() {
        seed();

        query.table("items").where("name", "a").delete();

        assertChange(RowChangeKind.DELETED, 1L);
    }

    @Test
    public void hookAndDataCommitTogetherOutsideATransaction() {
        query.table("items").insert(Map.of("name", "a"));

        assertEquals(1L, count("items"));
        assertEquals(1L, count("change_log"));
        assertTrue(!database.inTransaction());
    }

    @Test
    public void failedHookOutsideATransactionUndoesTheWriteAndTheLog() {
        isLogFailing = true;

        assertThrows(IllegalStateException.class,
                () -> query.table("items").insert(Map.of("name", "a")));

        assertEquals(0L, count("items"));
        assertEquals(0L, count("change_log"));
    }

    @Test
    public void failedHookInAnAppTransactionUndoesOnlyItsWrite() {
        database.beginTransaction();
        query.table("items").insert(Map.of("name", "kept"));
        isLogFailing = true;

        assertThrows(IllegalStateException.class,
                () -> query.table("items").insert(Map.of("name", "refused")));

        assertTrue("the app's transaction is still open", database.inTransaction());
        database.setTransactionSuccessful();
        database.endTransaction();
        assertEquals(1L, count("items"));
        assertEquals("kept", query.table("items").value("name").orElseThrow());
        assertEquals(1L, count("change_log"));
    }

    @Test
    public void appRollbackRemovesTheDataAndTheLogRow() {
        database.beginTransaction();
        query.table("items").insert(Map.of("name", "a"));
        assertEquals(1L, count("change_log"));

        database.endTransaction();

        assertEquals(0L, count("items"));
        assertEquals(0L, count("change_log"));
    }

    @Test
    public void upsertReportsItsRowOrIsRefusedAsWithoutAHook() {
        String version = connection.getDriverInfo().databaseVersion();
        List<Map<String, Object>> rows = List.of(Map.of("code", "x", "name", "a"));

        if (SQLiteVersion.atLeast(version, 3, 24, 0)) {
            query.table("items").upsert(rows, List.of("code"));

            assertChange(RowChangeKind.AFFECTED, 1L);
        } else {
            DiwanDatabaseException refused = assertThrows(DiwanDatabaseException.class,
                    () -> query.table("items").upsert(rows, List.of("code")));

            assertEquals(DiwanDatabaseErrorCode.UNSUPPORTED_BY_DRIVER, refused.errorCode());
            assertEquals(0L, count("items"));
            assertTrue(changes.isEmpty());
        }
    }

    private void seed() {
        query.table("items").insert(List.of(Map.of("name", "a"), Map.of("name", "b")));
        changes.clear();
    }

    private long count(String table) {
        return query.table(table).count();
    }

    private void assertChange(RowChangeKind kind, long... ids) {
        assertEquals(1, changes.size());
        assertEquals("items", changes.get(0).table());
        assertEquals(kind, changes.get(0).kind());
        List<Long> found = new ArrayList<>();
        for (Map<String, Object> key : changes.get(0).keys()) {
            found.add(((Number) key.get("id")).longValue());
        }
        List<Long> expected = new ArrayList<>();
        for (long id : ids) {
            expected.add(id);
        }
        assertEquals(expected, found);
    }
}
