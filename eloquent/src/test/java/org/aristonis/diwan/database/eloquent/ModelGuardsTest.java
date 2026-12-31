// --- about start ---
// desc: Tests fillable and guarded mass assignment, silent discards and forceFill.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import org.aristonis.diwan.database.eloquent.exception.MassAssignmentException;
import static org.aristonis.diwan.database.eloquent.FakeDb.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.aristonis.diwan.database.eloquent.TestModels.BlogPost;
import org.aristonis.diwan.database.eloquent.TestModels.Doc;
import org.aristonis.diwan.database.eloquent.TestModels.Note;
import org.aristonis.diwan.database.eloquent.TestModels.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class ModelGuardsTest {

    @AfterEach
    void restore() {
        Model.preventSilentlyDiscardingAttributes(false);
    }

    @Test
    void fillSetsFillableKeysAndSilentlyDropsOthers() {
        User user = new User();

        user.fill(row("name", "Ann", "is_admin", true));

        assertEquals(row("name", "Ann"), user.getAttributes());
        assertTrue(user.isFillable("name"));
        assertFalse(user.isFillable("is_admin"));
    }

    @Test
    void aTotallyGuardedModelRefusesWithAddToFillableMessage() {
        BlogPost post = new BlogPost();

        assertTrue(post.totallyGuarded());
        MassAssignmentException e = assertThrows(MassAssignmentException.class,
                () -> post.fill(row("title", "x")));
        assertEquals("diwan.database.MASS_ASSIGNMENT: Add [title] to fillable property to allow mass assignment on ["
                + BlogPost.class.getName() + "].", e.getMessage());
    }

    @Test
    void preventingSilentDiscardsNamesEveryDroppedKey() {
        Model.preventSilentlyDiscardingAttributes(true);
        User user = new User();

        MassAssignmentException e = assertThrows(MassAssignmentException.class,
                () -> user.fill(row("name", "Ann", "role", "x", "level", 2)));
        assertEquals("diwan.database.MASS_ASSIGNMENT: Add fillable property [role, level] to allow mass assignment on ["
                + User.class.getName() + "].", e.getMessage());
    }

    @Test
    void anInstanceCanPreventSilentDiscardsOnItsOwn() {
        User strict = new User() {
            @Override
            protected boolean preventsSilentlyDiscardingAttributes() {
                return true;
            }
        };

        assertThrows(MassAssignmentException.class, () -> strict.fill(row("role", "x")));
    }

    @Test
    void guardedListsAreCaseInsensitiveAndOtherKeysAreFillable() {
        Note note = new Note();

        note.fill(row("body", "hi", "secret", "s", "id", 9, "_token", "t", "a.b", 1));

        assertEquals(row("body", "hi"), note.getAttributes());
        assertTrue(note.isGuarded("SECRET"));
        assertFalse(note.isGuarded("body"));
        assertFalse(note.totallyGuarded());
    }

    @Test
    void anEmptyGuardedListAllowsEverything() {
        Doc doc = new Doc();

        doc.fill(row("anything", 1));

        assertFalse(doc.isGuarded("anything"));
        assertEquals(row("anything", 1), doc.getAttributes());
    }

    @Test
    void forceFillBypassesGuards() {
        BlogPost post = new BlogPost();

        post.forceFill(row("title", "x", "id", 3));

        assertEquals(row("title", "x", "id", 3), post.getAttributes());
        assertFalse(Model.isUnguarded());
    }

    @Test
    void unguardedRestoresTheGuardEvenWhenTheCallbackThrows() {
        assertThrows(IllegalStateException.class, () -> Model.unguarded(() -> {
            assertTrue(Model.isUnguarded());
            throw new IllegalStateException("boom");
        }));
        assertFalse(Model.isUnguarded());
        Map<String, Object> filled = Model.unguarded(() -> new BlogPost().fill(row("a", 1)).getAttributes());
        assertEquals(row("a", 1), filled);
    }

    @Test
    void fillReturnsTheModel() {
        User user = new User();

        assertTrue(user.fill(row("name", "Ann")) == user);
        assertTrue(user.forceFill(row("x", 1)) == user);
    }

    @Test
    void theRowIdNamesAreRefusedInEveryLetterCase() {
        Note note = new Note();

        note.fill(row("body", "hi", "rowid", 9, "ROWID", 9, "RowId", 9,
                "oid", 9, "OID", 9, "Oid", 9));

        assertEquals(row("body", "hi"), note.getAttributes());
        assertFalse(note.isFillable("rowID"));
    }

    @Test
    void aModelThatGuardsNothingTakesTheRowIdNames() {
        assertTrue(new Doc().isFillable("rowid"));
        assertTrue(new Doc().isFillable("OID"));
    }

    @Test
    void aStrictModelNamesTheRefusedRowIdKey() {
        Model.preventSilentlyDiscardingAttributes(true);
        Note note = new Note();

        MassAssignmentException e = assertThrows(MassAssignmentException.class,
                () -> note.fill(row("RowId", 9)));

        assertTrue(e.getMessage().contains("RowId"), e.getMessage());
    }

    @Test
    void createAndSaveCannotSetThePrimaryKeyThroughRowId() throws Exception {
        try (SqliteModelDb database = SqliteModelDb.open()) {
            database.sql("create table notes (id integer primary key autoincrement, body text)");

            Note created = Note.QUERY.on(database.db).create(row("body", "a", "RowID", 70));
            created.fill(row("body", "b", "oid", 80)).save();

            assertEquals(1L, ((Number) database.scalar("select id from notes")).longValue());
            assertEquals("b", database.scalar("select body from notes"));
        }
    }

    @Test
    void aRealColumnNamedRowIdIsFillableWhenListed() throws Exception {
        try (SqliteModelDb database = SqliteModelDb.open()) {
            database.sql("create table readings "
                    + "(id integer primary key autoincrement, rowid text, oid text)");

            Reading.QUERY.on(database.db).create(row("rowid", "r", "oid", "o"));

            assertEquals("r", database.scalar("select rowid from readings"));
            assertEquals("o", database.scalar("select oid from readings"));
        }
    }

    /** A model of a table that has real columns named like SQLite's row id. */
    static final class Reading extends Model {
        static final ModelQuery<Reading> QUERY = ModelQuery.of(Reading.class, Reading::new);

        @Override
        protected List<String> fillable() {
            return List.of("rowid", "oid");
        }

        @Override
        protected boolean timestamps() {
            return false;
        }
    }
}
