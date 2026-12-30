// --- about start ---
// desc: Tests that a relation whose parent has no key for it reads and writes no row.
// --- about end ---
package org.aristonis.diwan.database.eloquent.relations;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.Collections;
import java.util.Map;
import java.util.function.Supplier;
import org.aristonis.diwan.database.eloquent.Model;
import org.aristonis.diwan.database.eloquent.ModelQuery;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.query.QueryFactory;
import org.junit.jupiter.api.Test;

class NoParentKeyRelationTest {

    private static final String CHANGED = "changed";

    /** A comment whose {@code post_id} names a profile by its nullable {@code user_id}. */
    static final class Note extends Model {
        static final ModelQuery<Note> QUERY = ModelQuery.of(Note.class, Note::new);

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
            return RelationMap.of(Note.class).add("holder", Note::holder);
        }

        public BelongsTo<Holder> holder() {
            return belongsTo(Holder.class, "post_id", "user_id");
        }
    }

    /** A profile found by a key column that may be null. */
    static final class Holder extends Model {
        static final ModelQuery<Holder> QUERY = ModelQuery.of(Holder.class, Holder::new);

        @Override
        protected String table() {
            return "profiles";
        }

        @Override
        protected boolean timestamps() {
            return false;
        }
    }

    @Test
    void morphToWithoutTypeAndIdTouchesNoRow() throws SQLException {
        assertMorphToReachesNothing(1, "morph_comments", "body");
    }

    @Test
    void morphToWithTypeAndNoIdTouchesNoRow() throws SQLException {
        assertMorphToReachesNothing(2, "morph_posts", "title");
    }

    @Test
    void morphToWithEmptyTypeTouchesNoRow() throws SQLException {
        assertMorphToReachesNothing(3, "morph_comments", "body");
    }

    @Test
    void rawUpdateStillRefusesEmptyAttributesWithoutAParentKey() throws SQLException {
        try (RelationDb db = new RelationDb()) {
            RelationModels.User unsaved = RelationModels.User.QUERY.on(db.db).newModel();

            assertThrows(DiwanDatabaseException.class,
                    () -> unsaved.posts().rawUpdate(Collections.emptyMap()));
        }
    }

    @Test
    void belongsToWithNullForeignKeyTouchesNoRow() throws SQLException {
        try (RelationDb db = new RelationDb()) {
            db.seed("profiles", Map.of("id", 1, "bio", "kept"));
            db.seed("comments", Map.of("id", 1, "body", "orphan"));
            assertNotNull(Holder.QUERY);
            Note note = Note.QUERY.on(db.db).findOrFail(1);

            assertReachesNothing(note::holder, "bio");

            assertUnchanged(db.db, "profiles", "bio", 1);
        }
    }

    @Test
    void hasManyAndHasOneOfAnUnsavedParentTouchNoRow() throws SQLException {
        try (RelationDb db = new RelationDb()) {
            db.seed("posts", Map.of("id", 1, "title", "orphan"));
            db.seed("profiles", Map.of("id", 1, "bio", "orphan"));
            RelationModels.User unsaved = RelationModels.User.QUERY.on(db.db).newModel();

            assertReachesNothing(unsaved::posts, "title");
            assertReachesNothing(unsaved::profile, "bio");

            assertUnchanged(db.db, "posts", "title", 1);
            assertUnchanged(db.db, "profiles", "bio", 1);
        }
    }

    @Test
    void morphManyAndMorphOneOfAnUnsavedParentTouchNoRow() throws SQLException {
        try (RelationDb db = new RelationDb()) {
            MorphModels.createTables(db);
            MorphModels.register();
            MorphModels.mapAliases();
            db.seed("morph_comments",
                    Map.of("id", 1, "body", "orphan", "commentable_type", "post"));
            db.seed("morph_images", Map.of("id", 1, "url", "orphan", "imageable_type", "post"));
            MorphModels.Post unsaved = MorphModels.Post.QUERY.on(db.db).newModel();

            assertReachesNothing(unsaved::comments, "body");
            assertReachesNothing(unsaved::image, "url");

            assertUnchanged(db.db, "morph_comments", "body", 1);
            assertUnchanged(db.db, "morph_images", "url", 1);
        }
    }

    @Test
    void hasManyThroughOfAnUnsavedParentTouchesNoRow() throws SQLException {
        try (ThroughDb db = ThroughDb.open()) {
            db.seed();
            db.real.statement("insert into users (id, country_id, name) values (9, null, 'Nil')");
            db.real.statement("insert into posts (id, user_id, title) values (9, 9, 'orphan')");
            ThroughModels.Country unsaved = ThroughModels.Country.QUERY.on(db.db).newModel();

            assertReachesNothing(unsaved::posts, "title");
            assertTrue(unsaved.posts().get("posts.id").isEmpty());

            assertUnchanged(db.db, "posts", "title", 7);
        }
    }

    @Test
    void hasOneThroughOfAnUnsavedParentTouchesNoRow() throws SQLException {
        try (ThroughDb db = ThroughDb.open()) {
            db.seed();
            ThroughModels.Mechanic unsaved = ThroughModels.Mechanic.QUERY.on(db.db).newModel();

            assertReachesNothing(unsaved::owner, "name");

            assertUnchanged(db.db, "owners", "name", 1);
        }
    }

    @Test
    void morphedByManyOfAnUnsavedParentTouchesNoRow() throws SQLException {
        try (RelationDb db = new RelationDb()) {
            MorphToManyModels.register();
            MorphToManyModels.mapAliases();
            MorphToManyModels.createAndSeed(db);
            MorphToManyModels.Tag unsaved = MorphToManyModels.Tag.QUERY.on(db.db).newModel();

            assertReachesNothing(unsaved::posts, "title");

            assertUnchanged(db.db, "mm_posts", "title", 3);
        }
    }

    @Test
    void belongsToManyOfAnUnsavedParentTouchesNoRow() throws SQLException {
        try (BtmDb db = BtmDb.open()) {
            // The shared fixture refuses a null key; an app's own pivot table may allow it.
            db.real.statement("drop table role_user");
            db.real.statement("create table role_user (user_id integer, role_id integer,"
                    + " status text, weight integer, created_at text, updated_at text)");
            db.real.statement("insert into role_user (user_id, role_id) values (null, 1)");
            BtmModels.User unsaved = BtmModels.User.QUERY.on(db.db).newModel();

            assertReachesNothing(unsaved::roles, "name");
            assertTrue(unsaved.roles().get("roles.id").isEmpty());

            assertUnchanged(db.db, "roles", "name", 2);
        }
    }

    @Test
    void morphToManyOfAnUnsavedParentTouchesNoRow() throws SQLException {
        try (RelationDb db = new RelationDb()) {
            MorphToManyModels.register();
            MorphToManyModels.mapAliases();
            MorphToManyModels.createAndSeed(db);
            MorphToManyModels.Post unsaved = MorphToManyModels.Post.QUERY.on(db.db).newModel();

            assertReachesNothing(unsaved::tags, "name");
            assertTrue(unsaved.tags().getQuery().toSql().contains("0 = 1"));

            assertUnchanged(db.db, "mm_tags", "name", 3);
        }
    }

    private static void assertMorphToReachesNothing(int commentId, String table, String column)
            throws SQLException {
        try (RelationDb db = new RelationDb()) {
            MorphToModels.prepare(db);
            db.seed("morph_posts", Map.of("id", 1, "title", "kept"));
            db.seed("morph_comments", Map.of("id", 1, "body", "a"));
            db.seed("morph_comments", Map.of("id", 2, "body", "b", "commentable_type", "post"));
            db.seed("morph_comments", Map.of("id", 3, "body", "c", "commentable_type", "",
                    "commentable_id", 1));
            MorphToModels.Comment comment =
                    MorphToModels.Comment.QUERY.on(db.db).findOrFail(commentId);
            long rows = db.db.table(table).count();

            assertReachesNothing(comment::commentable, column);

            assertUnchanged(db.db, table, column, rows);
        }
    }

    // Each path takes a fresh relation; the or is added both before and after the query is built.
    private static void assertReachesNothing(
            Supplier<? extends Relation<?, ?>> relation, String column) {
        Map<String, Object> change = Map.of(column, CHANGED);

        assertTrue(relation.get().get().isEmpty());
        assertEquals(0, relation.get().rawUpdate(change));
        assertEquals(0, relation.get().getQuery().count());
        assertEquals(0, relation.get().getQuery().delete());
        assertFalse(relation.get().getQuery().exists());

        Relation<?, ?> before = relation.get();
        before.orWhere(before.getRelated().qualifyColumn("id"), ">", 0);
        assertEquals(0, before.rawUpdate(change));
        assertEquals(0, before.getQuery().delete());

        Relation<?, ?> after = relation.get();
        after.getQuery();
        after.orWhere(after.getRelated().qualifyColumn("id"), ">", 0);
        assertTrue(after.get().isEmpty());
        assertEquals(0, after.rawUpdate(change));
    }

    private static void assertUnchanged(QueryFactory db, String table, String column, long rows) {
        assertEquals(rows, db.table(table).count());
        assertEquals(0, db.table(table).where(column, CHANGED).count());
    }
}
