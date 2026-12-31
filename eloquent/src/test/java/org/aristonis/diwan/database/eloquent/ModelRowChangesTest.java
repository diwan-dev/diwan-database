// --- about start ---
// desc: Tests that the row hook sees every model write on SQLite with the right rows, and that a
//   failing hook leaves neither the row nor the model changed.
// outline: ModelRowChangesTest, Ticket, Price
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.eloquent.EventFixtures.Article;
import org.aristonis.diwan.database.eloquent.EventFixtures.AuditLog;
import org.aristonis.diwan.database.eloquent.EventFixtures.Note;
import org.aristonis.diwan.database.event.Registration;
import org.aristonis.diwan.database.event.RowChangeKind;
import org.aristonis.diwan.database.event.RowsChanged;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.sqlite.SQLiteQuery;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Model writes on SQLite reported to the row hook, inside the transaction of each write. */
class ModelRowChangesTest {

    private EventFixtures fx;
    private final List<RowsChanged> changes = new ArrayList<>();
    private Registration recording;

    @BeforeEach
    void open() throws SQLException {
        fx = EventFixtures.open();
        fx.seed();
        fx.real.statement("create table tickets (id text primary key not null, title text)");
        fx.real.statement("create table prices (product_id integer not null,"
                + " level_id integer not null, amount integer,"
                + " primary key (product_id, level_id))");
        recording = fx.real.events().onRowsChanged((tx, change) -> changes.add(change));
    }

    @AfterEach
    void close() throws SQLException {
        EventFixtures.forgetAll();
        fx.close();
    }

    @Test
    void saveOfANewModelReportsItsGeneratedKey() {
        Article article = articles(fx.real).make(Map.of("title", "Fresh"));

        assertTrue(article.save());

        assertChange("articles", RowChangeKind.INSERTED, List.of(id(article.getKey())));
        assertEquals(Collections.emptySet(), changes.get(0).columns());
    }

    @Test
    void saveOfANewUlidModelReportsTheUlid() {
        Ticket ticket = Ticket.QUERY.on(SQLiteQuery.of(fx.real)).make(Map.of("title", "Door"));

        assertTrue(ticket.save());

        assertChange("tickets", RowChangeKind.INSERTED, List.of(Map.of("id", ticket.getKey())));
    }

    @Test
    void saveOfANewCompositeKeyModelReportsBothKeyColumnsInKeyOrder() {
        Price price = Price.QUERY.on(SQLiteQuery.of(fx.real))
                .make(Map.of("product_id", 1, "level_id", 2, "amount", 10));

        assertTrue(price.save());

        assertChange("prices", RowChangeKind.INSERTED,
                List.of(Map.of("product_id", 1L, "level_id", 2L)));
        assertEquals(Arrays.asList("product_id", "level_id"),
                new ArrayList<>(changes.get(0).keys().get(0).keySet()));
    }

    @Test
    void saveOfAChangedModelReportsTheColumnsWithUpdatedAt() {
        Article article = article(1);
        article.setAttribute("title", "Changed");

        article.save();

        assertChange("articles", RowChangeKind.UPDATED, List.of(id(1)));
        assertEquals(Set.of("title", "updated_at"), changes.get(0).columns());
    }

    @Test
    void saveWithNothingChangedCallsNoHook() {
        assertTrue(article(1).save());

        assertTrue(changes.isEmpty());
    }

    @Test
    void deleteOfAHardDeletingModelReportsADelete() {
        Note note = note(1);

        assertTrue(note.delete());

        assertChange("notes", RowChangeKind.DELETED, List.of(id(1)));
    }

    @Test
    void softDeleteReportsAnUpdateOfTheDeletedAtColumn() {
        assertTrue(article(1).delete());

        assertChange("articles", RowChangeKind.UPDATED, List.of(id(1)));
        assertEquals(Set.of("deleted_at", "updated_at"), changes.get(0).columns());
    }

    @Test
    void forceDeleteReportsADelete() {
        assertTrue(article(1).forceDelete());

        assertChange("articles", RowChangeKind.DELETED, List.of(id(1)));
    }

    @Test
    void restoreReportsAnUpdateOfTheDeletedAtColumn() {
        Article trashed = articles(fx.real).query().withTrashed().find(3).get();

        assertTrue(trashed.restore());

        assertChange("articles", RowChangeKind.UPDATED, List.of(id(3)));
        assertEquals(Set.of("deleted_at", "updated_at"), changes.get(0).columns());
    }

    @Test
    void touchReportsAnUpdateOfUpdatedAt() {
        assertTrue(article(1).touch());

        assertChange("articles", RowChangeKind.UPDATED, List.of(id(1)));
        assertEquals(Set.of("updated_at"), changes.get(0).columns());
    }

    @Test
    void incrementReportsTheIncrementedColumn() {
        article(1).increment("views");

        assertChange("articles", RowChangeKind.UPDATED, List.of(id(1)));
        assertEquals(Set.of("views", "updated_at"), changes.get(0).columns());
    }

    @Test
    void saveQuietlyStillCallsTheHook() {
        Article article = article(1);
        article.setAttribute("title", "Quiet");

        assertTrue(article.saveQuietly());

        assertChange("articles", RowChangeKind.UPDATED, List.of(id(1)));
    }

    @Test
    void withoutEventsStillCallsTheHook() {
        Note note = note(1);

        Model.withoutEvents(() -> {
            note.delete();
        });

        assertChange("notes", RowChangeKind.DELETED, List.of(id(1)));
    }

    @Test
    void modelUpsertReportsEveryWrittenRowAsAffected() {
        articles(fx.real).query().upsert(
                List.of(Map.of("id", 1, "title", "Up"), Map.of("id", 9, "title", "New")),
                List.of("id"), List.of("title"));

        assertChange("articles", RowChangeKind.AFFECTED, List.of(id(1), id(9)));
        assertEquals(Set.of("title", "updated_at"), changes.get(0).columns());
    }

    @Test
    void modelInsertOrIgnoreReportsOnlyTheInsertedRows() {
        articles(fx.real).query().insertOrIgnore(
                List.of(Map.of("id", 1, "title", "Dup"), Map.of("id", 7, "title", "New")));

        assertChange("articles", RowChangeKind.INSERTED, List.of(id(7)));
    }

    @Test
    void bulkUpdateOnAModelQueryReportsTheMatchedRows() {
        articles(fx.real).query().whereKey(2).update(Map.of("title", "Bulk"));

        assertChange("articles", RowChangeKind.UPDATED, List.of(id(2)));
        assertEquals(Set.of("title", "updated_at"), changes.get(0).columns());
    }

    @Test
    void bulkDeleteOnAModelQueryReportsTheMatchedRows() {
        notes(fx.real).query().whereKey(1).delete();

        assertChange("notes", RowChangeKind.DELETED, List.of(id(1)));
    }

    @Test
    void savingThroughHasManyReportsTheChildRow() {
        AuditLog log = AuditLog.QUERY.on(SQLiteQuery.of(fx.real)).make(Map.of("note", "seen"));

        article(1).audits().save(log);

        assertChange("audit_logs", RowChangeKind.INSERTED, List.of(id(log.getKey())));
    }

    @Test
    void updateOrCreateReportsAnInsertForANewRow() {
        Article created = articles(fx.real).updateOrCreate(Map.of("title", "Zed"),
                Map.of("views", 3));

        assertChange("articles", RowChangeKind.INSERTED, List.of(id(created.getKey())));
    }

    @Test
    void updateOrCreateReportsAnUpdateForAFoundRow() {
        articles(fx.real).updateOrCreate(Map.of("title", "One"), Map.of("views", 5));

        assertChange("articles", RowChangeKind.UPDATED, List.of(id(1)));
        assertEquals(Set.of("views", "updated_at"), changes.get(0).columns());
    }

    @Test
    void failedHookOnInsertLeavesNoRowAndANewModel() {
        Registration failing = failingHook();
        Article article = articles(fx.real).make(Map.of("title", "Fresh"));

        assertThrows(IllegalStateException.class, article::save);

        assertEquals(0, fx.count("articles", "title = 'Fresh'"));
        assertFalse(article.exists());
        assertNull(article.getKey());

        failing.remove();
        assertTrue(article.save());
        assertEquals(1, fx.count("articles", "title = 'Fresh'"));
    }

    @Test
    void failedHookOnUpdateLeavesTheRowAndAModelStillDirty() {
        Article article = article(1);
        article.setAttribute("title", "Changed");
        Registration failing = failingHook();

        assertThrows(IllegalStateException.class, article::save);

        assertEquals(1, fx.count("articles", "id = 1 and title = 'One'"));
        assertTrue(article.isDirty("title"));

        failing.remove();
        assertTrue(article.save());
        assertEquals(1, fx.count("articles", "id = 1 and title = 'Changed'"));
    }

    @Test
    void failedHookOnDeleteLeavesTheRowAndAnExistingModel() {
        Note note = note(1);
        Registration failing = failingHook();

        assertThrows(IllegalStateException.class, note::delete);

        assertEquals(1, fx.count("notes", "id = 1"));
        assertTrue(note.exists());

        failing.remove();
        assertTrue(note.delete());
        assertEquals(0, fx.count("notes", "id = 1"));
    }

    @Test
    void caughtHookFailureInATransactionKeepsTheEarlierSaves() {
        fx.real.events().onRowsChanged((tx, change) -> {
            if (tx.scalar("select 1 from articles where title = 'Boom'").isPresent()) {
                throw new IllegalStateException("log failed");
            }
        });

        fx.real.transaction(tx -> {
            articles(tx).make(Map.of("title", "Kept")).save();
            Article refused = articles(tx).make(Map.of("title", "Boom"));
            assertThrows(IllegalStateException.class, refused::save);
            return null;
        });

        assertEquals(1, fx.count("articles", "title = 'Kept'"));
        assertEquals(0, fx.count("articles", "title = 'Boom'"));
    }

    @Test
    void saveWithAChangedKeyIsRefusedAndWritesNothing() {
        Article article = article(1);
        article.setAttribute("id", 99);

        DiwanDatabaseException refused =
                assertThrows(DiwanDatabaseException.class, article::save);

        assertEquals(DiwanDatabaseErrorCode.ROW_KEY_CHANGED, refused.errorCode());
        assertEquals(1, fx.count("articles", "id = 1 and updated_at is null"));
        assertEquals(0, fx.count("articles", "id = 99"));
        assertTrue(changes.isEmpty());
    }

    // The recording hook goes, so a refused write leaves nothing behind in the list.
    private Registration failingHook() {
        recording.remove();
        return fx.real.events().onRowsChanged((tx, change) -> {
            throw new IllegalStateException("log failed");
        });
    }

    private void assertChange(String table, RowChangeKind kind, List<Map<String, Object>> keys) {
        assertEquals(1, changes.size());
        RowsChanged change = changes.get(0);
        assertEquals(table, change.table());
        assertEquals(kind, change.kind());
        assertEquals(keys, widened(change.keys()));
    }

    // The driver returns a small integer as an Integer and a large one as a Long.
    private static List<Map<String, Object>> widened(List<Map<String, Object>> keys) {
        List<Map<String, Object>> widened = new ArrayList<>();
        for (Map<String, Object> key : keys) {
            Map<String, Object> copy = new LinkedHashMap<>();
            key.forEach((column, value) -> copy.put(column,
                    value instanceof Number ? (Object) ((Number) value).longValue() : value));
            widened.add(copy);
        }
        return widened;
    }

    private static Map<String, Object> id(Object value) {
        return Map.of("id", ((Number) value).longValue());
    }

    private Article article(int id) {
        return articles(fx.real).query().find(id).get();
    }

    private Note note(int id) {
        return notes(fx.real).query().find(id).get();
    }

    private static ModelQuery<Article> articles(Connection connection) {
        return Article.QUERY.on(SQLiteQuery.of(connection))
                .withClock(ModelClock.fixed(EventFixtures.NOW));
    }

    private static ModelQuery<Note> notes(Connection connection) {
        return Note.QUERY.on(SQLiteQuery.of(connection))
                .withClock(ModelClock.fixed(EventFixtures.NOW));
    }

    /** A ULID-keyed row without timestamps. */
    static final class Ticket extends Model {
        static final ModelQuery<Ticket> QUERY = ModelQuery.of(Ticket.class, Ticket::new);

        @Override
        protected String table() {
            return "tickets";
        }

        @Override
        protected UniqueIdKind uniqueIdKind() {
            return UniqueIdKind.ULID;
        }

        @Override
        protected boolean timestamps() {
            return false;
        }

        @Override
        protected List<String> guarded() {
            return Collections.emptyList();
        }
    }

    /** A price keyed by product and level. */
    static final class Price extends Model {
        static final ModelQuery<Price> QUERY = ModelQuery.of(Price.class, Price::new);

        @Override
        protected String table() {
            return "prices";
        }

        @Override
        protected List<String> compositeKey() {
            return Arrays.asList("product_id", "level_id");
        }

        @Override
        protected boolean timestamps() {
            return false;
        }

        @Override
        protected List<String> guarded() {
            return Collections.emptyList();
        }
    }
}
