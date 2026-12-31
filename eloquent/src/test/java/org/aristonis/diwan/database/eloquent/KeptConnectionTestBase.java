// --- about start ---
// desc: Models, seeding and helpers shared by the kept connection tests.
// outline: Row, Team, User, Stamped, Post, Role, Comment, Tag, Lookup, open, prepare, close,
//   seed, stored, assertMainUntouched.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.aristonis.diwan.database.eloquent.FakeDb.row;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.aristonis.diwan.database.eloquent.relations.BelongsTo;
import org.aristonis.diwan.database.eloquent.relations.BelongsToMany;
import org.aristonis.diwan.database.eloquent.relations.HasMany;
import org.aristonis.diwan.database.eloquent.relations.HasManyThrough;
import org.aristonis.diwan.database.eloquent.relations.HasOne;
import org.aristonis.diwan.database.eloquent.relations.MorphMany;
import org.aristonis.diwan.database.eloquent.relations.MorphMap;
import org.aristonis.diwan.database.eloquent.relations.MorphTo;
import org.aristonis.diwan.database.eloquent.relations.MorphToMany;
import org.aristonis.diwan.database.eloquent.relations.Pivot;
import org.aristonis.diwan.database.eloquent.relations.RelationMap;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.aristonis.diwan.database.manager.DatabaseConfig;
import org.aristonis.diwan.database.manager.DatabaseManager;
import org.aristonis.diwan.database.sqlite.jdbc.SQLiteConnector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

/** Two seeded SQLite databases and the models read and written on them. */
abstract class KeptConnectionTestBase {

    /** A model with open attributes and no timestamps. */
    abstract static class Row extends Model {
        @Override
        protected List<String> guarded() {
            return Collections.emptyList();
        }

        @Override
        protected boolean timestamps() {
            return false;
        }
    }

    static final class Team extends Row {
        static final ModelQuery<Team> QUERY = ModelQuery.of(Team.class, Team::new);

        @Override
        protected RelationMap<?> relations() {
            return RelationMap.of(Team.class).add("posts", Team::posts);
        }

        HasManyThrough<Post> posts() {
            return hasManyThrough(Post.class, User.class);
        }
    }

    static class User extends Model {
        static final ModelQuery<User> QUERY = ModelQuery.of(User.class, User::new);

        /** Run by this instance's own hook, which a touch of its row calls too. */
        Consumer<User> onSaved = user -> { };

        @Override
        protected void saved() {
            onSaved.accept(this);
        }

        @Override
        protected List<String> guarded() {
            return Collections.emptyList();
        }

        @Override
        protected String table() {
            return "users";
        }

        @Override
        protected RelationMap<?> relations() {
            return RelationMap.of(User.class).add("posts", User::posts)
                    .add("latest", User::latest)
                    .add("roles", User::roles).add("memberships", User::memberships)
                    .add("comments", User::comments).add("tags", User::tags);
        }

        HasMany<Post> posts() {
            return hasMany(Post.class, "user_id");
        }

        HasOne<Post> latest() {
            return hasOne(Post.class, "user_id").latestOfMany();
        }

        BelongsToMany<Role> roles() {
            return belongsToMany(Role.class, "role_user", "user_id", "role_id").withPivot("note");
        }

        BelongsToMany<Role> memberships() {
            return belongsToMany(Role.class, "role_user", "user_id", "role_id")
                    .using(Membership.class).withPivot("note");
        }

        MorphMany<Comment> comments() {
            return morphMany(Comment.class, "commentable");
        }

        MorphToMany<Tag> tags() {
            return morphToMany(Tag.class, "taggable", "taggables", "taggable_id", "tag_id");
        }

        // Not in relations(), which is checked as a whole: it needs a default resolver.
        HasMany<MainPost> mainPosts() {
            return hasMany(MainPost.class, "user_id");
        }
    }

    /** A user class that always names the tenant connection. */
    static final class TenantUser extends Row {
        static final ModelQuery<TenantUser> QUERY =
                ModelQuery.of(TenantUser.class, TenantUser::new);

        @Override
        protected String connectionName() {
            return "tenantB";
        }

        @Override
        protected String table() {
            return "users";
        }

        @Override
        protected RelationMap<?> relations() {
            return RelationMap.of(TenantUser.class).add("posts", TenantUser::posts);
        }

        HasMany<Post> posts() {
            return hasMany(Post.class, "user_id");
        }
    }

    /** A user class that always names the main connection. */
    static final class MainUser extends Row {
        static final ModelQuery<MainUser> QUERY = ModelQuery.of(MainUser.class, MainUser::new);

        @Override
        protected String connectionName() {
            return "main";
        }

        @Override
        protected String table() {
            return "users";
        }

        @Override
        protected RelationMap<?> relations() {
            return RelationMap.of(MainUser.class).add("roles", MainUser::roles);
        }

        BelongsToMany<Role> roles() {
            return belongsToMany(Role.class, "role_user", "user_id", "role_id");
        }
    }

    /** A user whose wall times are four hours ahead on tenantB. */
    static final class Stamped extends Model {
        static final ModelQuery<Stamped> QUERY = ModelQuery.of(Stamped.class, Stamped::new);

        @Override
        protected List<String> guarded() {
            return Collections.emptyList();
        }

        @Override
        protected String table() {
            return "users";
        }

        @Override
        protected ZoneId timeZone() {
            boolean isTenant = "tenantB".equals(getConnection().getName());
            return isTenant ? ZoneOffset.ofHours(4) : ZoneOffset.UTC;
        }
    }

    /** A post; the title {@code veto} refuses its insert. Saving it touches its user. */
    static final class Post extends Row {
        static final ModelQuery<Post> QUERY = ModelQuery.of(Post.class, Post::new);

        @Override
        protected RelationMap<?> relations() {
            return RelationMap.of(Post.class).add("user", Post::user);
        }

        @Override
        protected Set<String> touches() {
            return Collections.singleton("user");
        }

        @Override
        protected boolean creating() {
            return !"veto".equals(getAttribute("title"));
        }

        BelongsTo<User> user() {
            return belongsTo(User.class, "user_id", "id", "user");
        }
    }

    static final class MainPost extends Row {
        static final ModelQuery<MainPost> QUERY = ModelQuery.of(MainPost.class, MainPost::new);

        @Override
        protected String connectionName() {
            return "main";
        }

        @Override
        protected String table() {
            return "posts";
        }
    }

    static final class Role extends Row {
        static final ModelQuery<Role> QUERY = ModelQuery.of(Role.class, Role::new);

        @Override
        protected boolean creating() {
            return !"veto".equals(getAttribute("name"));
        }
    }

    static final class Membership extends Pivot {
        static final ModelQuery<Membership> QUERY =
                ModelQuery.of(Membership.class, Membership::new);
    }

    static final class Comment extends Row {
        static final ModelQuery<Comment> QUERY = ModelQuery.of(Comment.class, Comment::new);

        @Override
        protected RelationMap<?> relations() {
            return RelationMap.of(Comment.class).add("commentable", Comment::commentable);
        }

        MorphTo<Model> commentable() {
            return morphTo("commentable");
        }
    }

    static final class Tag extends Row {
        static final ModelQuery<Tag> QUERY = ModelQuery.of(Tag.class, Tag::new);
    }

    /** Where a model finds its resolver: bound to the entry, or the process default. */
    enum Lookup {
        OWN_RESOLVER, DEFAULT_RESOLVER
    }

    @TempDir
    Path dir;

    DatabaseManager manager;
    ConnectionResolver own;
    ConnectionResolver.Installation installation;
    private boolean wasMorphMapRequired;

    @BeforeEach
    void open() {
        wasMorphMapRequired = MorphMap.requiresMorphMap();
        MorphMap.requireMorphMap(false);
        DatabaseConfig config = TestConfigs.connections("main", Map.of(
                "main", file("main"),
                "tenantB", file("tenantB")));
        manager = DatabaseManager.builder().config(config)
                .connector(new SQLiteConnector()).build();
        prepare();
    }

    /** Creates and seeds the tables of both databases. */
    void prepare() {
        seed("main", "main", 1, 3);
        seed("tenantB", "tenant", 2, 5);
    }

    @AfterEach
    void close() {
        ModelQuery.automaticallyEagerLoadRelationships(false);
        if (installation != null) {
            installation.close();
        }
        manager.close();
        MorphMap.requireMorphMap(wasMorphMapRequired);
    }

    Map<String, String> file(String name) {
        String path = dir.resolve(name + ".db").toString();
        return TestConfigs.map("driver", "sqlite", "database", path);
    }

    void seed(String connection, String prefix, int firstVotes, int secondVotes) {
        String id = "id integer primary key autoincrement";
        for (String table : Arrays.asList(
                "teams (" + id + ", name text)",
                "users (" + id + ", name text, team_id integer, created_at text,"
                        + " updated_at text)",
                "posts (" + id + ", user_id integer, title text unique, votes integer)",
                "roles (" + id + ", name text)",
                "role_user (user_id integer, role_id integer, note text)",
                "comments (" + id + ", commentable_type text, commentable_id integer, body text)",
                "tags (" + id + ", name text)",
                "taggables (tag_id integer, taggable_id integer, taggable_type text)")) {
            manager.connection(connection).statement("create table " + table);
        }
        String type = new User().getMorphClass();
        insert(connection, "teams", row("name", prefix + "-team"));
        insert(connection, "users", row("name", prefix + "-one", "team_id", 1));
        insert(connection, "posts",
                row("user_id", 1, "title", prefix + "-post", "votes", firstVotes));
        insert(connection, "posts",
                row("user_id", 1, "title", prefix + "-second", "votes", secondVotes));
        insert(connection, "roles", row("name", prefix + "-role"));
        insert(connection, "roles", row("name", prefix + "-spare"));
        insert(connection, "role_user",
                row("user_id", 1, "role_id", 1, "note", prefix + "-note"));
        insert(connection, "comments",
                row("commentable_type", type, "commentable_id", 1, "body", prefix + "-comment"));
        insert(connection, "tags", row("name", prefix + "-tag"));
        insert(connection, "taggables",
                row("tag_id", 1, "taggable_id", 1, "taggable_type", type));
    }

    void insert(String connection, String table, Map<String, Object> values) {
        manager.query(connection).table(table).insert(values);
    }

    void use(Lookup lookup) {
        ConnectionResolver resolver = ConnectionResolver.of(manager);
        if (lookup == Lookup.OWN_RESOLVER) {
            own = resolver;
        } else {
            installation = ConnectionResolver.setDefault(resolver);
        }
    }

    <M extends Model> ModelQuery<M> entry(ModelQuery<M> query) {
        return own != null ? query.using(own) : query;
    }

    static <M extends Model> M filled(M model, String column, Object value) {
        model.forceFill(row(column, value));
        return model;
    }

    <R> R inTenant(Supplier<R> work) {
        return manager.usingConnection("tenantB", work);
    }

    User tenantUser() {
        return inTenant(() -> entry(User.QUERY).query().findOrFail(1));
    }

    List<String> stored(String connection, String sql) {
        List<String> rows = new ArrayList<>();
        for (Map<String, Object> found : manager.connection(connection).select(sql).toMaps()) {
            StringBuilder line = new StringBuilder();
            for (Object value : found.values()) {
                line.append(line.length() == 0 ? "" : ":").append(value);
            }
            rows.add(line.toString());
        }
        return rows;
    }

    List<String> posts(String connection) {
        return stored(connection, "select id, user_id, title from posts order by id");
    }

    List<String> roles(String connection) {
        return stored(connection, "select id, name from roles order by id");
    }

    List<String> links(String connection) {
        return stored(connection,
                "select user_id, role_id, note from role_user order by role_id");
    }

    static List<String> lines(String... lines) {
        return Arrays.asList(lines);
    }

    void assertMainUntouched() {
        assertEquals(lines("1:1:main-post", "2:1:main-second"), posts("main"));
        assertEquals(lines("1:main-role", "2:main-spare"), roles("main"));
        assertEquals(lines("1:1:main-note"), links("main"));
        assertEquals(lines("1:main-comment"),
                stored("main", "select id, body from comments order by id"));
        assertEquals(lines("1:1"), stored("main", "select tag_id, taggable_id from taggables"));
        assertEquals(lines("null"), stored("main", "select updated_at from users"));
    }
}
