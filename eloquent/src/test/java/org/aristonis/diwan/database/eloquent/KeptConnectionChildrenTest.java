// --- about start ---
// desc: Children written through a relation stay on the parent's connection.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.aristonis.diwan.database.eloquent.FakeDb.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Collections;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.eloquent.exception.EloquentErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.exception.UniqueConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Children written through a relation go to the connection of their parent. */
class KeptConnectionChildrenTest extends KeptConnectionTestBase {

    // ---- writing children ----

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void childrenWrittenThroughARelationGoToTheParentConnection(Lookup lookup) {
        use(lookup);
        User user = tenantUser();

        Post created = user.posts().create(row("title", "created"));
        Post saved = filled(entry(Post.QUERY).newModel(), "title", "saved");
        user.posts().save(saved);
        user.posts().saveMany(Collections.singletonList(
                filled(entry(Post.QUERY).newModel(), "title", "many")));
        user.posts().createMany(Collections.singletonList(row("title", "records")));
        user.comments().create(row("body", "added"));
        created.forceFill(row("title", "created-again")).save();
        saved.delete();

        assertMainUntouched();
        assertEquals(lines("1:1:tenant-post", "2:1:tenant-second", "3:1:created-again",
                "5:1:many", "6:1:records"), posts("tenantB"));
        assertEquals(lines("1:tenant-comment", "2:added"),
                stored("tenantB", "select id, body from comments order by id"));
    }

    @Test
    void aPlainNewChildSavedThroughARelationGoesToTheParentConnection() {
        use(Lookup.DEFAULT_RESOLVER);
        User user = tenantUser();

        Post post = user.posts().save(filled(new Post(), "title", "saved"));
        post.forceFill(row("title", "renamed")).save();

        assertMainUntouched();
        assertEquals(lines("1:1:tenant-post", "2:1:tenant-second", "3:1:renamed"),
                posts("tenantB"));
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void aChildBoundToAnotherResolverStaysOnItWhenSavedThroughARelation(Lookup lookup) {
        use(lookup);
        ConnectionResolver other =
                new ConnectionResolver().register("default", manager.query("main"));
        Post post = Post.QUERY.using(other).newModel();

        tenantUser().posts().save(filled(post, "title", "elsewhere"));

        assertEquals(lines("1:1:main-post", "2:1:main-second", "3:1:elsewhere"), posts("main"));
        assertEquals(lines("1:1:tenant-post", "2:1:tenant-second"), posts("tenantB"));
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void aChildMadeThroughARelationIsSavedOnTheParentConnection(Lookup lookup) {
        use(lookup);
        User user = tenantUser();

        Post made = user.posts().make(row("title", "made"));
        assertEquals(lines("1:1:tenant-post", "2:1:tenant-second"), posts("tenantB"));
        made.save();

        assertMainUntouched();
        assertEquals(lines("1:1:tenant-post", "2:1:tenant-second", "3:1:made"), posts("tenantB"));
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void aChildWhoseSaveThroughARelationIsVetoedKeepsNoConnection(Lookup lookup) {
        use(lookup);
        User user = tenantUser();
        Post post = filled(entry(Post.QUERY).newModel(), "title", "veto");
        Role role = filled(entry(Role.QUERY).newModel(), "name", "veto");

        user.posts().save(post);
        user.roles().save(role);
        assertFalse(post.exists() || role.exists());
        filled(post, "title", "saved").save();
        filled(role, "name", "saved").save();

        assertEquals(lines("1:1:main-post", "2:1:main-second", "3:1:saved"), posts("main"));
        assertEquals(lines("1:main-role", "2:main-spare", "3:saved"), roles("main"));
        assertEquals(lines("1:1:tenant-post", "2:1:tenant-second"), posts("tenantB"));
        assertEquals(lines("1:tenant-role", "2:tenant-spare"), roles("tenantB"));
    }

    // With an own resolver the made child is bound to the parent's factory, so only this case
    // moves.
    @Test
    void aChildWhoseCreateThroughARelationIsVetoedKeepsNoConnection() {
        use(Lookup.DEFAULT_RESOLVER);
        User user = tenantUser();

        Post post = user.posts().create(row("title", "veto"));
        Role role = user.roles().create(row("name", "veto"));
        assertFalse(post.exists() || role.exists());
        filled(post, "title", "created").save();
        filled(role, "name", "created").save();

        assertEquals(lines("1:1:main-post", "2:1:main-second", "3:1:created"), posts("main"));
        assertEquals(lines("1:main-role", "2:main-spare", "3:created"), roles("main"));
        assertEquals(lines("1:1:tenant-post", "2:1:tenant-second"), posts("tenantB"));
        assertEquals(lines("1:tenant-role", "2:tenant-spare"), roles("tenantB"));
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void aChildWhoseInsertFailsKeepsNoConnection(Lookup lookup) {
        use(lookup);
        User user = tenantUser();
        Post child = filled(entry(Post.QUERY).newModel(), "title", "tenant-post");

        assertThrows(UniqueConstraintViolationException.class, () -> user.posts().save(child));
        child.forceFill(row("title", "retried")).save();

        assertEquals(lines("1:1:main-post", "2:1:main-second", "3:1:retried"), posts("main"));
        assertEquals(lines("1:1:tenant-post", "2:1:tenant-second"), posts("tenantB"));
    }

    private User boundTenantUser() {
        return User.QUERY.on(manager.query("tenantB")).query().findOrFail(1);
    }

    // ---- saving a new child of a bound parent ----

    @Test
    void plainChildrenSavedByAParentBoundToAFactoryGoToThatFactory() {
        use(Lookup.DEFAULT_RESOLVER);
        User user = boundTenantUser();
        Post one = filled(new Post(), "title", "one");
        Post two = filled(new Post(), "title", "two");
        Post latest = filled(new Post(), "title", "latest");
        Role role = filled(new Role(), "name", "saved");
        Comment comment = filled(new Comment(), "body", "added");

        user.posts().save(one);
        user.posts().saveMany(Collections.singletonList(two));
        user.latest().save(latest);
        user.roles().save(role);
        user.comments().save(comment);

        assertMainUntouched();
        assertEquals(lines("1:1:tenant-post", "2:1:tenant-second", "3:1:one", "4:1:two",
                "5:1:latest"), posts("tenantB"));
        assertEquals(lines("1:tenant-role", "2:tenant-spare", "3:saved"), roles("tenantB"));
        assertEquals(lines("1:1:tenant-note", "1:3:null"), links("tenantB"));
        assertEquals(lines("1:tenant-comment", "2:added"),
                stored("tenantB", "select id, body from comments order by id"));

        filled(one, "title", "one-again").save();
        filled(two, "title", "two-again").save();
        filled(latest, "title", "latest-again").save();
        filled(role, "name", "saved-again").save();
        filled(comment, "body", "added-again").save();

        assertMainUntouched();
        assertEquals(lines("1:1:tenant-post", "2:1:tenant-second", "3:1:one-again",
                "4:1:two-again", "5:1:latest-again"), posts("tenantB"));
        assertEquals(lines("1:tenant-role", "2:tenant-spare", "3:saved-again"),
                roles("tenantB"));
        assertEquals(lines("1:tenant-comment", "2:added-again"),
                stored("tenantB", "select id, body from comments order by id"));
    }

    @Test
    void aVetoedChildOfABoundParentStaysUnbound() {
        use(Lookup.DEFAULT_RESOLVER);
        User user = boundTenantUser();
        Post post = filled(new Post(), "title", "veto");
        Role role = filled(new Role(), "name", "veto");

        user.posts().save(post);
        user.roles().save(role);
        assertFalse(post.exists() || role.exists());
        filled(post, "title", "saved").save();
        filled(role, "name", "saved").save();

        assertEquals(lines("1:1:main-post", "2:1:main-second", "3:1:saved"), posts("main"));
        assertEquals(lines("1:main-role", "2:main-spare", "3:saved"), roles("main"));
        assertEquals(lines("1:1:tenant-post", "2:1:tenant-second"), posts("tenantB"));
        assertEquals(lines("1:tenant-role", "2:tenant-spare"), roles("tenantB"));
    }

    @Test
    void aRefusedChildOfABoundParentStaysUnbound() {
        use(Lookup.DEFAULT_RESOLVER);
        User user = boundTenantUser();
        Post child = filled(new Post(), "title", "tenant-post");

        assertThrows(UniqueConstraintViolationException.class, () -> user.posts().save(child));
        filled(child, "title", "retried").save();

        assertEquals(lines("1:1:main-post", "2:1:main-second", "3:1:retried"), posts("main"));
        assertEquals(lines("1:1:tenant-post", "2:1:tenant-second"), posts("tenantB"));
    }

    @Test
    void aChildWithAConnectionOfItsOwnIsNotMovedByABoundParent() {
        use(Lookup.DEFAULT_RESOLVER);
        User user = boundTenantUser();
        Post existing = Post.QUERY.query().findOrFail(1);
        MainPost declared = filled(new MainPost(), "title", "declared");
        Post bound = filled(new Post(), "title", "bound");
        bound.setConnection(manager.query("main"));

        user.posts().save(filled(existing, "title", "existing"));
        user.mainPosts().save(declared);
        user.posts().save(bound);
        filled(declared, "title", "declared-again").save();
        filled(bound, "title", "bound-again").save();

        assertEquals(lines("1:1:existing", "2:1:main-second", "3:1:declared-again",
                "4:1:bound-again"), posts("main"));
        assertEquals(lines("1:1:tenant-post", "2:1:tenant-second"), posts("tenantB"));
    }

    @Test
    void childrenSavedByAParentBoundToATransactionRollBackWithIt() {
        use(Lookup.DEFAULT_RESOLVER);
        Connection tenant = manager.connection("tenantB");

        assertThrows(IllegalStateException.class, () -> tenant.transaction(c -> {
            User user = User.QUERY.on(c).query().findOrFail(1);
            user.posts().save(filled(new Post(), "title", "saved"));
            user.roles().save(filled(new Role(), "name", "saved"));
            assertEquals(3, c.select("select id from posts").toMaps().size());
            assertEquals(3, c.select("select id from roles").toMaps().size());
            throw new IllegalStateException("roll back");
        }));

        assertMainUntouched();
        assertEquals(lines("1:1:tenant-post", "2:1:tenant-second"), posts("tenantB"));
        assertEquals(lines("1:tenant-role", "2:tenant-spare"), roles("tenantB"));
        assertEquals(lines("1:1:tenant-note"), links("tenantB"));
    }

    @Test
    void plainChildrenOfAParentWithItsOwnResolverUseThatResolver() {
        use(Lookup.OWN_RESOLVER);
        User user = tenantUser();
        Post post = filled(new Post(), "title", "saved");
        Role role = filled(new Role(), "name", "saved");

        user.posts().save(post);
        user.roles().save(role);
        filled(post, "title", "renamed").save();
        filled(role, "name", "renamed").save();

        assertMainUntouched();
        assertEquals(lines("1:1:tenant-post", "2:1:tenant-second", "3:1:renamed"),
                posts("tenantB"));
        assertEquals(lines("1:tenant-role", "2:tenant-spare", "3:renamed"), roles("tenantB"));
    }

    @Test
    void aVetoedChildOfAParentWithItsOwnResolverHasNoConnectionAgain() {
        use(Lookup.OWN_RESOLVER);
        User user = tenantUser();
        Post post = filled(new Post(), "title", "veto");

        user.posts().save(post);
        filled(post, "title", "saved");
        DiwanDatabaseException e = assertThrows(DiwanDatabaseException.class, post::save);

        assertEquals(EloquentErrorCode.NO_CONNECTION_FOR_MODEL, e.errorCode());
    }

    @Test
    void aPlainChildTakesTheResolverOfItsParent() {
        ModelQuery<User> users = User.QUERY.using(ownResolverUnderAnotherDefault());
        User user = inTenant(() -> users.query().findOrFail(1));

        Post post = user.posts().save(filled(new Post(), "title", "saved"));
        Role role = user.roles().save(filled(new Role(), "name", "saved"));
        filled(post, "title", "renamed").save();
        filled(role, "name", "renamed").save();

        assertMainUntouched();
        assertEquals(lines("1:1:tenant-post", "2:1:tenant-second", "3:1:renamed"),
                posts("tenantB"));
        assertEquals(lines("1:tenant-role", "2:tenant-spare", "3:renamed"), roles("tenantB"));
    }

    @Test
    void aVetoedPlainChildGoesBackToTheDefaultResolver() {
        ModelQuery<User> users = User.QUERY.using(ownResolverUnderAnotherDefault());
        User user = inTenant(() -> users.query().findOrFail(1));
        Post post = filled(new Post(), "title", "veto");
        Role role = filled(new Role(), "name", "veto");

        user.posts().save(post);
        user.roles().save(role);
        assertFalse(post.exists() || role.exists());
        filled(post, "title", "saved").save();
        filled(role, "name", "saved").save();

        assertEquals(lines("1:1:main-post", "2:1:main-second", "3:1:saved"), posts("main"));
        assertEquals(lines("1:main-role", "2:main-spare", "3:saved"), roles("main"));
        assertEquals(lines("1:1:tenant-post", "2:1:tenant-second"), posts("tenantB"));
        assertEquals(lines("1:tenant-role", "2:tenant-spare"), roles("tenantB"));
    }

    // Returns a resolver of the manager while the process default is a different one, on main.
    private ConnectionResolver ownResolverUnderAnotherDefault() {
        ConnectionResolver other =
                new ConnectionResolver().register("other", manager.query("main"));
        other.setDefaultConnection("other");
        installation = ConnectionResolver.setDefault(other);
        return ConnectionResolver.of(manager);
    }

    // ---- made and default models ----

    @Test
    void aChildMadeForAParentNamingItsConnectionFollowsTheDefaultWhenSaved() {
        use(Lookup.DEFAULT_RESOLVER);
        Post made = TenantUser.QUERY.query().findOrFail(1).posts().make(row("title", "made"));

        inTenant(made::save);

        assertEquals(lines("1:1:main-post", "2:1:main-second"), posts("main"));
        assertEquals(lines("1:1:tenant-post", "2:1:tenant-second", "3:1:made"), posts("tenantB"));
    }

    @Test
    void defaultModelsFollowTheDefaultWhenSaved() {
        use(Lookup.DEFAULT_RESOLVER);
        User user = filled(new User(), "id", 9);
        Post orphan = filled(new Post(), "user_id", 99);
        Post one = filled(user.latest().withDefault().getResults(), "title", "drafted");
        Comment morph = filled(user.morphOne(Comment.class, "commentable").withDefault()
                .getResults(), "body", "added");
        User owner = filled(orphan.user().withDefault().getResults(), "name", "added");

        inTenant(() -> one.save() && morph.save() && owner.save());

        assertMainUntouched();
        assertEquals(lines("1:1:tenant-post", "2:1:tenant-second", "3:9:drafted"),
                posts("tenantB"));
        assertEquals(lines("1:tenant-comment", "2:added"),
                stored("tenantB", "select id, body from comments order by id"));
        assertEquals(lines("1:tenant-one", "2:added"),
                stored("tenantB", "select id, name from users order by id"));
    }
}
