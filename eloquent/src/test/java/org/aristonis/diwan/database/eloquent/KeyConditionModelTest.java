// --- about start ---
// desc: Tests that model key lookups keep the caller's "or", and that model writes refuse the
//   clauses their statement cannot carry.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.Collections;
import org.aristonis.diwan.database.eloquent.ScopeFixtures.Post;
import org.aristonis.diwan.database.eloquent.ScopeFixtures.User;
import org.aristonis.diwan.database.eloquent.relations.HasMany;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Posts 1 and 2 match the "or" used here; post 3 is live and does not. */
class KeyConditionModelTest {

    private ScopeFixtures fixtures;

    @BeforeEach
    void open() throws SQLException {
        fixtures = ScopeFixtures.open();
        fixtures.seed();
    }

    @AfterEach
    void close() throws SQLException {
        ScopeFixtures.clearScopes();
        fixtures.close();
    }

    private EloquentBuilder<Post> either() {
        return fixtures.posts().query().where("title", "Post 1").orWhere("title", "Post 2");
    }

    private static long key(Model model) {
        return ((Number) model.getKey()).longValue();
    }

    private long count(String sql) {
        return ((Number) fixtures.real.scalar(sql).orElseThrow()).longValue();
    }

    private void assertNothingWritten() {
        assertEquals(6L, count("select count(*) from posts"));
        assertEquals(1L, count("select count(*) from posts where deleted_at is not null"));
        assertEquals(0L,
                count("select count(*) from posts where views <> 0 or updated_at is not null"));
    }

    @Test
    void findAndFindManyKeepTheEarlierOr() {
        assertTrue(either().find(3).isEmpty());
        assertEquals(2L, key(either().find(2).orElseThrow()));
        assertEquals(1, either().findMany(Arrays.asList(2, 3)).size());
    }

    @Test
    void aPlainWhereKeyInAChainKeepsItsPlace() {
        assertEquals(1, either().whereKey(3).get().size());
    }

    @Test
    void firstOrNewAndFirstOrCreateMatchTheAttributesUnderAnOr() {
        assertEquals(2L, key(either().firstOrNew(Collections.singletonMap("title", "Post 2"))));
        assertEquals(2L, key(either().firstOrCreate(Collections.singletonMap("title", "Post 2"))));
    }

    @Test
    void deleteByIdKeepsTheOrBesideTheGlobalScopes() {
        assertEquals(0, either().toBase().delete(3));
        assertNothingWritten();
    }

    @Test
    void aGroupFromAGlobalScopeRefusesEveryBulkWrite() {
        Post.QUERY.addGlobalScope("grouped", base -> base.groupBy("user_id"));
        DiwanDatabaseErrorCode code = DiwanDatabaseErrorCode.UNSUPPORTED_WRITE_CLAUSE;

        ErrorAsserts.assertCode(code,
                () -> fixtures.posts().query().update(Collections.singletonMap("title", "x")));
        ErrorAsserts.assertCode(code, () -> fixtures.posts().query().increment("views"));
        ErrorAsserts.assertCode(code, () -> fixtures.posts().query().delete());
        assertNothingWritten();
    }

    @Test
    void touchOverARelationWithAnOffsetIsRefused() {
        User user = fixtures.users().query().find(1).orElseThrow();

        HasMany<Post> posts = user.posts();
        posts.getQuery().offset(1);

        ErrorAsserts.assertCode(DiwanDatabaseErrorCode.UNSUPPORTED_WRITE_CLAUSE, posts::touch);
        assertNothingWritten();
    }
}
