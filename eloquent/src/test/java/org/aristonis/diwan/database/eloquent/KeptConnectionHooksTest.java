// --- about start ---
// desc: Children written in a parent's hooks or made for it end up on the parent's connection.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.aristonis.diwan.database.eloquent.FakeDb.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Children written while their parent is being saved, or made before it is. */
class KeptConnectionHooksTest extends KeptConnectionTestBase {

    /** How the parent finds its connection. */
    enum Parent {
        DEFAULT_RESOLVER, OWN_RESOLVER, BOUND_TO_FACTORY
    }

    @Override
    void prepare() {
        createTables("main");
        createTables("tenantB");
    }

    @AfterEach
    void forgetListeners() {
        User.QUERY.events().forget();
    }

    @ParameterizedTest
    @EnumSource(Parent.class)
    void childrenSavedInACreatedHookStayOnTheParentConnectionAfterTheCommit(Parent parent) {
        User user = newUser(parent);
        Post post = filled(new Post(), "title", "added");
        Role role = filled(new Role(), "name", "added");
        User.QUERY.events().created(created -> {
            created.posts().save(post);
            created.roles().save(role);
        });

        manager.usingConnection("tenantB", () -> {
            user.saveOrFail();
        });
        filled(post, "title", "renamed").save();
        filled(role, "name", "renamed").save();

        assertEquals(lines("1:renamed"), stored("tenantB", "select user_id, title from posts"));
        assertEquals(lines("renamed"), stored("tenantB", "select name from roles"));
        assertEquals(lines("1:1"), stored("tenantB", "select user_id, role_id from role_user"));
        assertNothingWritten("main");
    }

    @ParameterizedTest
    @EnumSource(Parent.class)
    void childrenSavedInACreatedHookRollBackWithTheParent(Parent parent) {
        User user = newUser(parent);
        User.QUERY.events().created(created -> {
            created.posts().save(filled(new Post(), "title", "added"));
            created.roles().save(filled(new Role(), "name", "added"));
            throw new IllegalStateException("roll back");
        });

        assertThrows(IllegalStateException.class, () -> manager.usingConnection("tenantB", () -> {
            user.saveOrFail();
        }));

        assertNothingWritten("main");
        assertNothingWritten("tenantB");
    }

    @Test
    void aChildMadeForAnUnsavedParentFollowsTheDefaultOfTheSave() {
        installation = ConnectionResolver.setDefault(ConnectionResolver.of(manager));
        User user = filled(new User(), "id", 1);
        Post post = user.posts().make(row("title", "made"));

        manager.usingConnection("tenantB", () -> {
            post.save();
        });

        assertEquals(lines("1:made"), stored("tenantB", "select user_id, title from posts"));
        assertNothingWritten("main");
    }

    private User newUser(Parent parent) {
        ConnectionResolver resolver = ConnectionResolver.of(manager);
        User user;
        if (parent == Parent.BOUND_TO_FACTORY) {
            user = User.QUERY.on(manager.query("tenantB")).newModel();
        } else if (parent == Parent.OWN_RESOLVER) {
            user = User.QUERY.using(resolver).newModel();
        } else {
            installation = ConnectionResolver.setDefault(resolver);
            user = User.QUERY.newModel();
        }
        return filled(user, "name", "new");
    }

    private void createTables(String connection) {
        String id = "id integer primary key autoincrement";
        for (String table : Arrays.asList(
                "users (" + id + ", name text, created_at text, updated_at text)",
                "posts (" + id + ", user_id integer, title text)",
                "roles (" + id + ", name text)",
                "role_user (user_id integer, role_id integer, note text)")) {
            manager.connection(connection).statement("create table " + table);
        }
    }

    private void assertNothingWritten(String connection) {
        for (String table : Arrays.asList("users", "posts", "roles", "role_user")) {
            assertEquals(lines(), stored(connection, "select * from " + table),
                    connection + "." + table);
        }
    }
}
