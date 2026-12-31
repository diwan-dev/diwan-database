// --- about start ---
// desc: Relations are read and touched on the connection their model was loaded from.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.aristonis.diwan.database.eloquent.FakeDb.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Relations of a model run on the connection that model was loaded from. */
class KeptConnectionRelationsTest extends KeptConnectionTestBase {

    private static List<String> values(Object models, String attribute) {
        List<String> values = new ArrayList<>();
        for (Object model : (Iterable<?>) models) {
            values.add(String.valueOf(((Model) model).getAttribute(attribute)));
        }
        return values;
    }

    private static String value(Object model, String attribute) {
        return String.valueOf(((Model) model).getAttribute(attribute));
    }

    private void assertTenantRelations(User user) {
        assertEquals(lines("tenant-post", "tenant-second"),
                values(user.getRelationValue("posts"), "title"));
        assertEquals("tenant-second", value(user.getRelationValue("latest"), "title"));
        assertEquals(lines("tenant-role"), values(user.getRelationValue("roles"), "name"));
        assertEquals(lines("tenant-comment"), values(user.getRelationValue("comments"), "body"));
        assertEquals(lines("tenant-tag"), values(user.getRelationValue("tags"), "name"));
    }

    // ---- reading ----

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void lazyRelationsReadAfterTheBlockComeFromTheParentConnection(Lookup lookup) {
        use(lookup);
        User user = tenantUser();

        assertTenantRelations(user);
        Model pivot = (Model) user.roles().get().get(0).getRelation("pivot");
        assertEquals("tenant-note", pivot.getAttribute("note"));
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void eagerRelationsRunAfterTheBlockComeFromTheQueryConnection(Lookup lookup) {
        use(lookup);
        EloquentBuilder<User> query = inTenant(() -> entry(User.QUERY).query()
                .with("posts", "latest", "roles", "comments", "tags"));

        assertTenantRelations(query.findOrFail(1));
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void belongsToAndMorphToReadTheOwnerFromTheChildConnection(Lookup lookup) {
        use(lookup);
        Post post = inTenant(() -> entry(Post.QUERY).query().findOrFail(1));
        Comment comment = inTenant(() -> entry(Comment.QUERY).query().findOrFail(1));
        Comment eager = inTenant(() -> entry(Comment.QUERY).query().with("commentable"))
                .findOrFail(1);

        assertEquals("tenant-one", value(post.getRelationValue("user"), "name"));
        assertEquals("tenant-one", value(comment.getRelationValue("commentable"), "name"));
        assertEquals("tenant-one", value(eager.getRelation("commentable"), "name"));
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void aThroughRelationReadsFromTheParentConnection(Lookup lookup) {
        use(lookup);
        Team team = inTenant(() -> entry(Team.QUERY).query().findOrFail(1));

        assertEquals(lines("tenant-post", "tenant-second"), values(team.posts().get(), "title"));
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void aggregatesAndExistenceRunOnTheParentConnection(Lookup lookup) {
        use(lookup);
        User user = tenantUser();
        EloquentBuilder<User> query = inTenant(() -> entry(User.QUERY).query()
                .whereHas("posts", posts -> posts.where("title", "tenant-post"))
                .withCount("posts"));

        user.loadSum("posts", "votes");

        assertEquals("7", value(user, "posts_sum_votes"));
        assertEquals(lines("tenant-one"), values(query.get(), "name"));
        assertEquals("2", value(query.get().get(0), "posts_count"));
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void aReloadedListComesFromTheConnectionItsModelsWereLoadedFrom(Lookup lookup) {
        use(lookup);
        ModelCollection<User> users = inTenant(() -> entry(User.QUERY).query().get());
        ModelCollection<Post> related = tenantUser().posts().get();

        assertEquals(lines("tenant-one"), values(users.fresh(), "name"));
        assertEquals(lines("tenant-post", "tenant-second"), values(related.fresh(), "title"));
    }

    @Test
    void aReloadedListOfAModelBoundToAnotherDatabaseReadsThatDatabase() {
        use(Lookup.DEFAULT_RESOLVER);
        ModelCollection<User> users = User.QUERY.query().get();
        users.get(0).setConnection(manager.query("tenantB"));

        assertEquals(lines("tenant-one"), values(users.fresh(), "name"));
    }

    @Test
    void aRelatedClassWithItsOwnConnectionStaysOnIt() {
        use(Lookup.DEFAULT_RESOLVER);
        User user = tenantUser();

        assertEquals(lines("main-post", "main-second"), values(user.mainPosts().get(), "title"));
        MainPost created = user.mainPosts().create(row("title", "added"));
        created.forceFill(row("title", "renamed")).save();

        assertEquals(lines("1:1:main-post", "2:1:main-second", "3:1:renamed"), posts("main"));
        assertEquals(lines("1:1:tenant-post", "2:1:tenant-second"), posts("tenantB"));
    }

    @Test
    void aParentClassWithItsOwnConnectionLeavesItsRelativesOnTheDefault() {
        use(Lookup.DEFAULT_RESOLVER);
        TenantUser user = TenantUser.QUERY.query().findOrFail(1);

        assertEquals("tenant-one", user.getAttribute("name"));
        assertEquals(lines("main-post", "main-second"), values(user.posts().get(), "title"));
        user.posts().save(filled(new Post(), "title", "saved"));
        user.posts().create(row("title", "created"));

        assertEquals(lines("1:1:main-post", "2:1:main-second", "3:1:saved", "4:1:created"),
                posts("main"));
        assertEquals(lines("1:1:tenant-post", "2:1:tenant-second"), posts("tenantB"));
    }

    // ---- automatic eager loading ----

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void automaticLoadingAfterTheBlockRunsOneQueryOnTheGroupConnection(Lookup lookup) {
        use(lookup);
        addSecondUser("main", "main");
        addSecondUser("tenantB", "tenant");
        ModelQuery.automaticallyEagerLoadRelationships(true);
        ModelCollection<User> users =
                inTenant(() -> entry(User.QUERY).query().orderBy("id").get());
        List<String> selects = postSelects();

        List<String> first = values(users.get(0).getRelationValue("posts"), "title");
        List<String> second = values(users.get(1).getRelation("posts"), "title");

        assertEquals(lines("tenant-post", "tenant-second"), first);
        assertEquals(lines("tenant-other"), second);
        assertEquals(lines("tenantB"), selects);
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void aCombinedListLoadsEachDatabaseFromItsOwnRows(Lookup lookup) {
        use(lookup);
        addSecondUser("main", "main");
        addSecondUser("tenantB", "tenant");
        List<User> both = new ArrayList<>();
        entry(User.QUERY).query().orderBy("id").get().forEach(both::add);
        inTenant(() -> entry(User.QUERY).query().orderBy("id").get()).forEach(both::add);

        assertEachDatabaseLoadsItsOwnPosts(both);
    }

    @Test
    void aCombinedListOfBoundModelsLoadsEachDatabaseFromItsOwnRows() {
        addSecondUser("main", "main");
        addSecondUser("tenantB", "tenant");
        List<User> both = new ArrayList<>();
        User.QUERY.on(manager.query("main")).query().orderBy("id").get().forEach(both::add);
        User.QUERY.on(manager.query("tenantB")).query().orderBy("id").get().forEach(both::add);

        assertEachDatabaseLoadsItsOwnPosts(both);
    }

    private void assertEachDatabaseLoadsItsOwnPosts(List<User> both) {
        new ModelCollection<>(both, User.QUERY).withRelationshipAutoloading();
        List<String> selects = postSelects();

        assertEquals(lines("main-post", "main-second"),
                values(both.get(0).getRelationValue("posts"), "title"));
        assertFalse(both.get(2).relationLoaded("posts") || both.get(3).relationLoaded("posts"));
        assertEquals(lines("tenant-other"),
                values(both.get(3).getRelationValue("posts"), "title"));

        assertEquals(lines("main-other"), values(both.get(1).getRelation("posts"), "title"));
        assertEquals(lines("tenant-post", "tenant-second"),
                values(both.get(2).getRelation("posts"), "title"));
        assertEquals(lines("main", "tenantB"), selects);
    }

    private void addSecondUser(String connection, String prefix) {
        insert(connection, "users", row("name", prefix + "-two", "team_id", 1));
        insert(connection, "posts", row("user_id", 2, "title", prefix + "-other", "votes", 1));
    }

    // The connection of every select on posts that runs from now on.
    private List<String> postSelects() {
        List<String> selects = new ArrayList<>();
        for (String name : Arrays.asList("main", "tenantB")) {
            manager.connection(name).events().listen(event -> {
                if (event.sql().contains("from \"posts\"")) {
                    selects.add(name);
                }
            });
        }
        return selects;
    }

    // ---- time zones ----

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void aQueryBuiltInTheBlockStoresDatesInItsOwnZone(Lookup lookup) {
        use(lookup);
        EloquentBuilder<Stamped> query = inTenant(() -> entry(Stamped.QUERY).query());
        Instant moment = Instant.parse("2026-01-01T00:00:00Z");

        query.create(row("name", "created", "created_at", moment));
        query.fillAndInsert(
                Collections.singletonList(row("name", "filled", "created_at", moment)));

        assertEquals(lines("2026-01-01 04:00:00", "2026-01-01 04:00:00"), stored("tenantB",
                "select created_at from users where name in ('created', 'filled') order by id"));
    }

    // ---- touching ----

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void savingAChildTouchesTheOwnerOnTheChildConnection(Lookup lookup) {
        use(lookup);
        Post post = inTenant(() -> entry(Post.QUERY).query().findOrFail(1));

        post.forceFill(row("title", "renamed")).saveOrFail();

        assertEquals(lines("1:1:main-post", "2:1:main-second"), posts("main"));
        assertEquals(lines("null"), stored("main", "select updated_at from users"));
        assertEquals(lines("1"),
                stored("tenantB", "select count(*) from users where updated_at is not null"));
    }
}
