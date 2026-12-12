// --- about start ---
// desc: Test helper that defines the migrations, models and databases the testing tests share.
// --- about end ---
package org.aristonis.diwan.database.testing;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.eloquent.Model;
import org.aristonis.diwan.database.eloquent.ModelQuery;
import org.aristonis.diwan.database.manager.ConnectionConfig;
import org.aristonis.diwan.database.manager.DatabaseConfig;
import org.aristonis.diwan.database.manager.DatabaseManager;
import org.aristonis.diwan.database.migrations.Migration;
import org.aristonis.diwan.database.pgsql.fixtures.PostgresServer;
import org.aristonis.diwan.database.schema.Schema;
import org.aristonis.diwan.database.sqlite.jdbc.SQLiteConnector;
import org.postgresql.ds.PGSimpleDataSource;
import org.sqlite.SQLiteDataSource;

/** Migrations, models and databases shared by the testing-module tests. */
public final class Fixtures {

    /** How often each migration ran since the last {@link #resetCounts()}. */
    public static final AtomicInteger USERS_RUNS = new AtomicInteger();
    public static final AtomicInteger POSTS_RUNS = new AtomicInteger();
    public static final AtomicInteger TAGS_RUNS = new AtomicInteger();

    private Fixtures() {
    }

    public static void resetCounts() {
        USERS_RUNS.set(0);
        POSTS_RUNS.set(0);
        TAGS_RUNS.set(0);
    }

    /** Returns a manager over one SQLite file, the shape {@code perDatabase} has in template mode. */
    public static DatabaseManager fileManager(String file) {
        ConnectionConfig connection = ConnectionConfig.builder("main").driver("sqlite").database(file).build();
        DatabaseConfig config = DatabaseConfig.builder().defaultConnection("main").connection(connection).build();
        return DatabaseManager.builder().config(config).connector(new SQLiteConnector()).build();
    }

    /** The users and posts migrations; posts refer to users. */
    public static List<Migration> base() {
        return Arrays.asList(new CreateUsers(), new CreatePosts());
    }

    /** The base migrations plus a tags table. */
    public static List<Migration> withTags() {
        return Arrays.asList(new CreateUsers(), new CreatePosts(), new CreateTags());
    }

    /** Opens a SQLite database in a new temporary file, with foreign keys enforced. */
    public static Connection sqlite(String name) {
        return sqlite(name, "");
    }

    /** Opens a SQLite database in a new temporary file, with foreign keys enforced and a table prefix. */
    public static Connection sqlite(String name, String prefix) {
        return sqlite(name, prefix, true);
    }

    /** Opens a SQLite database in a new temporary file with foreign keys enforced, binding root transactions to their thread or not. */
    public static Connection sqlite(String name, boolean isThreadBound) {
        return sqlite(name, "", isThreadBound);
    }

    private static Connection sqlite(String name, String prefix, boolean isThreadBound) {
        try {
            Path file = Files.createTempFile("diwan-testing", ".db");
            file.toFile().deleteOnExit();
            SQLiteDataSource dataSource = new SQLiteDataSource();
            dataSource.setUrl("jdbc:sqlite:" + file + "?foreign_keys=true");
            return Connection.builder().name(name).dataSource(dataSource).tablePrefix(prefix)
                    .threadBoundTransactions(isThreadBound).build();
        } catch (IOException e) {
            throw new IllegalStateException("Cannot create a temporary SQLite file", e);
        }
    }

    /** Opens a new database on the throwaway PostgreSQL, or skips the test when there is none. */
    public static Connection postgres(String name) {
        return postgres(name, "");
    }

    /** Opens a new database on the throwaway PostgreSQL, with a table prefix. */
    public static Connection postgres(String name, String prefix) {
        return Connection.builder().name(name).dataSource(PostgresServer.dataSource(PostgresServer.newDatabaseName()))
                .tablePrefix(prefix).build();
    }

    /** Opens a new database whose search path is {@code public} then {@code extra}. */
    public static Connection postgresWithExtraSchema(String name) {
        PGSimpleDataSource source = PostgresServer.dataSource(PostgresServer.newDatabaseName());
        source.setCurrentSchema("public,extra");
        return Connection.builder().name(name).dataSource(source).build();
    }

    /** The base migrations plus a table in the {@code extra} schema and a {@code spatial_ref_sys} table. */
    public static List<Migration> withExtraSchema() {
        return Arrays.asList(new CreateUsers(), new CreatePosts(), new CreateExtras());
    }

    /** The base migrations plus one that fails. */
    public static List<Migration> failing() {
        return Arrays.asList(new CreateUsers(), new Failing());
    }

    /** Creates {@code extra.audit} and {@code spatial_ref_sys}, for PostgreSQL. */
    public static final class CreateExtras extends Migration {
        @Override
        public String name() {
            return "2026_01_01_000004_create_extras";
        }

        @Override
        public void up(Schema schema) {
            schema.statement("create schema if not exists extra");
            schema.statement("create table extra.audit (id serial primary key, note text)");
            schema.statement("create table if not exists spatial_ref_sys (id int)");
        }
    }

    /** A migration that always fails. */
    public static final class Failing extends Migration {
        @Override
        public String name() {
            return "2026_01_01_000005_failing";
        }

        @Override
        public void up(Schema schema) {
            throw new IllegalStateException("migration boom");
        }
    }

    /** Creates {@code users}: a key, a name, a password and a soft-delete column. */
    public static final class CreateUsers extends Migration {
        @Override
        public String name() {
            return "2026_01_01_000001_create_users";
        }

        @Override
        public void up(Schema schema) {
            USERS_RUNS.incrementAndGet();
            schema.create("users", table -> {
                table.id();
                table.string("name");
                table.string("password").nullable();
                table.timestamp("deleted_at").nullable();
            });
        }
    }

    /** Creates {@code posts}, each referring to a user. */
    public static final class CreatePosts extends Migration {
        @Override
        public String name() {
            return "2026_01_01_000002_create_posts";
        }

        @Override
        public void up(Schema schema) {
            POSTS_RUNS.incrementAndGet();
            schema.create("posts", table -> {
                table.id();
                table.foreignId("user_id").constrained();
                table.string("title");
            });
        }
    }

    /** Creates {@code tags}, a table whose model does not soft-delete. */
    public static final class CreateTags extends Migration {
        @Override
        public String name() {
            return "2026_01_01_000003_create_tags";
        }

        @Override
        public void up(Schema schema) {
            TAGS_RUNS.incrementAndGet();
            schema.create("tags", table -> {
                table.id();
                table.string("label");
            });
        }
    }

    /** A soft-deleting model with a hidden password. */
    public static final class User extends Model {
        public static final ModelQuery<User> QUERY = ModelQuery.of(User.class, User::new);

        @Override
        protected String table() {
            return "users";
        }

        @Override
        protected boolean timestamps() {
            return false;
        }

        @Override
        protected boolean softDeletes() {
            return true;
        }

        @Override
        protected List<String> hidden() {
            return Collections.singletonList("password");
        }

        @Override
        protected List<String> guarded() {
            return Collections.emptyList();
        }
    }

    /** A model without soft deletes. */
    public static final class Tag extends Model {
        public static final ModelQuery<Tag> QUERY = ModelQuery.of(Tag.class, Tag::new);

        @Override
        protected String table() {
            return "tags";
        }

        @Override
        protected boolean timestamps() {
            return false;
        }

        @Override
        protected List<String> guarded() {
            return Collections.emptyList();
        }
    }
}
