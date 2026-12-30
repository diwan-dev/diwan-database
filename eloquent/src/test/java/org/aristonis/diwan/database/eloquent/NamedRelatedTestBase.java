// --- about start ---
// desc: Two resolvers, a default and a second one, with models whose classes name a connection.
// outline: Row, Named, Label, Role, Grant, Tag, Author, Post, Note, open, close, author,
//   labelled, labels, stored, sameNames, assertDefaultUntouched.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.aristonis.diwan.database.eloquent.FakeDb.row;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.aristonis.diwan.database.eloquent.relations.BelongsTo;
import org.aristonis.diwan.database.eloquent.relations.BelongsToMany;
import org.aristonis.diwan.database.eloquent.relations.HasMany;
import org.aristonis.diwan.database.eloquent.relations.HasManyThrough;
import org.aristonis.diwan.database.eloquent.relations.HasOne;
import org.aristonis.diwan.database.eloquent.relations.MorphMap;
import org.aristonis.diwan.database.eloquent.relations.MorphTo;
import org.aristonis.diwan.database.eloquent.relations.Pivot;
import org.aristonis.diwan.database.eloquent.relations.RelationMap;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.aristonis.diwan.database.manager.DatabaseConfig;
import org.aristonis.diwan.database.manager.DatabaseManager;
import org.aristonis.diwan.database.sqlite.jdbc.SQLiteConnector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

/**
 * Four SQLite databases: the default resolver reads {@code aMain} and, under the name
 * {@code sqlite}, {@code aNamed}; a second resolver reads {@code bMain} and {@code bNamed}. Each
 * holds every table, and every row says which database it is in.
 */
abstract class NamedRelatedTestBase {

    static final String NAMED = "sqlite";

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

    /** A model with timestamps that names a connection; {@code veto} refuses its insert. */
    static final class Named extends Model {
        static final ModelQuery<Named> QUERY = ModelQuery.of(Named.class, Named::new);

        @Override
        protected String connectionName() {
            return NAMED;
        }

        @Override
        protected String table() {
            return "named";
        }

        @Override
        protected List<String> guarded() {
            return Collections.emptyList();
        }

        @Override
        protected boolean creating() {
            return !"veto".equals(getAttribute("label"));
        }
    }

    static final class Label extends Row {
        static final ModelQuery<Label> QUERY = ModelQuery.of(Label.class, Label::new);

        @Override
        protected String connectionName() {
            return NAMED;
        }

        @Override
        protected String table() {
            return "labels";
        }
    }

    static final class Role extends Row {
        static final ModelQuery<Role> QUERY = ModelQuery.of(Role.class, Role::new);

        @Override
        protected String connectionName() {
            return NAMED;
        }

        @Override
        protected String table() {
            return "roles";
        }
    }

    static final class Grant extends Pivot {
        static final ModelQuery<Grant> QUERY = ModelQuery.of(Grant.class, Grant::new);

        @Override
        protected String connectionName() {
            return NAMED;
        }
    }

    static final class Tag extends Row {
        static final ModelQuery<Tag> QUERY = ModelQuery.of(Tag.class, Tag::new);

        @Override
        protected String connectionName() {
            return NAMED;
        }

        @Override
        protected String table() {
            return "tags";
        }

        BelongsTo<Post> post() {
            return belongsTo(Post.class, "post_id", "id", "post");
        }

        @Override
        protected RelationMap<?> relations() {
            return RelationMap.of(Tag.class).add("post", Tag::post);
        }
    }

    static final class Author extends Row {
        static final ModelQuery<Author> QUERY = ModelQuery.of(Author.class, Author::new);

        @Override
        protected String table() {
            return "authors";
        }

        @Override
        protected RelationMap<?> relations() {
            return RelationMap.of(Author.class).add("named", Author::named)
                    .add("namedMany", Author::namedMany).add("posts", Author::posts)
                    .add("labels", Author::labels).add("roles", Author::roles);
        }

        HasOne<Named> named() {
            return hasOne(Named.class, "author_id");
        }

        HasMany<Named> namedMany() {
            return hasMany(Named.class, "author_id");
        }

        HasMany<Post> posts() {
            return hasMany(Post.class, "author_id");
        }

        HasManyThrough<Label> labels() {
            return hasManyThrough(Label.class, Named.class);
        }

        BelongsToMany<Role> roles() {
            return belongsToMany(Role.class, "author_role", "author_id", "role_id")
                    .using(Grant.class).withPivot("note");
        }
    }

    /** A post on its parent's connection; saving it touches its editor. */
    static final class Post extends Row {
        static final ModelQuery<Post> QUERY = ModelQuery.of(Post.class, Post::new);

        @Override
        protected String table() {
            return "posts";
        }

        @Override
        protected RelationMap<?> relations() {
            return RelationMap.of(Post.class).add("editor", Post::editor)
                    .add("author", Post::author).add("tags", Post::tags);
        }

        @Override
        protected Set<String> touches() {
            return Collections.singleton("editor");
        }

        BelongsTo<Named> editor() {
            return belongsTo(Named.class, "named_id", "id", "editor");
        }

        BelongsTo<Author> author() {
            return belongsTo(Author.class, "author_id", "id", "author");
        }

        HasMany<Tag> tags() {
            return hasMany(Tag.class, "post_id");
        }
    }

    static final class Note extends Row {
        static final ModelQuery<Note> QUERY = ModelQuery.of(Note.class, Note::new);

        @Override
        protected String table() {
            return "notes";
        }

        @Override
        protected RelationMap<?> relations() {
            return RelationMap.of(Note.class).add("subject", Note::subject);
        }

        MorphTo<Model> subject() {
            return morphTo("subject");
        }
    }

    private static final List<String> DATABASES =
            Arrays.asList("aMain", "aNamed", "bMain", "bNamed");

    @TempDir
    Path dir;

    DatabaseManager manager;
    ConnectionResolver b;
    ConnectionResolver.Installation installation;
    private boolean wasMorphMapRequired;
    private Map<String, List<String>> seeded;

    @BeforeEach
    void open() {
        wasMorphMapRequired = MorphMap.requiresMorphMap();
        MorphMap.requireMorphMap(false);
        Map<String, Map<String, String>> files = new LinkedHashMap<>();
        for (String name : DATABASES) {
            files.put(name, file(name));
        }
        DatabaseConfig config = TestConfigs.connections("aMain", files);
        manager = DatabaseManager.builder().config(config)
                .connector(new SQLiteConnector()).build();
        DATABASES.forEach(this::seed);
        installation = ConnectionResolver.setDefault(resolver("aMain", "aNamed"));
        b = resolver("bMain", "bNamed");
        seeded = defaultRows();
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

    ConnectionResolver resolver(String main, String named) {
        ConnectionResolver resolver = new ConnectionResolver()
                .register("main", manager.query(main))
                .register(NAMED, manager.query(named));
        resolver.setDefaultConnection("main");
        return resolver;
    }

    /** A manager over two of the files, under the connection names every such manager uses. */
    DatabaseManager sameNames(String main, String named) {
        DatabaseConfig config = TestConfigs.connections("main",
                Map.of("main", file(main), NAMED, file(named)));
        return DatabaseManager.builder().config(config).connector(new SQLiteConnector()).build();
    }

    private Map<String, String> file(String database) {
        return TestConfigs.map("driver", "sqlite",
                "database", dir.resolve(database + ".db").toString());
    }

    private void seed(String database) {
        String id = "id integer primary key autoincrement";
        for (String table : Arrays.asList(
                "authors (" + id + ", label text)",
                "named (" + id + ", author_id integer, label text, created_at text,"
                        + " updated_at text)",
                "posts (" + id + ", author_id integer, named_id integer, label text)",
                "labels (" + id + ", named_id integer, label text)",
                "roles (" + id + ", label text)",
                "author_role (author_id integer, role_id integer, note text)",
                "tags (" + id + ", post_id integer, label text)",
                "notes (" + id + ", subject_type text, subject_id integer)")) {
            manager.connection(database).statement("create table " + table);
        }
        insert(database, "authors", row("label", database));
        insert(database, "named", row("author_id", 1, "label", database));
        insert(database, "posts", row("author_id", 1, "named_id", 1, "label", database));
        insert(database, "labels", row("named_id", 1, "label", database));
        insert(database, "roles", row("label", database));
        insert(database, "roles", row("label", database + "-spare"));
        insert(database, "author_role", row("author_id", 1, "role_id", 1, "note", database));
        insert(database, "tags", row("post_id", 1, "label", database));
        insert(database, "notes",
                row("subject_type", Named.class.getName(), "subject_id", 1));
    }

    private void insert(String database, String table, Map<String, Object> values) {
        manager.query(database).table(table).insert(values);
    }

    Author author() {
        return Author.QUERY.using(b).query().findOrFail(1);
    }

    static <M extends Model> M labelled(M model, String label) {
        model.forceFill(row("label", label));
        return model;
    }

    static List<Object> labels(List<? extends Model> models) {
        List<Object> labels = new ArrayList<>();
        models.forEach(model -> labels.add(model.getAttribute("label")));
        return labels;
    }

    /** Returns the label column of a table, in id order. */
    List<String> stored(String database, String table) {
        String column = "author_role".equals(table) ? "note" : "label";
        String order = "author_role".equals(table) ? "role_id" : "id";
        List<String> rows = new ArrayList<>();
        for (Map<String, Object> found : manager.connection(database)
                .select("select " + column + " from " + table + " order by " + order).toMaps()) {
            rows.add(String.valueOf(found.values().iterator().next()));
        }
        return rows;
    }

    private Map<String, List<String>> defaultRows() {
        Map<String, List<String>> rows = new LinkedHashMap<>();
        for (String database : Arrays.asList("aMain", "aNamed")) {
            for (String table : Arrays.asList("authors", "named", "posts", "labels", "roles",
                    "author_role", "tags")) {
                rows.put(database + "." + table, stored(database, table));
            }
            rows.put(database + ".stamps", new ArrayList<>(Collections.singletonList(String.valueOf(
                    manager.connection(database).select("select updated_at from named").toMaps()))));
        }
        return rows;
    }

    /** Fails when a row of the default resolver's databases was added, changed or removed. */
    void assertDefaultUntouched() {
        assertEquals(seeded, defaultRows());
    }
}
