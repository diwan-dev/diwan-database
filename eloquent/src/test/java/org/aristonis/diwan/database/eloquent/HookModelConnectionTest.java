// --- about start ---
// desc: Models made or read in a saveOrFail() hook follow the parent's own connection afterwards.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.aristonis.diwan.database.eloquent.FakeDb.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.aristonis.diwan.database.eloquent.KeptConnectionHooksTest.Parent;
import org.aristonis.diwan.database.eloquent.exception.EloquentErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Models a hook makes or reads through a parent that is being saved in a transaction. */
class HookModelConnectionTest extends KeptConnectionTestBase {

    @Override
    void prepare() {
        createTables("main");
        createTables("tenantB");
    }

    @AfterEach
    void forgetListeners() {
        User.QUERY.events().forget();
        Membership.QUERY.events().forget();
        Post.QUERY.events().forget();
    }

    @ParameterizedTest
    @EnumSource(Parent.class)
    void childrenOfACreatedHookSaveAndRefreshAfterTheCommit(Parent parent) {
        User user = newUser(parent);
        List<Post> posts = new ArrayList<>();
        User.QUERY.events().created(created -> {
            Post saved = created.posts().create(row("title", "created"));
            Post made = created.posts().make(row("title", "made"));
            made.save();
            Post read = created.posts().get().get(0);
            posts.addAll(Arrays.asList(saved, made, read));
            for (Post post : posts) {
                rename(post, "title", "inside");
            }
        });

        saveInTenant(user);

        rename(posts.get(0), "title", "first");
        rename(posts.get(1), "title", "second");
        rename(posts.get(2), "title", "third");
        assertEquals(lines("third", "second"), stored("tenantB", "select title from posts"));
        assertNothingWritten("main");
    }

    @ParameterizedTest
    @EnumSource(Parent.class)
    void manyToManyChildrenAndPivotsOfAHookWorkAfterTheCommit(Parent parent) {
        User user = newUser(parent);
        List<Model> models = new ArrayList<>();
        User.QUERY.events().created(created -> {
            Role role = created.roles().create(row("name", "added"));
            Role read = created.roles().get().get(0);
            Model pivot = (Model) read.getRelation("pivot");
            rename(role, "name", "inside");
            assertTrue(filled(pivot, "note", "inside").save());
            models.add(role);
            models.add(pivot);
        });

        saveInTenant(user);

        rename(models.get(0), "name", "renamed");
        assertTrue(filled(models.get(1), "note", "noted").save());
        assertEquals(lines("renamed"), stored("tenantB", "select name from roles"));
        assertEquals(lines("noted"), stored("tenantB", "select note from role_user"));
        assertNothingWritten("main");
    }

    @ParameterizedTest
    @EnumSource(Parent.class)
    void freshAndReplicatedParentsFromAHookWorkAfterTheCommit(Parent parent) {
        User user = newUser(parent);
        List<User> copies = new ArrayList<>();
        User.QUERY.events().created(created -> {
            if (!"new".equals(created.getAttribute("name"))) {
                return;
            }
            User fresh = created.<User>fresh().orElseThrow(IllegalStateException::new);
            User replica = created.replicate();
            replica.forceFill(row("name", "replica"));
            assertTrue(replica.save());
            copies.add(fresh);
            copies.add(replica);
        });

        saveInTenant(user);

        rename(copies.get(0), "name", "fresh");
        rename(copies.get(1), "name", "copied");
        assertEquals(lines("fresh", "copied"), stored("tenantB", "select name from users"));
        assertNothingWritten("main");
    }

    @ParameterizedTest
    @EnumSource(Parent.class)
    void aChildMadeInACreatingHookStaysOnTheParentConnection(Parent parent) {
        // A has-many write refuses a parent without a key, so the parent brings its own.
        User user = filled(newUser(parent), "id", 7);
        List<Post> posts = new ArrayList<>();
        User.QUERY.events().creating(creating -> {
            Post post = creating.posts().make(row("title", "early"));
            assertTrue(post.save());
            posts.add(post);
            return true;
        });

        saveInTenant(user);

        rename(posts.get(0), "title", "renamed");
        assertEquals(lines("renamed"), stored("tenantB", "select title from posts"));
        assertNothingWritten("main");
    }

    @ParameterizedTest
    @EnumSource(Parent.class)
    void aChildIsSavedAgainInTheHookAndRollsBackWithTheParent(Parent parent) {
        User user = newUser(parent);
        User.QUERY.events().created(created -> {
            Post made = created.posts().make(row("title", "made"));
            made.save();
            rename(made, "title", "again");
            Post adopted = filled(new Post(), "title", "adopted");
            created.posts().save(adopted);
            rename(adopted, "title", "adopted again");
            throw new IllegalStateException("roll back");
        });

        assertThrows(IllegalStateException.class, () -> saveInTenant(user));

        assertNothingWritten("main");
        assertNothingWritten("tenantB");
    }

    @ParameterizedTest
    @EnumSource(Parent.class)
    void aChildOfANestedSaveOrFailWorksAfterTheCommit(Parent parent) {
        User user = newUser(parent);
        List<Post> posts = new ArrayList<>();
        User.QUERY.events().created(created -> {
            Post post = created.posts().make(row("title", "nested"));
            assertTrue(post.saveOrFail());
            posts.add(post);
        });

        saveInTenant(user);

        rename(posts.get(0), "title", "renamed");
        assertEquals(lines("renamed"), stored("tenantB", "select title from posts"));
        assertNothingWritten("main");
    }

    @ParameterizedTest
    @EnumSource(Parent.class)
    void aChildOfANestedSaveOrFailIsRefusedAfterTheOuterRollsBack(Parent parent) {
        User user = newUser(parent);
        List<Post> posts = new ArrayList<>();
        User.QUERY.events().created(created -> {
            Post post = created.posts().make(row("title", "nested"));
            post.saveOrFail();
            posts.add(post);
            throw new IllegalStateException("roll back");
        });

        assertThrows(IllegalStateException.class, () -> saveInTenant(user));

        assertEnded(() -> filled(posts.get(0), "title", "lost").save());
        assertNothingWritten("tenantB");
    }

    @ParameterizedTest
    @EnumSource(Parent.class)
    void afterARollbackEveryModelOfTheHookIsRefusedButAReplicaSaves(Parent parent) {
        User user = existingUser(parent);
        insert("tenantB", "posts", row("user_id", 1, "title", "two"));
        insert("tenantB", "posts", row("user_id", 1, "title", "three"));
        List<ModelCollection<Post>> lists = new ArrayList<>();
        List<Post> inserted = new ArrayList<>();
        AtomicBoolean isEntered = new AtomicBoolean();
        User.QUERY.events().saved(saved -> {
            // A post write touches the user, which runs this listener again.
            if (!isEntered.compareAndSet(false, true)) {
                return;
            }
            ModelCollection<Post> found = saved.posts().get();
            rename(found.get(1), "title", "updated");
            assertTrue(found.get(2).delete());
            inserted.add(saved.posts().create(row("title", "inserted")));
            lists.add(found);
            throw new IllegalStateException("roll back");
        });

        assertThrows(IllegalStateException.class, () -> saveInTenant(user));
        User.QUERY.events().forget();

        Post read = lists.get(0).get(0);
        for (Post post : Arrays.asList(
                read, lists.get(0).get(1), lists.get(0).get(2), inserted.get(0))) {
            assertEnded(() -> filled(post, "title", "lost").save());
        }
        assertEnded(() -> read.refresh());
        assertEnded(() -> read.load("user"));
        assertEnded(() -> lists.get(0).fresh());
        Post replica = read.replicate();
        replica.forceFill(row("title", "copy"));
        assertTrue(replica.save());
        assertEquals(lines("old", "two", "three", "copy"),
                stored("tenantB", "select title from posts order by id"));
        assertNothingWritten("main");
    }

    @ParameterizedTest
    @EnumSource(Parent.class)
    void aModelFromAHookIsRefusedAfterTheCallersTransactionRollsBack(Parent parent) {
        User user = newUser(parent);
        List<Post> posts = new ArrayList<>();
        User.QUERY.events().created(created -> posts.add(
                created.posts().create(row("title", "created"))));

        assertThrows(IllegalStateException.class,
                () -> manager.connection("tenantB").transaction(c -> {
                    saveInTenant(user);
                    throw new IllegalStateException("roll back");
                }));

        assertEnded(() -> filled(posts.get(0), "title", "lost").save());
        assertNothingWritten("tenantB");
    }

    @ParameterizedTest
    @EnumSource(Parent.class)
    void aModelFromAHookSavesAfterTheCallersTransactionCommits(Parent parent) {
        User user = newUser(parent);
        List<Post> posts = new ArrayList<>();
        User.QUERY.events().created(created -> posts.add(
                created.posts().create(row("title", "created"))));

        manager.connection("tenantB").transaction(c -> {
            saveInTenant(user);
            return null;
        });

        rename(posts.get(0), "title", "renamed");
        assertEquals(lines("renamed"), stored("tenantB", "select title from posts"));
        assertNothingWritten("main");
    }

    @ParameterizedTest
    @EnumSource(Parent.class)
    void anOwnersHookWorksWhenAHookReboundTheSavedModel(Parent parent) {
        existingUser(parent);
        Post post = manager.usingConnection("tenantB", () -> {
            Post found = postEntry(parent).query().findOrFail(1);
            found.load("user");
            return found;
        });
        List<Role> roles = new ArrayList<>();
        Post.QUERY.events().saved(
                saved -> saved.setConnection(manager.query("tenantB")));
        ((User) post.getRelation("user")).onSaved =
                owner -> roles.add(owner.roles().create(row("name", "from owner")));
        filled(post, "title", "changed");

        manager.usingConnection("tenantB", () -> {
            post.saveOrFail();
        });

        rename(roles.get(0), "name", "renamed");
        assertEquals(lines("renamed"), stored("tenantB", "select name from roles"));
    }

    @ParameterizedTest
    @EnumSource(Parent.class)
    void anAfterCommitListenerSavesAChildOfTheHook(Parent parent) {
        User user = newUser(parent);
        List<Post> posts = new ArrayList<>();
        User.QUERY.events().created(created -> posts.add(
                created.posts().create(row("title", "created"))));
        User.QUERY.events().afterCommit().saved(
                saved -> rename(posts.get(0), "title", "committed"));

        saveInTenant(user);

        assertEquals(lines("committed"), stored("tenantB", "select title from posts"));
        assertNothingWritten("main");
    }

    @ParameterizedTest
    @EnumSource(Parent.class)
    void aListReloadedInAHookWorksAfterTheCommit(Parent parent) {
        User user = newUser(parent);
        List<Post> posts = new ArrayList<>();
        User.QUERY.events().created(created -> {
            created.posts().create(row("title", "created"));
            posts.add(created.posts().get().fresh().get(0));
        });

        saveInTenant(user);

        rename(posts.get(0), "title", "renamed");
        assertEquals(lines("renamed"), stored("tenantB", "select title from posts"));
        assertNothingWritten("main");
    }

    @ParameterizedTest
    @EnumSource(Parent.class)
    void aModelInsertedByATouchedOwnerIsRefusedAfterTheRollback(Parent parent) {
        existingUser(parent);
        Post post = manager.usingConnection("tenantB", () -> {
            Post found = postEntry(parent).query().findOrFail(1);
            found.load("user");
            return found;
        });
        List<Role> roles = new ArrayList<>();
        ((User) post.getRelation("user")).onSaved = owner -> {
            roles.add(owner.roles().create(row("name", "from owner")));
            throw new IllegalStateException("roll back");
        };
        filled(post, "title", "changed");

        assertThrows(IllegalStateException.class,
                () -> manager.usingConnection("tenantB", () -> {
                    post.saveOrFail();
                }));

        assertEnded(() -> filled(roles.get(0), "name", "lost").save());
        assertEquals(lines(), stored("tenantB", "select name from roles"));
    }

    @ParameterizedTest
    @EnumSource(Parent.class)
    void aRolledBackChildRefusesRelationWritesButItsReplicaSaves(Parent parent) {
        User user = newUser(parent);
        List<User> children = new ArrayList<>();
        User.QUERY.events().created(created -> {
            if (!"new".equals(created.getAttribute("name"))) {
                return;
            }
            User child = created.replicate();
            child.forceFill(row("name", "child"));
            child.save();
            children.add(child);
            throw new IllegalStateException("roll back");
        });

        assertThrows(IllegalStateException.class, () -> saveInTenant(user));
        User.QUERY.events().forget();

        User child = children.get(0);
        // The rollback took the child's key back, so the relation refuses before any connection.
        assertKeyMissing(() -> child.posts().create(row("title", "orphan")));
        assertKeyMissing(() -> child.posts().save(filled(new Post(), "title", "orphan")));
        assertEnded(child::save);
        User replica = child.replicate();
        assertTrue(replica.save());
        assertEquals(lines("child"), stored("tenantB", "select name from users"));
        assertEquals(lines(), stored("tenantB", "select title from posts"));
        assertNothingWritten("main");
    }

    @ParameterizedTest
    @EnumSource(Parent.class)
    void aPivotKeptFromAPlainAttachSavesAfterwards(Parent parent) {
        User user = existingUser(parent);
        insert("tenantB", "roles", row("name", "first"));
        insert("tenantB", "roles", row("name", "second"));
        List<Membership> pivots = new ArrayList<>();
        Membership.QUERY.events().created(pivots::add);

        manager.usingConnection("tenantB", () -> user.memberships().attach(Arrays.asList(1, 2)));

        assertTrue(filled(pivots.get(0), "note", "kept").save());
        assertEquals(lines("kept", "null"),
                stored("tenantB", "select note from role_user order by role_id"));
        assertNothingWritten("main");
    }

    @Test
    void aModelTheUserBoundToTheTransactionIsStillRefusedAfterIt() {
        User user = newUser(Parent.BOUND_TO_FACTORY);
        List<Post> posts = new ArrayList<>();
        User.QUERY.events().created(created -> {
            Post post = Post.QUERY.on(manager.query("tenantB")).on(created.getConnection())
                    .make(row("title", "bound"));
            post.save();
            posts.add(post);
        });

        saveInTenant(user);

        assertEnded(() -> filled(posts.get(0), "title", "late").save());
    }

    private void saveInTenant(User user) {
        manager.usingConnection("tenantB", () -> {
            user.saveOrFail();
        });
    }

    private static void rename(Model model, String column, String value) {
        model.forceFill(row(column, value));
        assertTrue(model.save());
        model.refresh();
        assertEquals(value, model.getAttribute(column));
    }

    private static void assertEnded(Executable work) {
        DiwanDatabaseException refused = assertThrows(DiwanDatabaseException.class, work);
        assertEquals(DiwanDatabaseErrorCode.CALLBACK_CONNECTION_ENDED, refused.errorCode());
    }

    private static void assertKeyMissing(Executable work) {
        DiwanDatabaseException refused = assertThrows(DiwanDatabaseException.class, work);
        assertEquals(EloquentErrorCode.MODEL_KEY_MISSING, refused.errorCode());
    }

    private ModelQuery<Post> postEntry(Parent parent) {
        if (parent == Parent.BOUND_TO_FACTORY) {
            return Post.QUERY.on(manager.query("tenantB"));
        }
        return parent == Parent.OWN_RESOLVER
                ? Post.QUERY.using(ConnectionResolver.of(manager)) : Post.QUERY;
    }

    private User newUser(Parent parent) {
        return filled(entryFor(parent).newModel(), "name", "new");
    }

    private ModelQuery<User> entryFor(Parent parent) {
        ConnectionResolver resolver = ConnectionResolver.of(manager);
        if (parent == Parent.BOUND_TO_FACTORY) {
            return User.QUERY.on(manager.query("tenantB"));
        }
        if (parent == Parent.OWN_RESOLVER) {
            return User.QUERY.using(resolver);
        }
        installation = ConnectionResolver.setDefault(resolver);
        return User.QUERY;
    }

    // A saved user of tenantB with one post, loaded and then changed, so a save writes it.
    private User existingUser(Parent parent) {
        insert("tenantB", "users", row("name", "old"));
        insert("tenantB", "posts", row("user_id", 1, "title", "old"));
        ModelQuery<User> users = entryFor(parent);
        User user = manager.usingConnection("tenantB", () -> users.query().findOrFail(1));
        return filled(user, "name", "changed");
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
