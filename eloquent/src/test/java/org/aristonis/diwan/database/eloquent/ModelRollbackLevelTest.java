// --- about start ---
// desc: Tests which state a model goes back to across savepoints, later transactions and scopes.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.TransactionScope;
import org.aristonis.diwan.database.sqlite.SQLiteQuery;
import org.junit.jupiter.api.Test;

/** A rollback puts a model back to its state before its first write in the level that ended. */
class ModelRollbackLevelTest extends ModelRollbackTestBase {

    private static void rename(Doc doc, String title) {
        doc.setAttribute("title", title);
        assertTrue(doc.save());
    }

    private static void assertDirty(Doc doc, String original, String current) {
        assertEquals(original, doc.getOriginal().get("title"));
        assertEquals(current, doc.getAttribute("title"));
        assertTrue(doc.isDirty("title"));
    }

    @Test
    void aSaveAfterARolledBackSavepointWritesOneRow() {
        Doc doc = newDoc("a");

        commits(() -> {
            rollsBack(doc::save);
            assertFalse(doc.exists());
            assertTrue(doc.save());
        });

        assertEquals(1, count("docs"));
        assertEquals("a", stored("title", doc));
    }

    @Test
    void aRolledBackSavepointGoesBackToTheOuterSaveAndNoFurther() {
        Doc doc = savedDoc("a");

        commits(() -> {
            rename(doc, "b");
            rollsBack(() -> rename(doc, "c"));
            assertDirty(doc, "b", "c");
        });

        assertEquals("b", stored("title", doc));
    }

    @Test
    void aReleasedSavepointInsideARolledBackOneKeepsTheOlderState() {
        Doc doc = savedDoc("a");

        commits(() -> {
            rename(doc, "b");
            rollsBack(() -> {
                commits(() -> rename(doc, "c"));
                rename(doc, "d");
            });
            assertDirty(doc, "b", "c");
        });

        assertEquals("b", stored("title", doc));
    }

    @Test
    void aRolledBackMiddleLevelPutsBackWhatOnlyItsReleasedChildWrote() {
        Doc doc = savedDoc("a");
        Doc added = newDoc("n");

        commits(() -> {
            rename(doc, "b");
            rollsBack(() -> commits(() -> {
                rename(doc, "c");
                assertTrue(added.save());
            }));
            assertDirty(doc, "b", "c");
            assertFalse(added.exists());
        });

        assertEquals("b", stored("title", doc));
        assertEquals(1, count("docs"));
    }

    @Test
    void anOuterRollbackAfterAReleasedSavepointGoesBackToBeforeBoth() {
        Doc doc = newDoc("a");

        rollsBack(() -> {
            doc.save();
            commits(() -> rename(doc, "b"));
        });

        assertFalse(doc.exists());
        assertEquals("a", doc.getAttribute("title"));
        assertEquals(0, count("docs"));
    }

    @Test
    void twoSavesInOneLevelGoBackToBeforeTheFirst() {
        Doc doc = savedDoc("a");

        rollsBack(() -> {
            rename(doc, "b");
            rename(doc, "c");
        });

        assertDirty(doc, "a", "b");
        assertEquals("a", stored("title", doc));
    }

    @Test
    void aRollbackAfterACommitGoesBackToTheCommittedState() {
        Doc doc = savedDoc("a");
        commits(() -> rename(doc, "b"));

        rollsBack(() -> rename(doc, "c"));

        assertDirty(doc, "b", "c");
        assertEquals("b", stored("title", doc));
    }

    @Test
    void aScopeClosedWithoutCommitPutsTheModelBack() {
        Doc doc;

        try (TransactionScope scope = connection.beginTransaction()) {
            doc = docs.on(scope).make(FakeDb.row("title", "a"));
            doc.save();
        }

        assertFalse(doc.exists());
        assertEquals(0, count("docs"));
    }

    @Test
    void aModelBoundToATransactionIsPutBackWithoutThreadBinding() {
        Connection unbound = Connection.builder().name("sqlite")
                .connectionProvider(new SQLiteModelTest.SingleConnection(jdbc))
                .threadBoundTransactions(false).build();
        Doc[] doc = new Doc[1];

        assertThrows(Boom.class, () -> unbound.transaction(tx -> {
            doc[0] = Doc.QUERY.on(SQLiteQuery.of(tx)).make(FakeDb.row("title", "a"));
            doc[0].save();
            throw new Boom();
        }));

        assertFalse(doc[0].exists());
        assertEquals(0, count("docs"));
    }

    @Test
    void aJoinedTransactionWithANestedOnePutsTheModelBack() {
        Doc doc = newDoc("a");

        try (TransactionScope joined = connection.beginJoinedTransaction()) {
            commits(doc::save);
            assertTrue(doc.exists());
            assertEquals(1, joined.transactionLevel());
        }

        assertFalse(doc.exists());
        assertEquals(0, count("docs"));
    }

    @Test
    void aWriteThroughAScopeGoesBackWithItsOpenChild() {
        try (TransactionScope scope = connection.beginTransaction()) {
            Doc doc = docs.on(scope).make(FakeDb.row("title", "a"));
            try (TransactionScope child = scope.beginTransaction()) {
                assertEquals(2, child.transactionLevel());
                doc.save();
            }
            assertFalse(doc.exists());
            scope.commit();
        }

        assertEquals(0, count("docs"));
    }

    @Test
    void anAfterCommitFailurePutsNothingBack() {
        Doc doc = newDoc("a");

        assertThrows(Boom.class, () -> connection.transaction(c -> {
            doc.save();
            c.afterCommit(() -> {
                throw new Boom();
            });
            return null;
        }));

        assertTrue(doc.exists());
        assertEquals("a", stored("title", doc));
    }
}
