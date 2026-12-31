// --- about start ---
// desc: Tests that the matches a relation adds itself keep the "or" the caller wrote.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.Collections;
import org.aristonis.diwan.database.eloquent.ScopeFixtures.Country;
import org.aristonis.diwan.database.eloquent.ScopeFixtures.Post;
import org.aristonis.diwan.database.eloquent.ScopeFixtures.Role;
import org.aristonis.diwan.database.eloquent.ScopeFixtures.User;
import org.aristonis.diwan.database.eloquent.exception.ModelNotFoundException;
import org.aristonis.diwan.database.eloquent.relations.BelongsToMany;
import org.aristonis.diwan.database.eloquent.relations.HasManyThrough;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * User 1 has the roles admin (1), viewer (3) and owner (4). Country 1 has the live posts 1, 2
 * and 3. The "or" of each test matches two of them.
 */
class RelationKeyConditionTest {

    private ScopeFixtures fixtures;

    @BeforeEach
    void open() throws SQLException {
        fixtures = ScopeFixtures.open();
        fixtures.seed();
        fixtures.insert("roles", "id", 3, "name", "viewer");
        fixtures.insert("roles", "id", 4, "name", "owner");
        fixtures.insert("role_user", "user_id", 1, "role_id", 3);
        fixtures.insert("role_user", "user_id", 1, "role_id", 4);
    }

    @AfterEach
    void close() throws SQLException {
        ScopeFixtures.clearScopes();
        fixtures.close();
    }

    private BelongsToMany<Role> roles() {
        User user = fixtures.users().query().find(1).orElseThrow();
        return user.roles();
    }

    private HasManyThrough<Post> posts() {
        Country country = fixtures.countries().query().find(1).orElseThrow();
        return country.posts();
    }

    private BelongsToMany<Role> adminOrViewer() {
        return roles().where("roles.name", "admin").orWhere("roles.name", "viewer");
    }

    private static long key(Model model) {
        return ((Number) model.getKey()).longValue();
    }

    @Test
    void findOnAManyToManyKeepsTheEarlierOr() {
        BelongsToMany<Role> roles = adminOrViewer();

        assertTrue(roles.find(4).isEmpty());
        assertEquals(1, roles.findMany(Arrays.asList(1, 4)).size());
    }

    @Test
    void firstOrCreateOnAManyToManyReturnsOnlyAMatchOfTheAttributes() {
        BelongsToMany<Role> roles = adminOrViewer();

        assertEquals(3L, key(roles.firstOrCreate(Collections.singletonMap("name", "viewer"))));
    }

    @Test
    void firstOrCreateBracketsAnOrWrittenOnTheRelationQuery() {
        BelongsToMany<Role> roles = roles();
        roles.getQuery().where("roles.name", "admin").orWhere("roles.name", "viewer");

        assertEquals(3L, key(roles.firstOrCreate(Collections.singletonMap("name", "viewer"))));
    }

    @Test
    void findAndFindSoleOnAThroughRelationKeepTheEarlierOr() {
        HasManyThrough<Post> posts = posts()
                .where("posts.title", "Post 1")
                .orWhere("posts.title", "Post 2");

        assertTrue(posts.find(3).isEmpty());
        assertThrows(ModelNotFoundException.class, () -> posts.findSole(3));
    }

    @Test
    void aThroughRelationBracketsAnOrWrittenOnItsQuery() {
        HasManyThrough<Post> posts = posts();
        posts.getQuery().where("posts.title", "Post 1").orWhere("posts.title", "Post 2");

        assertThrows(ModelNotFoundException.class, () -> posts.findSole(3));
        assertEquals(2L, key(posts.firstOrNew(Collections.singletonMap("title", "Post 2"))));
    }
}
