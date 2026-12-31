// --- about start ---
// desc: Test base with a SQLite database and the models of the rollback put-back tests.
// outline: open, close, rollsBack, commits, newDoc, savedDoc, count, stored
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.aristonis.diwan.database.eloquent.FakeDb.row;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.eloquent.relations.BelongsTo;
import org.aristonis.diwan.database.eloquent.relations.BelongsToMany;
import org.aristonis.diwan.database.eloquent.relations.HasMany;
import org.aristonis.diwan.database.eloquent.relations.Pivot;
import org.aristonis.diwan.database.eloquent.relations.RelationMap;
import org.aristonis.diwan.database.query.QueryFactory;
import org.aristonis.diwan.database.sqlite.SQLiteQuery;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

/** A database of docs with comments and tags, on a root connection that binds its thread. */
abstract class ModelRollbackTestBase {

    static final Instant NOW = Instant.parse("2026-11-02T10:15:30Z");

    /** Thrown to roll a transaction back. */
    static final class Boom extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    /** A soft-deleting doc with timestamps. */
    static final class Doc extends Model {
        static final ModelQuery<Doc> QUERY = ModelQuery.of(Doc.class, Doc::new);
        Runnable onSaving;
        Runnable onUpdating;

        @Override
        protected boolean softDeletes() {
            return true;
        }

        @Override
        protected List<String> guarded() {
            return Collections.emptyList();
        }

        @Override
        protected RelationMap<?> relations() {
            return RelationMap.of(Doc.class).add("comments", Doc::comments).add("tags", Doc::tags);
        }

        HasMany<Comment> comments() {
            return hasMany(Comment.class, "doc_id");
        }

        BelongsToMany<Tag> tags() {
            return belongsToMany(Tag.class, "doc_tag", "doc_id", "tag_id")
                    .using(DocTag.class).withPivot("note");
        }

        // Both hooks run once, so a hook that saves this model does not call itself again.
        @Override
        protected boolean updating() {
            Runnable hook = onUpdating;
            onUpdating = null;
            if (hook != null) {
                hook.run();
            }
            return true;
        }

        @Override
        protected boolean saving() {
            Runnable hook = onSaving;
            onSaving = null;
            if (hook != null) {
                hook.run();
            }
            return true;
        }
    }

    /** A comment that touches its doc. */
    static final class Comment extends Model {
        static final ModelQuery<Comment> QUERY = ModelQuery.of(Comment.class, Comment::new);

        @Override
        protected List<String> guarded() {
            return Collections.emptyList();
        }

        @Override
        protected boolean timestamps() {
            return false;
        }

        @Override
        protected Set<String> touches() {
            return Collections.singleton("doc");
        }

        @Override
        protected RelationMap<?> relations() {
            return RelationMap.of(Comment.class).add("doc", Comment::doc);
        }

        BelongsTo<Doc> doc() {
            return belongsTo(Doc.class, "doc_id");
        }
    }

    static final class Tag extends Model {
        static final ModelQuery<Tag> QUERY = ModelQuery.of(Tag.class, Tag::new);

        @Override
        protected List<String> guarded() {
            return Collections.emptyList();
        }

        @Override
        protected boolean timestamps() {
            return false;
        }
    }

    static final class DocTag extends Pivot {
        static final ModelQuery<DocTag> QUERY = ModelQuery.of(DocTag.class, DocTag::new);
    }

    /** A model with a composite key. */
    static final class Line extends Model {
        static final ModelQuery<Line> QUERY = ModelQuery.of(Line.class, Line::new);

        @Override
        protected List<String> compositeKey() {
            return Arrays.asList("a", "b");
        }

        @Override
        protected List<String> guarded() {
            return Collections.emptyList();
        }

        @Override
        protected boolean timestamps() {
            return false;
        }
    }

    /** A model whose key the caller assigns. */
    static final class Code extends Model {
        static final ModelQuery<Code> QUERY = ModelQuery.of(Code.class, Code::new);

        @Override
        protected boolean incrementing() {
            return false;
        }

        @Override
        protected List<String> guarded() {
            return Collections.emptyList();
        }

        @Override
        protected boolean timestamps() {
            return false;
        }
    }

    java.sql.Connection jdbc;
    Connection connection;
    QueryFactory db;
    ModelQuery<Doc> docs;

    @BeforeEach
    void open() throws SQLException {
        jdbc = DriverManager.getConnection("jdbc:sqlite::memory:");
        connection = Connection.builder().name("sqlite")
                .connectionProvider(new SQLiteModelTest.SingleConnection(jdbc)).build();
        db = SQLiteQuery.of(connection);
        connection.statement("create table docs (id integer primary key, title varchar(255) unique,"
                + " views integer not null default 0, seen_at timestamp, created_at timestamp,"
                + " updated_at timestamp, deleted_at timestamp)");
        connection.statement("create table comments (id integer primary key, doc_id integer,"
                + " body varchar(255))");
        connection.statement("create table tags (id integer primary key, name varchar(255))");
        connection.statement("create table doc_tag (doc_id integer, tag_id integer,"
                + " note varchar(255))");
        connection.statement("create table lines (a integer, b integer, qty integer,"
                + " primary key (a, b))");
        connection.statement("create table codes (id integer primary key, name varchar(255))");
        docs = Doc.QUERY.on(db).withClock(ModelClock.fixed(NOW));
    }

    @AfterEach
    void close() throws SQLException {
        jdbc.close();
    }

    /** Runs work in a transaction, a savepoint when nested, and rolls it back. */
    void rollsBack(Runnable work) {
        assertThrows(Boom.class, () -> connection.transaction(c -> {
            work.run();
            throw new Boom();
        }));
    }

    /** Runs work in a transaction, a savepoint when nested, and commits it. */
    void commits(Runnable work) {
        connection.transaction(c -> {
            work.run();
            return null;
        });
    }

    Doc newDoc(String title) {
        return docs.make(row("title", title));
    }

    Doc savedDoc(String title) {
        return docs.create(row("title", title, "views", 5));
    }

    long count(String table) {
        return ((Number) connection.scalar("select count(*) from " + table).orElseThrow()).longValue();
    }

    /** Returns a column of the doc's row. */
    Object stored(String column, Doc doc) {
        return connection.scalar("select " + column + " from docs where id = " + doc.getKey())
                .orElse(null);
    }
}
