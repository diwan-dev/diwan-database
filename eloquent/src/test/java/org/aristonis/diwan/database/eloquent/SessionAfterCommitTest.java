// --- about start ---
// desc: Tests that a model with after-commit listeners is refused before any statement on a
//   session connection that runs its own transaction.
// outline: SessionAfterCommitTest
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.eloquent.EventFixtures.Article;
import org.aristonis.diwan.database.eloquent.exception.EloquentErrorCode;
import org.aristonis.diwan.database.event.ConnectionListener;
import org.aristonis.diwan.database.event.QueryExecuted;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.query.QueryFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A session's transaction has no commit callback a model bound to the session could wait for. */
class SessionAfterCommitTest {

    private EventFixtures fx;
    private final List<String> seen = new ArrayList<>();
    private final List<String> sent = new ArrayList<>();

    @BeforeEach
    void open() throws SQLException {
        fx = EventFixtures.open();
        fx.seed();
        Article.QUERY.events().afterCommit()
                .saved(m -> seen.add("saved"))
                .deleted(m -> seen.add("deleted"));
    }

    @AfterEach
    void close() throws SQLException {
        EventFixtures.forgetAll();
        fx.close();
    }

    private QueryFactory on(Connection connection) {
        return QueryFactory.of(connection, fx.db.grammar(), fx.db.processor());
    }

    private Article stored(Connection connection) {
        Article article = Article.QUERY.on(on(connection)).make(Map.of("title", "Row"));
        article.setAttribute("id", 1);
        article.markExisting();
        return article;
    }

    private void recordStatements() {
        fx.real.events().addListener(new ConnectionListener() {
            @Override
            public void queryExecuted(QueryExecuted event) {
                sent.add(event.sql());
            }
        });
    }

    private void assertRefusedBeforeAnySql(Runnable write) {
        DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class, write::run);
        assertEquals(EloquentErrorCode.AFTER_COMMIT_UNAVAILABLE, error.errorCode());
        assertTrue(error.getMessage().contains("session connection"), error.getMessage());
        assertTrue(sent.isEmpty(), sent.toString());
    }

    @Test
    void saveDeleteAndIncrementAreRefusedInsideTheSessionTransaction() {
        fx.real.session(session -> session.transaction(tx -> {
            Article fresh = Article.QUERY.on(on(session)).make(Map.of("title", "New"));
            Article existing = stored(session);
            recordStatements();

            assertRefusedBeforeAnySql(fresh::save);
            assertRefusedBeforeAnySql(existing::delete);
            assertRefusedBeforeAnySql(existing::forceDelete);
            assertRefusedBeforeAnySql(() -> existing.increment("views"));
            return null;
        }));

        assertTrue(seen.isEmpty());
    }

    @Test
    void aSaveOnTheSessionOutsideATransactionRunsTheListenerAtOnce() {
        fx.real.session(session -> {
            assertTrue(Article.QUERY.on(on(session)).make(Map.of("title", "Solo")).save());
            assertEquals(List.of("saved"), seen);
            return null;
        });
    }
}
