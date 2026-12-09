// --- about start ---
// desc: Tests that model saves, deletes, transactions and pivot attaches on SQLite report their
//   table changes to the connection's table-change listeners.
// outline: open, close, articles, notes, recordsInsertOfANewModel, recordsUpdateAfterAChange,
//   silentSaveWithNoChangeReportsNothing, recordsDeleteOfAHardDeletingModel,
//   softDeleteRecordsUpdate,
//   transactionReportsOneEventAfterCommit, pivotAttachReportsPivotInsert
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.event.TableChangeKind;
import org.aristonis.diwan.database.event.TablesChanged;
import org.aristonis.diwan.database.sqlite.SQLiteQuery;
import org.aristonis.diwan.database.eloquent.EventFixtures.Article;
import org.aristonis.diwan.database.eloquent.EventFixtures.Note;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Model writes on SQLite reported as table-level change events, one per statement or one per
 * outermost commit.
 */
class ModelTableChangesTest {

    private EventFixtures fx;
    private final List<TablesChanged> events = new ArrayList<>();

    @BeforeEach
    void open() throws SQLException {
        fx = EventFixtures.open();
        fx.seed();
        fx.real.events().onTablesChanged(events::add);
    }

    @AfterEach
    void close() throws SQLException {
        EventFixtures.forgetAll();
        ScopeFixtures.clearScopes();
        fx.close();
    }

    @Test
    void recordsInsertOfANewModel() {
        articles(fx.real).make(Map.of("title", "Fresh")).save();

        assertOneEvent(Set.of("articles"), "articles", EnumSet.of(TableChangeKind.INSERTED));
    }

    @Test
    void recordsUpdateAfterAChange() {
        Article article = articles(fx.real).query().find(1).get();
        article.setAttribute("title", "Changed");

        article.save();

        assertOneEvent(Set.of("articles"), "articles", EnumSet.of(TableChangeKind.UPDATED));
    }

    @Test
    void silentSaveWithNoChangeReportsNothing() {
        Article article = articles(fx.real).query().find(1).get();

        assertTrue(article.save());

        assertTrue(events.isEmpty());
    }

    @Test
    void recordsDeleteOfAHardDeletingModel() {
        Note note = notes(fx.real).query().find(1).get();

        assertTrue(note.delete());

        assertOneEvent(Set.of("notes"), "notes", EnumSet.of(TableChangeKind.DELETED));
    }

    @Test
    void softDeleteRecordsUpdate() {
        Article article = articles(fx.real).query().find(1).get();

        assertTrue(article.delete());

        assertOneEvent(Set.of("articles"), "articles", EnumSet.of(TableChangeKind.UPDATED));
    }

    @Test
    void transactionReportsOneEventAfterCommit() {
        List<TablesChanged> seenInside = new ArrayList<>();
        fx.real.transaction(tx -> {
            articles(tx).make(Map.of("title", "Txn A")).save();
            articles(tx).make(Map.of("title", "Txn B")).save();
            seenInside.addAll(events);
            return null;
        });

        assertTrue(seenInside.isEmpty());
        assertOneEvent(Set.of("articles"), "articles", EnumSet.of(TableChangeKind.INSERTED));
    }

    @Test
    void pivotAttachReportsPivotInsert() throws SQLException {
        try (ScopeFixtures pivots = ScopeFixtures.open()) {
            pivots.seed();
            pivots.real.events().onTablesChanged(events::add);
            ScopeFixtures.Post post = ScopeFixtures.Post.QUERY.on(SQLiteQuery.of(pivots.real))
                    .query().find(3).get();

            post.tags().attach(1);

            assertOneEvent(Set.of("post_tag"), "post_tag", EnumSet.of(TableChangeKind.INSERTED));
        }
    }

    private void assertOneEvent(Set<String> tables, String table, Set<TableChangeKind> kinds) {
        assertEquals(1, events.size());
        assertEquals(tables, events.get(0).tables());
        assertEquals(kinds, events.get(0).kinds(table));
    }

    private static ModelQuery<Article> articles(Connection connection) {
        return Article.QUERY.on(SQLiteQuery.of(connection))
                .withClock(ModelClock.fixed(EventFixtures.NOW));
    }

    private static ModelQuery<Note> notes(Connection connection) {
        return Note.QUERY.on(SQLiteQuery.of(connection))
                .withClock(ModelClock.fixed(EventFixtures.NOW));
    }
}
