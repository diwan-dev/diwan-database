// --- about start ---
// desc: Tests under Robolectric that a model is put back when its transaction rolls back.
// --- about end ---
package org.aristonis.diwan.database.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.database.sqlite.SQLiteDatabase;
import java.util.List;
import java.util.Map;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.eloquent.Model;
import org.aristonis.diwan.database.eloquent.ModelQuery;
import org.aristonis.diwan.database.sqlite.SQLiteQuery;
import org.aristonis.diwan.database.sqlite.SQLiteSchema;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** A rolled back write on Android's SQLiteDatabase leaves the model ready to be saved again. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class AndroidModelRollbackTest {

    /** A doc with timestamps. */
    public static final class Doc extends Model {
        static final ModelQuery<Doc> QUERY = ModelQuery.of(Doc.class, Doc::new);

        @Override
        protected List<String> guarded() {
            return List.of();
        }
    }

    /** Thrown to roll a transaction back. */
    private static final class Boom extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    private SQLiteDatabase database;
    private Connection connection;
    private ModelQuery<Doc> docs;

    @Before
    public void open() {
        database = SQLiteDatabase.create(null);
        connection = Connection.builder().name("android")
                .driver(AndroidSqliteDriver.of(database)).build();
        SQLiteSchema.of(connection).create("docs", t -> {
            t.id();
            t.string("title");
            t.timestamps();
        });
        docs = Doc.QUERY.on(SQLiteQuery.of(connection));
    }

    @After
    public void closeDatabase() {
        database.close();
    }

    @Test
    public void aRolledBackNewModelIsInsertedByItsNextSave() {
        Doc doc = docs.make(Map.of("title", "a"));

        rollsBack(() -> assertTrue(doc.save()));

        assertFalse(doc.exists());
        assertNull(doc.getKey());
        assertEquals(0, count());
        assertTrue(doc.save());
        assertEquals(1, count());
        assertEquals("a", storedTitle(doc));
    }

    @Test
    public void aRolledBackUpdateIsDirtyAndWrittenByTheNextSave() {
        Doc doc = docs.create(Map.of("title", "a"));

        rollsBack(() -> assertTrue(doc.update(Map.of("title", "b"))));

        assertTrue(doc.isDirty("title"));
        assertEquals("a", doc.getOriginal().get("title"));
        assertEquals("a", storedTitle(doc));
        assertTrue(doc.save());
        assertEquals("b", storedTitle(doc));
    }

    @Test
    public void aRolledBackSavepointPutsTheModelBackWhileTheOuterTransactionCommits() {
        Doc outer = docs.make(Map.of("title", "outer"));
        Doc inner = docs.make(Map.of("title", "inner"));

        connection.transaction(c -> {
            assertTrue(outer.save());
            rollsBack(() -> assertTrue(inner.save()));
            assertFalse(inner.exists());
            assertNull(inner.getKey());
            return null;
        });

        assertTrue(outer.exists());
        assertEquals("outer", storedTitle(outer));
        assertEquals(1, count());
        assertTrue(inner.save());
        assertEquals("inner", storedTitle(inner));
        assertEquals(2, count());
    }

    /** Runs work in a transaction, a savepoint when nested, and rolls it back. */
    private void rollsBack(Runnable work) {
        assertThrows(Boom.class, () -> connection.transaction(c -> {
            work.run();
            throw new Boom();
        }));
    }

    private long count() {
        return ((Number) connection.scalar("select count(*) from docs").orElseThrow()).longValue();
    }

    private Object storedTitle(Doc doc) {
        String sql = "select title from docs where id = " + doc.getKey();
        return connection.scalar(sql).orElseThrow();
    }
}
