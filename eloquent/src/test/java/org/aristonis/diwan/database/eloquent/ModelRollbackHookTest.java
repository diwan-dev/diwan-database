// --- about start ---
// desc: Tests the put-back when a hook writes the same model inside a savepoint of its own.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.aristonis.diwan.database.eloquent.FakeDb.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** A released savepoint in a hook must not replace the older state of the write around it. */
class ModelRollbackHookTest extends ModelRollbackTestBase {

    @AfterEach
    void forgetListeners() {
        Comment.QUERY.events().forget();
    }

    private static long number(Object value) {
        return ((Number) value).longValue();
    }

    @Test
    void anIncrementGoesBackPastASaveInItsHooksSavepoint() {
        Doc doc = savedDoc("a");

        rollsBack(() -> {
            doc.onUpdating = () -> commits(doc::save);
            doc.increment("views", 1);
        });

        assertEquals(5L, number(doc.getAttribute("views")));
        assertFalse(doc.isDirty());
        assertEquals(5L, number(stored("views", doc)));
    }

    @Test
    void aRestoreGoesBackPastASaveInItsHooksSavepoint() {
        Doc doc = savedDoc("a");
        doc.delete();

        rollsBack(() -> {
            doc.onUpdating = () -> commits(doc::save);
            doc.restore();
        });

        assertTrue(doc.trashed());
        assertFalse(doc.isDirty());
    }

    @Test
    void aTouchGoesBackPastASaveInItsHooksSavepoint() {
        Doc doc = savedDoc("a");
        Map<String, Object> before = doc.getAttributes();
        doc.setClock(ModelClock.fixed(Instant.parse("2026-11-03T00:00:00Z")));

        rollsBack(() -> {
            doc.onUpdating = () -> commits(doc::save);
            doc.touch();
        });

        assertEquals(before, doc.getAttributes());
        assertFalse(doc.isDirty());
        assertEquals(before.get("updated_at"), stored("updated_at", doc));
    }

    @Test
    void aRelationSaveGoesBackPastASaveInItsHooksSavepoint() {
        Doc doc = savedDoc("a");
        Comment child = doc.comments().create(row("body", "old"));
        Doc other = savedDoc("b");
        child.setAttribute("body", "new");

        rollsBack(() -> {
            Comment.QUERY.events().updating(comment -> {
                Comment.QUERY.events().forget();
                commits(comment::save);
                return true;
            });
            other.comments().save(child);
        });

        assertEquals(doc.getKey(), child.getAttribute("doc_id"));
        assertTrue(child.isDirty("body"));
        assertFalse(child.isDirty("doc_id"));
    }

    @Test
    void aRolledBackHookSavepointLeavesTheOuterWriteToCommit() {
        Doc doc = savedDoc("a");

        commits(() -> {
            doc.onUpdating = () -> rollsBack(doc::save);
            doc.increment("views", 1);
        });

        assertEquals(6L, number(doc.getAttribute("views")));
        assertFalse(doc.isDirty());
        assertEquals(6L, number(stored("views", doc)));
    }
}
