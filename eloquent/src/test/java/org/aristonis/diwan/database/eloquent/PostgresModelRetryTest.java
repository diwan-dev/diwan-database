// --- about start ---
// desc: Tests that a transaction PostgreSQL makes retry writes each model's row once.
// outline: open, close, retried, raiseConflict, assertStoredOnce
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.aristonis.diwan.database.eloquent.FakeDb.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.pgsql.PostgresQuery;
import org.aristonis.diwan.database.pgsql.fixtures.PostgresServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Models made outside a callback whose first try the server refuses with a serialization failure,
 * so the second try must find them as they were before the first.
 */
class PostgresModelRetryTest extends ModelRollbackTestBase {

    private static final int ATTEMPTS = 3;

    @Override
    @BeforeEach
    void open() {
        connection = PostgresServer.newDatabase();
        db = PostgresQuery.of(connection);
        connection.statement("create table docs (id bigserial primary key,"
                + " title varchar(255) unique, views integer not null default 0,"
                + " seen_at timestamp, created_at timestamp, updated_at timestamp,"
                + " deleted_at timestamp)");
        connection.statement("create table comments (id bigserial primary key, doc_id bigint,"
                + " body varchar(255))");
        docs = Doc.QUERY.on(db).withClock(ModelClock.fixed(NOW));
    }

    // Replaces the base's close: there is no JDBC connection to close here.
    @Override
    @AfterEach
    void close() {
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aRetriedSaveInsertsTheModelOnce(boolean isSaveOrFail) {
        Doc doc = newDoc("a");

        List<Boolean> existed = retried(connection, doc::exists, tx -> save(doc, isSaveOrFail));

        assertEquals(List.of(false, false), existed);
        assertStoredOnce(doc);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aRetriedSaveThroughASessionInsertsTheModelOnce(boolean isSaveOrFail) {
        Doc doc = newDoc("a");

        List<Boolean> existed = connection.session(s -> retried(s, doc::exists, tx -> {
            // The root factory is outside the session's transaction.
            doc.setConnection(PostgresQuery.of(tx));
            save(doc, isSaveOrFail);
        }));

        assertEquals(List.of(false, false), existed);
        assertStoredOnce(doc);
    }

    @Test
    void aRetriedRelationSaveInsertsTheChildOnce() {
        Doc doc = savedDoc("a");
        Comment child = new Comment();
        child.setAttribute("body", "hi");

        List<Boolean> existed =
                retried(connection, child::exists, tx -> doc.comments().save(child));

        assertEquals(List.of(false, false), existed);
        assertTrue(child.exists());
        assertEquals(1, count("comments"));
        assertEquals(((Number) child.getKey()).longValue(),
                ((Number) connection.scalar("select id from comments").orElseThrow()).longValue());
        assertEquals(doc.getKey(), child.getAttribute("doc_id"));
    }

    @Test
    void aRetriedUpdateStartsFromTheStoredOriginalAndWritesTheRow() {
        Doc doc = savedDoc("a");

        List<Object> originals = retried(connection, () -> doc.getOriginal().get("title"),
                tx -> assertTrue(doc.update(row("title", "b"))));

        assertEquals(List.of("a", "a"), originals);
        assertEquals("b", stored("title", doc));
        assertEquals("b", doc.getOriginal().get("title"));
    }

    @Test
    void aRetriedIncrementCountsOnce() {
        Doc doc = savedDoc("a");

        List<Integer> views = retried(connection,
                () -> ((Number) doc.getAttribute("views")).intValue(),
                tx -> doc.increment("views"));

        assertEquals(List.of(5, 5), views);
        assertEquals(6, ((Number) doc.getAttribute("views")).intValue());
        assertEquals(6, ((Number) stored("views", doc)).intValue());
    }

    @Test
    void aSaveInAReleasedSavepointIsPutBackBeforeTheRetry() {
        Doc doc = newDoc("a");

        List<Boolean> existed =
                retried(connection, doc::exists, tx -> commits(() -> assertTrue(doc.save())));

        assertEquals(List.of(false, false), existed);
        assertStoredOnce(doc);
    }

    @Test
    void aConflictRaisedInsideASavepointPutsTheModelBackBeforeTheRetry() {
        Doc doc = newDoc("a");
        List<Boolean> existed = new ArrayList<>();

        connection.transaction(outer -> {
            existed.add(doc.exists());
            return outer.transaction(inner -> {
                assertTrue(doc.save());
                if (existed.size() == 1) {
                    raiseConflict(inner);
                }
                return null;
            });
        }, ATTEMPTS);

        assertEquals(List.of(false, false), existed);
        assertStoredOnce(doc);
    }

    /**
     * Runs a write in a transaction whose first try ends in a serialization failure, and returns
     * what the model read at the start of each try.
     */
    private <T> List<T> retried(Connection on, Supplier<T> atStart, Consumer<Connection> write) {
        List<T> seen = new ArrayList<>();
        on.transaction(tx -> {
            seen.add(atStart.get());
            write.accept(tx);
            if (seen.size() == 1) {
                raiseConflict(tx);
            }
            return null;
        }, ATTEMPTS);
        return seen;
    }

    private static void raiseConflict(Connection tx) {
        tx.statement("do $$ begin raise exception 'conflict' using errcode = '40001'; end $$");
    }

    private static void save(Doc doc, boolean isSaveOrFail) {
        assertTrue(isSaveOrFail ? doc.saveOrFail() : doc.save());
    }

    private void assertStoredOnce(Doc doc) {
        assertTrue(doc.exists());
        assertEquals(1, count("docs"));
        assertEquals("a", stored("title", doc));
    }
}
