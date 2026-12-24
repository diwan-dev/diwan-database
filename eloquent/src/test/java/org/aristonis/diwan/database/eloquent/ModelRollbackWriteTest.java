// --- about start ---
// desc: Tests that each write of a model is put back when its transaction rolls back.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.aristonis.diwan.database.eloquent.FakeDb.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** After a rollback a model matches the database again and its next write reaches it. */
class ModelRollbackWriteTest extends ModelRollbackTestBase {

    private static int views(Model model) {
        return ((Number) model.getAttribute("views")).intValue();
    }

    @Test
    void anInsertedModelIsNewAgainAndItsNextSaveInsertsIt() {
        Doc doc = newDoc("a");

        rollsBack(doc::save);

        assertFalse(doc.exists());
        assertFalse(doc.wasRecentlyCreated());
        assertNull(doc.getKey());
        assertFalse(doc.hasAttribute("created_at"));
        assertTrue(doc.isDirty("title"));
        assertEquals(0, count("docs"));
        assertTrue(doc.save());
        assertEquals("a", stored("title", doc));
    }

    @Test
    void aChildSavedThroughARelationLosesItsKeyForeignKeyAndConnection() {
        Doc doc = savedDoc("a");
        Comment child = new Comment();
        child.setAttribute("body", "hi");

        rollsBack(() -> doc.comments().save(child));

        assertFalse(child.exists());
        assertNull(child.getKey());
        assertFalse(child.hasAttribute("doc_id"));
        assertFalse(child.isBound());
        assertEquals(0, count("comments"));
        doc.comments().save(child);
        assertEquals(1, count("comments"));
    }

    @Test
    void anExistingChildMovedThroughARelationGoesBackToItsOldParent() {
        Doc first = savedDoc("a");
        Doc second = savedDoc("b");
        Comment child = first.comments().create(row("body", "hi"));

        rollsBack(() -> second.comments().save(child));

        assertEquals(first.getKey(), child.getAttribute("doc_id"));
        assertFalse(child.isDirty());
    }

    @Test
    void aChildCreatedThroughARelationIsNewAgain() {
        Doc doc = savedDoc("a");
        Comment[] made = new Comment[1];

        rollsBack(() -> made[0] = doc.comments().create(row("body", "hi")));

        assertFalse(made[0].exists());
        assertNull(made[0].getKey());
        assertTrue(made[0].save());
        assertEquals(1, count("comments"));
    }

    @Test
    void aRowThatTookTheSameIdStaysUntouched() {
        Doc doc = newDoc("a");
        Object[] taken = new Object[1];
        rollsBack(() -> {
            doc.save();
            taken[0] = doc.getKey();
        });
        connection.statement("insert into docs (id, title) values (" + taken[0] + ", 'other')");

        assertFalse(doc.delete());
        assertTrue(doc.save());

        assertNotEquals(taken[0], doc.getKey());
        assertEquals("other", connection.scalar("select title from docs where id = " + taken[0])
                .orElseThrow());
    }

    @Test
    void anUpdateIsDirtyAgainAndTheNextSaveWritesIt() {
        Doc doc = savedDoc("a");

        rollsBack(() -> doc.update(row("title", "b")));

        assertEquals("b", doc.getAttribute("title"));
        assertEquals("a", doc.getOriginal().get("title"));
        assertTrue(doc.isDirty("title"));
        assertTrue(doc.getChanges().isEmpty());
        assertEquals("a", stored("title", doc));
        assertTrue(doc.save());
        assertEquals("b", stored("title", doc));
    }

    @Test
    void anIncrementAndADecrementGoBackToTheOldValueClean() {
        Doc doc = savedDoc("a");

        rollsBack(() -> {
            doc.increment("views", 3);
            doc.decrement("views");
        });

        assertEquals(5, views(doc));
        assertFalse(doc.isDirty());
        doc.increment("views");
        assertEquals(6L, ((Number) stored("views", doc)).longValue());
    }

    @Test
    void aTouchGoesBackToTheOldTimestampsClean() {
        Doc doc = savedDoc("a");
        Map<String, Object> before = doc.getAttributes();
        doc.setClock(ModelClock.fixed(Instant.parse("2026-11-03T00:00:00Z")));

        rollsBack(() -> {
            doc.touch();
            doc.touch("seen_at");
        });

        assertEquals(before, doc.getAttributes());
        assertFalse(doc.isDirty());
        assertNull(stored("seen_at", doc));
        assertEquals(before.get("updated_at"), stored("updated_at", doc));
    }

    @Test
    void aSoftDeleteAndAForceDeleteLeaveTheModelAsBefore() {
        Doc soft = savedDoc("a");
        Doc forced = savedDoc("b");
        Map<String, Object> before = soft.getAttributes();

        rollsBack(() -> {
            soft.delete();
            forced.forceDelete();
        });

        assertEquals(before, soft.getAttributes());
        assertFalse(soft.trashed());
        assertTrue(forced.exists());
        assertNull(stored("deleted_at", soft));
        assertTrue(forced.forceDelete());
        assertEquals(1, count("docs"));
    }

    @Test
    void aPlainDeleteLeavesTheModelExisting() {
        Comment comment = savedDoc("a").comments().create(row("body", "hi"));

        rollsBack(comment::delete);

        assertTrue(comment.exists());
        assertTrue(comment.delete());
        assertEquals(0, count("comments"));
    }

    @Test
    void aRestoreLeavesTheModelTrashedAndRestorable() {
        Doc doc = savedDoc("a");
        doc.delete();

        rollsBack(doc::restore);

        assertTrue(doc.trashed());
        assertFalse(doc.isDirty());
        assertTrue(doc.restore());
        assertNull(stored("deleted_at", doc));
    }

    @Test
    void aValueSetAfterTheSaveIsDropped() {
        Doc doc = newDoc("a");

        rollsBack(() -> {
            doc.save();
            doc.setAttribute("title", "late");
        });

        assertEquals("a", doc.getAttribute("title"));
    }

    @Test
    void aValueOnAModelThatRanNoStatementStays() {
        Doc doc = savedDoc("a");

        rollsBack(() -> {
            doc.save();
            doc.setAttribute("title", "late");
        });

        assertEquals("late", doc.getAttribute("title"));
    }

    @Test
    void aWriteOutsideATransactionIsNotPutBackByALaterRollback() {
        Doc doc = savedDoc("a");

        rollsBack(() -> count("docs"));

        assertTrue(doc.exists());
        assertFalse(doc.isDirty());
    }
}
