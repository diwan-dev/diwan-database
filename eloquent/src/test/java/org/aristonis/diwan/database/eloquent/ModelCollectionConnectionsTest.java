// --- about start ---
// desc: A list of models of several databases loads and reloads each model from its own.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.aristonis.diwan.database.eloquent.exception.EloquentErrorCode;
import org.aristonis.diwan.database.eloquent.exception.RelationNotFoundException;
import org.aristonis.diwan.database.eloquent.relations.BelongsTo;
import org.aristonis.diwan.database.eloquent.relations.HasMany;
import org.aristonis.diwan.database.eloquent.relations.MorphMany;
import org.aristonis.diwan.database.eloquent.relations.MorphMap;
import org.aristonis.diwan.database.eloquent.relations.MorphTo;
import org.aristonis.diwan.database.eloquent.relations.RelationMap;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.aristonis.diwan.database.manager.DatabaseConfig;
import org.aristonis.diwan.database.manager.DatabaseManager;
import org.aristonis.diwan.database.sqlite.jdbc.SQLiteConnector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Relation loads and reloads on a list that holds models of two databases with the same keys. */
class ModelCollectionConnectionsTest {

    static final class User extends Model {
        static final ModelQuery<User> QUERY = ModelQuery.of(User.class, User::new);

        @Override
        protected String table() {
            return "users";
        }

        @Override
        protected boolean timestamps() {
            return false;
        }

        @Override
        protected RelationMap<?> relations() {
            return RelationMap.of(User.class).add("posts", User::posts);
        }

        public HasMany<Post> posts() {
            return hasMany(Post.class, "author_id");
        }
    }

    static final class Post extends Model {
        static final ModelQuery<Post> QUERY = ModelQuery.of(Post.class, Post::new);

        @Override
        protected String table() {
            return "posts";
        }

        @Override
        protected boolean timestamps() {
            return false;
        }

        @Override
        protected RelationMap<?> relations() {
            return RelationMap.of(Post.class)
                    .add("author", Post::author)
                    .add("comments", Post::comments);
        }

        public BelongsTo<User> author() {
            return belongsTo(User.class, "author_id");
        }

        public MorphMany<Comment> comments() {
            return morphMany(Comment.class, "commentable");
        }
    }

    static final class Comment extends Model {
        static final ModelQuery<Comment> QUERY = ModelQuery.of(Comment.class, Comment::new);

        @Override
        protected String table() {
            return "comments";
        }

        @Override
        protected boolean timestamps() {
            return false;
        }

        @Override
        protected RelationMap<?> relations() {
            return RelationMap.of(Comment.class).add("commentable", Comment::commentable);
        }

        public MorphTo<Model> commentable() {
            return morphTo("commentable");
        }
    }

    @TempDir
    Path dir;

    private DatabaseManager manager;
    private ConnectionResolver resolver;
    private boolean wasMorphMapRequired;
    private final List<String> mainStatements = new ArrayList<>();
    private final List<String> tenantStatements = new ArrayList<>();

    @BeforeEach
    void open() {
        wasMorphMapRequired = MorphMap.requiresMorphMap();
        MorphMap.requireMorphMap(false);
        DatabaseConfig config = TestConfigs.connections("main", Map.of(
                "main", file("main"),
                "tenantB", file("tenantB")));
        manager = DatabaseManager.builder().config(config)
                .connector(new SQLiteConnector()).build();
        resolver = ConnectionResolver.of(manager);
        schema("main");
        schema("tenantB");
        run("main",
                "insert into users values (1, 'ann-main'), (2, 'bob-main')",
                "insert into posts values (1, 1, 'main-1', 10), (2, 1, 'main-2', 5),"
                        + " (3, 2, 'main-3', 1)",
                comments("(1, '%s', 1, 'main-c1'), (2, '%s', 2, 'main-c2')"));
        run("tenantB",
                "insert into users values (1, 'ann-tenant'), (2, 'bob-tenant')",
                "insert into posts values (1, 1, 'tenant-1', 200), (2, 2, 'tenant-2', 100),"
                        + " (3, 2, 'tenant-3', 50)",
                comments("(1, '%s', 3, 'tenant-c1'), (2, '%s', 3, 'tenant-c2')"));
    }

    @AfterEach
    void close() {
        MorphMap.requireMorphMap(wasMorphMapRequired);
        manager.close();
    }

    private Map<String, String> file(String name) {
        String path = dir.resolve(name + ".db").toString();
        return TestConfigs.map("driver", "sqlite", "database", path);
    }

    private void schema(String connection) {
        run(connection,
                "create table users (id integer primary key, name text)",
                "create table posts (id integer primary key, author_id integer, title text,"
                        + " views integer)",
                "create table comments (id integer primary key, commentable_type text,"
                        + " commentable_id integer, body text)");
    }

    private static String comments(String values) {
        String type = Post.class.getName();
        return "insert into comments values " + String.format(values, type, type);
    }

    private void run(String connection, String... statements) {
        for (String statement : statements) {
            manager.connection(connection).statement(statement);
        }
    }

    private <T extends Model> ModelCollection<T> read(ModelQuery<T> query, String connection,
            int id) {
        return manager.usingConnection(connection,
                () -> query.using(resolver).query().where("id", id).get());
    }

    // Rows 1 and 2 of both databases, taking the databases in turn.
    @SuppressWarnings("unchecked")
    private <T extends Model> ModelCollection<T> mixed(ModelQuery<T> query) {
        return (ModelCollection<T>) read(query, "main", 1)
                .concat(read(query, "tenantB", 1))
                .concat(read(query, "main", 2))
                .concat(read(query, "tenantB", 2));
    }

    private void countStatements() {
        manager.connection("main").events()
                .listen(event -> mainStatements.add(event.sql()));
        manager.connection("tenantB").events()
                .listen(event -> tenantStatements.add(event.sql()));
    }

    private void assertStatements(int main, int tenant) {
        assertEquals(main, mainStatements.size(), mainStatements.toString());
        assertEquals(tenant, tenantStatements.size(), tenantStatements.toString());
    }

    private static List<Object> values(Iterable<?> models, String attribute) {
        List<Object> values = new ArrayList<>();
        for (Object model : models) {
            values.add(((Model) model).getAttribute(attribute));
        }
        return values;
    }

    private static List<Object> titles(User user) {
        return values((Iterable<?>) user.getRelation("posts"), "title");
    }

    private static long number(Model model, String attribute) {
        return ((Number) model.getAttribute(attribute)).longValue();
    }

    private static void assertPosts(ModelCollection<User> users) {
        assertEquals(List.of("main-1", "main-2"), titles(users.get(0)));
        assertEquals(List.of("tenant-1"), titles(users.get(1)));
        assertEquals(List.of("main-3"), titles(users.get(2)));
        assertEquals(List.of("tenant-2", "tenant-3"), titles(users.get(3)));
    }

    @Test
    void loadGivesEachModelTheRowsOfItsOwnDatabase() {
        ModelCollection<User> users = mixed(User.QUERY);
        countStatements();

        users.load("posts");

        assertPosts(users);
        assertStatements(1, 1);
    }

    @Test
    void aNestedPathStaysOnEachModelsDatabase() {
        ModelCollection<User> users = mixed(User.QUERY);

        users.load("posts.comments");

        List<List<Object>> bodies = new ArrayList<>();
        for (User user : users) {
            List<Object> found = new ArrayList<>();
            for (Object post : (Iterable<?>) user.getRelation("posts")) {
                found.addAll(values((Iterable<?>) ((Post) post).getRelation("comments"), "body"));
            }
            bodies.add(found);
        }
        assertEquals(List.of(List.of("main-c1", "main-c2"), List.of(), List.of(),
                List.of("tenant-c1", "tenant-c2")), bodies);
    }

    @Test
    @SuppressWarnings("unchecked")
    void loadMissingReadsOnlyTheDatabaseThatLacksTheRelation() {
        ModelCollection<User> main = read(User.QUERY, "main", 1).load("posts");
        ModelCollection<User> users = (ModelCollection<User>) main
                .concat(read(User.QUERY, "tenantB", 1));
        countStatements();

        users.loadMissing("posts");

        assertEquals(List.of("main-1", "main-2"), titles(users.get(0)));
        assertEquals(List.of("tenant-1"), titles(users.get(1)));
        assertStatements(0, 1);
    }

    @Test
    void loadCountCountsInEachModelsDatabase() {
        ModelCollection<User> users = mixed(User.QUERY);

        users.loadCount("posts");

        assertEquals(2, number(users.get(0), "posts_count"));
        assertEquals(1, number(users.get(1), "posts_count"));
        assertEquals(1, number(users.get(2), "posts_count"));
        assertEquals(2, number(users.get(3), "posts_count"));
    }

    @Test
    void anAggregateOfAColumnReadsEachModelsDatabase() {
        ModelCollection<User> users = mixed(User.QUERY);

        users.loadMax("posts", "views");

        assertEquals(10, number(users.get(0), "posts_max_views"));
        assertEquals(200, number(users.get(1), "posts_max_views"));
        assertEquals(1, number(users.get(2), "posts_max_views"));
        assertEquals(100, number(users.get(3), "posts_max_views"));
    }

    @Test
    void loadMorphLoadsOwnersAndTheirRelationsFromEachDatabase() {
        ModelCollection<Comment> comments = mixed(Comment.QUERY);

        comments.loadMorph("commentable", Map.of(Post.class, List.of("author")));

        List<Object> found = new ArrayList<>();
        for (Comment comment : comments) {
            Post post = (Post) comment.getRelation("commentable");
            found.add(post.getAttribute("title") + " by "
                    + ((User) post.getRelation("author")).getAttribute("name"));
        }
        assertEquals(List.of("main-1 by ann-main", "tenant-3 by bob-tenant",
                "main-2 by ann-main", "tenant-3 by bob-tenant"), found);
    }

    @Test
    void loadMorphCountCountsInEachModelsDatabase() {
        ModelCollection<Comment> comments = mixed(Comment.QUERY);

        comments.loadMorphCount("commentable", Map.of(Post.class, List.of("comments")));

        List<Long> counts = new ArrayList<>();
        for (Comment comment : comments) {
            counts.add(number((Post) comment.getRelation("commentable"), "comments_count"));
        }
        assertEquals(List.of(1L, 2L, 1L, 2L), counts);
    }

    @Test
    void freshKeepsListOrderAndLeavesOutARowGoneFromItsOwnDatabase() {
        ModelCollection<User> users = mixed(User.QUERY);
        run("tenantB", "delete from users where id = 2");
        countStatements();

        ModelCollection<User> fresh = users.fresh();

        assertEquals(List.of("ann-main", "ann-tenant", "bob-main"), values(fresh, "name"));
        assertStatements(1, 1);
    }

    @Test
    @SuppressWarnings("unchecked")
    void anUnsavedModelStartsNoFreshQueryOfItsOwn() {
        ModelCollection<User> users = (ModelCollection<User>) read(User.QUERY, "tenantB", 1)
                .concat(List.of(new User()));
        countStatements();

        ModelCollection<User> fresh = users.fresh();

        assertEquals(List.of("ann-tenant"), values(fresh, "name"));
        assertStatements(0, 1);
    }

    @Test
    void aNewUnboundModelStartsNoRunOfItsOwn() {
        User added = new User();
        ModelCollection<User> users =
                (ModelCollection<User>) mixed(User.QUERY).concat(List.of(added));
        countStatements();

        users.load("posts");

        assertTrue(titles(added).isEmpty());
        assertStatements(1, 1);
    }

    @Test
    void aListOfOneDatabaseRunsOneQueryPerRelation() {
        ModelCollection<User> users = manager.usingConnection("tenantB",
                () -> User.QUERY.using(resolver).query().orderBy("id").get());
        countStatements();

        users.load("posts.comments");
        users.loadCount("posts");

        assertStatements(0, 3);
    }

    @Test
    void anUnknownRelationIsRefusedBeforeAnyQuery() {
        ModelCollection<User> users = mixed(User.QUERY);
        countStatements();

        assertThrows(RelationNotFoundException.class, () -> users.load("nothing"));
        assertThrows(RelationNotFoundException.class, () -> users.loadCount("nothing"));

        assertStatements(0, 0);
    }

    @Test
    @SuppressWarnings("unchecked")
    void twoModelClassesAreRefusedBeforeAnyQueryOnEitherDatabase() {
        ModelCollection<Model> users = (ModelCollection<Model>) (ModelCollection<?>)
                read(User.QUERY, "main", 1);
        ModelCollection<Model> two = (ModelCollection<Model>) users
                .concat(read(Post.QUERY, "tenantB", 1));
        countStatements();

        for (Runnable call : List.<Runnable>of(
                () -> two.load("posts"),
                () -> two.loadMissing("posts"),
                () -> two.loadCount("posts"),
                two::fresh)) {
            DiwanDatabaseException error =
                    assertThrows(DiwanDatabaseException.class, call::run);
            assertEquals(EloquentErrorCode.MODEL_CLASS_MISMATCH, error.errorCode());
        }

        assertStatements(0, 0);
    }
}
