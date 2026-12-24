// --- about start ---
// desc: Tests the put-back for other key shapes, pivots, hooks, failed statements and dropped
//   models.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.aristonis.diwan.database.eloquent.FakeDb.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.ref.WeakReference;
import java.util.concurrent.atomic.AtomicBoolean;
import org.aristonis.diwan.database.exception.QueryException;
import org.junit.jupiter.api.Test;

/** The put-back follows each model, however it is keyed or written, and keeps none alive. */
class ModelRollbackOwnerTest extends ModelRollbackTestBase {

    private static final int MAX_GC_ROUNDS = 100;

    @Test
    void compositeAndAssignedKeysStayOnAModelThatIsNewAgain() {
        Line line = Line.QUERY.on(db).make(row("a", 1, "b", 2, "qty", 3));
        Code code = Code.QUERY.on(db).make(row("id", 9, "name", "x"));

        rollsBack(() -> {
            line.save();
            code.save();
        });

        assertFalse(line.exists());
        assertFalse(code.exists());
        assertEquals(9, code.getKey());
        assertTrue(line.save());
        assertTrue(code.save());
        assertEquals(1, count("lines"));
        assertEquals(1, count("codes"));
    }

    @Test
    void aModelSavedThroughAManyToManyRelationIsNewAgain() {
        Doc doc = savedDoc("a");
        Tag tag = new Tag();
        tag.setAttribute("name", "red");

        rollsBack(() -> doc.tags().save(tag, row("note", "n")));

        assertFalse(tag.exists());
        assertNull(tag.getKey());
        assertFalse(tag.isBound());
        assertEquals(0, count("tags"));
        assertEquals(0, count("doc_tag"));
    }

    @Test
    void aPivotWithAClassIsDirtyAgain() {
        Doc doc = savedDoc("a");
        doc.tags().create(row("name", "red"), row("note", "old"));
        Model pivot = (Model) doc.tags().get().get(0).getRelation("pivot");
        pivot.setAttribute("note", "new");

        rollsBack(pivot::save);

        assertTrue(pivot.isDirty("note"));
        assertTrue(pivot.save());
        assertEquals("new", connection.scalar("select note from doc_tag").orElseThrow());
    }

    @Test
    void aChildThatTouchesItsOwnerIsNewAgain() {
        Doc doc = savedDoc("a");
        Comment comment = Comment.QUERY.on(db).make(row("doc_id", doc.getKey(), "body", "hi"));

        rollsBack(comment::save);

        assertFalse(comment.exists());
        assertEquals(0, count("comments"));
        assertTrue(comment.save());
        assertEquals(1, count("comments"));
    }

    @Test
    void aModelNobodyHoldsIsCollectedWhileTheTransactionIsOpen() {
        commits(() -> {
            WeakReference<Doc> saved = saveAndDrop();
            for (int round = 0; round < MAX_GC_ROUNDS && saved.get() != null; round++) {
                System.gc();
                Thread.yield();
            }
            assertNull(saved.get());
        });

        assertEquals(1, count("docs"));
    }

    private WeakReference<Doc> saveAndDrop() {
        Doc doc = newDoc("a");
        doc.save();
        return new WeakReference<>(doc);
    }

    @Test
    void aModelSavedByANestedSaveOrFailIsPutBackWithTheOuterOne() {
        Doc outer = newDoc("outer");
        Doc[] inner = new Doc[1];

        rollsBack(() -> {
            outer.onSaving = () -> {
                inner[0] = docs.on(outer.getConnection()).make(row("title", "inner"));
                inner[0].saveOrFail();
            };
            outer.saveOrFail();
        });

        assertFalse(outer.exists());
        assertFalse(inner[0].exists());
        assertNull(inner[0].getKey());
        assertEquals(0, count("docs"));
    }

    @Test
    void aRefusedStatementCanBeFixedAndSavedInTheSameTransaction() {
        savedDoc("a");
        Doc doc = newDoc("a");

        commits(() -> {
            assertThrows(QueryException.class, doc::save);
            doc.setAttribute("title", "b");
            assertTrue(doc.save());
        });

        assertTrue(doc.exists());
        assertEquals("b", stored("title", doc));
        assertEquals(2, count("docs"));
    }

    @Test
    void aHookThatSavesTheSameModelKeepsTheStateFromBeforeTheOuterSave() {
        Doc doc = savedDoc("a");
        doc.setAttribute("title", "b");
        doc.onSaving = doc::save;

        rollsBack(doc::save);

        assertEquals("a", doc.getOriginal().get("title"));
        assertTrue(doc.isDirty("title"));
        assertEquals("a", stored("title", doc));
    }

    @Test
    void anUpdatingHookThatSavesTheSameModelKeepsTheStateFromBeforeTheOuterSave() {
        Doc doc = savedDoc("a");
        doc.setAttribute("title", "b");
        AtomicBoolean isEntered = new AtomicBoolean();
        Doc.QUERY.events().updating(updating -> {
            if (isEntered.compareAndSet(false, true)) {
                assertTrue(updating.save());
            }
            return true;
        });

        try {
            rollsBack(doc::save);
        } finally {
            Doc.QUERY.events().forget();
        }

        assertTrue(isEntered.get());
        assertEquals("a", doc.getOriginal().get("title"));
        assertEquals("b", doc.getAttribute("title"));
        assertTrue(doc.isDirty("title"));
        assertEquals("a", stored("title", doc));
        assertTrue(doc.save());
        assertEquals("b", stored("title", doc));
    }
}
