// --- about start ---
// desc: Tests automatic eager loading when a read on one model loads the relation for the whole
//   result.
// --- about end ---
package org.aristonis.diwan.database.eloquent.relations;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import org.aristonis.diwan.database.eloquent.CompositeKey;
import org.aristonis.diwan.database.eloquent.Model;
import org.aristonis.diwan.database.eloquent.ModelCollection;
import org.aristonis.diwan.database.eloquent.ModelQuery;
import org.aristonis.diwan.database.eloquent.exception.LazyLoadingViolationException;
import org.aristonis.diwan.database.eloquent.exception.RelationNotFoundException;
import org.aristonis.diwan.database.eloquent.page.CursorModelPage;
import org.aristonis.diwan.database.eloquent.page.ModelPage;
import org.aristonis.diwan.database.eloquent.page.SimpleModelPage;
import org.aristonis.diwan.database.eloquent.relations.ChaperoneTest.Member;
import org.aristonis.diwan.database.eloquent.relations.ChaperoneTest.Note;
import org.aristonis.diwan.database.eloquent.relations.MorphToModels.Comment;
import org.aristonis.diwan.database.eloquent.relations.MorphToModels.Post;
import org.aristonis.diwan.database.eloquent.relations.MorphToModels.Video;
import org.aristonis.diwan.database.eloquent.relations.RelationModels.User;
import org.aristonis.diwan.database.query.QueryCursor;
import org.aristonis.diwan.database.sqlite.SQLiteSchema;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Automatic eager loading: a read on one model of a result loads the relation for the whole result. */
class AutoloadTest {

    private static final List<String> PRICE_KEYS = Arrays.asList("product_id", "level_id");

    /** SQLite binds at most this many eager keys in one query. */
    private static final int FIRST_CHUNK_KEYS = 900;

    private static final int ALL_KEYS = 1_000;

    private RelationDb db;

    /** A user whose {@code titled} relation matches posts by the user's name, so equal names share a list. */
    static final class Tagged extends Model {
        static final ModelQuery<Tagged> QUERY = ModelQuery.of(Tagged.class, Tagged::new);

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
            return RelationMap.of(Tagged.class).add("titled", Tagged::titled);
        }

        public HasMany<RelationModels.Post> titled() {
            return hasMany(RelationModels.Post.class, "title", "name");
        }
    }

    /** A user with a relation whose own query sets a limit. */
    static final class Limited extends Model {
        static final ModelQuery<Limited> QUERY = ModelQuery.of(Limited.class, Limited::new);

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
            return RelationMap.of(Limited.class).add("latest", Limited::latest);
        }

        public HasMany<RelationModels.Post> latest() {
            return hasMany(RelationModels.Post.class, "user_id").limit(1);
        }
    }

    /** A price keyed by product and level, with the notes written against that pair. */
    static final class Price extends Model {
        static final ModelQuery<Price> QUERY = ModelQuery.of(Price.class, Price::new);

        @Override
        protected String table() {
            return "autoload_prices";
        }

        @Override
        protected boolean timestamps() {
            return false;
        }

        @Override
        protected List<String> compositeKey() {
            return PRICE_KEYS;
        }

        @Override
        protected RelationMap<?> relations() {
            return RelationMap.of(Price.class).add("notes", Price::notes);
        }

        public HasMany<PriceNote> notes() {
            return hasMany(PriceNote.class, PRICE_KEYS, PRICE_KEYS);
        }
    }

    /** A note written against a product and level. */
    static final class PriceNote extends Model {
        static final ModelQuery<PriceNote> QUERY = ModelQuery.of(PriceNote.class, PriceNote::new);

        @Override
        protected String table() {
            return "autoload_notes";
        }

        @Override
        protected boolean timestamps() {
            return false;
        }
    }

    /** A user over a text key, so eager keys are bound and split into chunks. */
    static final class ChunkUser extends Model {
        static final ModelQuery<ChunkUser> QUERY = ModelQuery.of(ChunkUser.class, ChunkUser::new);

        @Override
        protected String table() {
            return "users";
        }

        @Override
        protected String keyType() {
            return "string";
        }

        @Override
        protected boolean timestamps() {
            return false;
        }

        @Override
        protected RelationMap<?> relations() {
            return RelationMap.of(ChunkUser.class).add("posts", ChunkUser::posts);
        }

        public HasMany<ChunkPost> posts() {
            return hasMany(ChunkPost.class, "user_id");
        }
    }

    /** A post that fails to load while the failure switch is on and its owner key is past the first chunk. */
    static final class ChunkPost extends Model {
        static final ModelQuery<ChunkPost> QUERY = ModelQuery.of(ChunkPost.class, ChunkPost::new);
        static final AtomicBoolean FAIL_PAST_FIRST_CHUNK = new AtomicBoolean();

        @Override
        protected String table() {
            return "posts";
        }

        @Override
        protected boolean timestamps() {
            return false;
        }

        @Override
        protected void retrieved() {
            if (FAIL_PAST_FIRST_CHUNK.get() && ((Number) getAttribute("user_id")).longValue() > FIRST_CHUNK_KEYS) {
                throw new IllegalStateException("post load failed");
            }
        }
    }

    @BeforeEach
    void open() throws SQLException {
        db = new RelationDb();
        db.seed("users", Map.of("id", 1, "name", "Ann"));
        db.seed("users", Map.of("id", 2, "name", "Bob"));
        db.seed("users", Map.of("id", 3, "name", "Cid"));
        db.seed("posts", Map.of("id", 1, "user_id", 1, "title", "p1"));
        db.seed("posts", Map.of("id", 2, "user_id", 1, "title", "p2"));
        db.seed("posts", Map.of("id", 3, "user_id", 2, "title", "p3"));
        db.seed("posts", Map.of("id", 4, "user_id", 3, "title", "p4"));
        db.seed("comments", Map.of("id", 1, "post_id", 1, "body", "c1"));
        db.seed("comments", Map.of("id", 2, "post_id", 2, "body", "c2"));
        db.seed("comments", Map.of("id", 3, "post_id", 3, "body", "c3"));
        db.seed("comments", Map.of("id", 4, "post_id", 4, "body", "c4"));
        db.seed("profiles", Map.of("id", 1, "user_id", 1, "bio", "hi"));
        db.seed("profiles", Map.of("id", 2, "user_id", 2, "bio", "yo"));
    }

    @AfterEach
    void close() throws SQLException {
        ModelQuery.automaticallyEagerLoadRelationships(false);
        ModelQuery.preventLazyLoading(false);
        ChunkPost.FAIL_PAST_FIRST_CHUNK.set(false);
        db.close();
    }

    private ModelCollection<User> users() {
        ModelCollection<User> users = User.QUERY.on(db.db).query().orderBy("id").get();
        db.clearLog();
        return users;
    }

    private int selectsFrom(String table) {
        int count = 0;
        for (String sql : db.sql()) {
            if (sql.contains("from \"" + table + "\"")) {
                count++;
            }
        }
        return count;
    }

    /** The first read of a relation loads it for every model of the result in one query. */
    @Test
    void firstReadLoadsTheRelationForTheWholeResult() {
        ModelQuery.automaticallyEagerLoadRelationships(true);
        ModelCollection<User> users = users();

        ModelCollection<RelationModels.Post> annPosts = users.get(0).relatedMany("posts");

        assertEquals(1, db.sql().size());
        assertEquals(2, annPosts.size());
        assertEquals(1, users.get(1).relatedMany("posts").size());
        assertEquals(1, users.get(2).relatedMany("posts").size());
        assertEquals(1, db.sql().size());
    }

    /** A read on a model that a group load returned batches over all models of that load. */
    @Test
    void nestedReadsBatchOverTheLoadedModels() {
        ModelQuery.automaticallyEagerLoadRelationships(true);
        ModelCollection<User> users = users();
        List<RelationModels.Post> posts = new ArrayList<>();
        for (User user : users) {
            posts.addAll(user.<RelationModels.Post>relatedMany("posts"));
        }
        db.clearLog();

        ModelCollection<RelationModels.Comment> comments = posts.get(0).relatedMany("comments");

        assertEquals(1, db.sql().size());
        assertEquals(1, comments.size());
        for (RelationModels.Post post : posts) {
            assertTrue(post.relationLoaded("comments"));
        }
    }

    /** With the switch off, each model reads its relation with its own query. */
    @Test
    void offByDefault() {
        ModelCollection<User> users = users();

        for (User user : users) {
            user.relatedMany("posts");
        }

        assertFalse(ModelQuery.automaticallyEagerLoadsRelationships());
        assertEquals(3, selectsFrom("posts"));
    }

    /** A single-row result and first() read lazily, one query for that model. */
    @Test
    void singleModelResultIsNotGrouped() {
        ModelQuery.automaticallyEagerLoadRelationships(true);
        User ann = User.QUERY.on(db.db).query().first().orElseThrow();
        User single = User.QUERY.on(db.db).query().where("id", 2).get().get(0);
        db.clearLog();

        ModelCollection<RelationModels.Post> annPosts = ann.relatedMany("posts");
        ModelCollection<RelationModels.Post> bobPosts = single.relatedMany("posts");

        assertEquals(2, annPosts.size());
        assertEquals(1, bobPosts.size());
        assertEquals(2, db.sql().size());
        assertEquals(2, selectsFrom("posts"));
    }

    /** A lazy relation read that returns several rows groups them, so one read loads for all of them. */
    @Test
    void lazyRelationResultOfManyRowsIsGrouped() {
        ModelQuery.automaticallyEagerLoadRelationships(true);
        User ann = User.QUERY.on(db.db).query().first().orElseThrow();
        ModelCollection<RelationModels.Post> annPosts = ann.relatedMany("posts");
        db.clearLog();

        annPosts.get(0).relatedMany("comments");

        assertEquals(2, annPosts.size());
        assertEquals(1, db.sql().size());
        assertTrue(annPosts.get(1).relationLoaded("comments"));
    }

    /** The per-collection call batches reads with the switch off and returns the same collection. */
    @Test
    void perCollectionCallBatches() {
        ModelCollection<User> users = users();

        ModelCollection<User> returned = users.withRelationshipAutoloading();
        users.get(0).relatedMany("posts");

        assertSame(users, returned);
        assertEquals(1, db.sql().size());
        assertTrue(users.get(1).relationLoaded("posts"));
        assertTrue(users.get(2).relationLoaded("posts"));
    }

    /** A one-model collection still batches the reads on the models it loads. */
    @Test
    void oneModelCollectionBatchesNestedReads() {
        ModelCollection<User> one = User.QUERY.on(db.db).query().where("id", 1).get();
        one.withRelationshipAutoloading();
        db.clearLog();
        ModelCollection<RelationModels.Post> posts = one.get(0).relatedMany("posts");
        db.clearLog();

        posts.get(0).relatedMany("comments");

        assertEquals(1, db.sql().size());
        assertTrue(posts.get(1).relationLoaded("comments"));
    }

    /** A grouped read loads under the lazy-loading guard, while an ungrouped read still throws. */
    @Test
    void groupedReadNeverTripsTheGuard() {
        ModelQuery.preventLazyLoading(true);
        ModelQuery.automaticallyEagerLoadRelationships(true);
        ModelCollection<User> grouped = users();

        ModelCollection<RelationModels.Post> posts = grouped.get(0).relatedMany("posts");

        assertEquals(2, posts.size());
        assertEquals(1, db.sql().size());

        ModelQuery.automaticallyEagerLoadRelationships(false);
        ModelCollection<User> plain = users();

        assertThrows(LazyLoadingViolationException.class, () -> plain.get(0).relatedMany("posts"));
        assertTrue(db.sql().isEmpty());
    }

    /** A morph-to read loads each target type once, and a later read batches per class. */
    @Test
    void morphToGroupsLoadPerClass() {
        MorphToModels.prepare(db);
        db.seed("morph_authors", Map.of("id", 1, "name", "Ann"));
        db.seed("morph_authors", Map.of("id", 2, "name", "Bob"));
        db.seed("morph_posts", Map.of("id", 5, "title", "post five", "author_id", 1));
        db.seed("morph_posts", Map.of("id", 6, "title", "post six", "author_id", 2));
        db.seed("morph_videos", Map.of("id", 5, "title", "video five", "author_id", 2));
        seedMorphComment(1, "post", 5);
        seedMorphComment(2, "video", 5);
        seedMorphComment(3, "post", 6);
        ModelQuery.automaticallyEagerLoadRelationships(true);
        ModelCollection<Comment> comments = Comment.QUERY.on(db.db).query().orderBy("id").get();
        db.clearLog();

        Post firstPost = comments.get(0).related("commentable");
        Video video = comments.get(1).related("commentable");
        Post secondPost = comments.get(2).related("commentable");

        assertEquals(2, db.sql().size());
        assertEquals(1, selectsFrom("morph_posts"));
        assertEquals(1, selectsFrom("morph_videos"));
        db.clearLog();

        firstPost.related("author");

        assertEquals(1, db.sql().size());
        assertEquals(1, selectsFrom("morph_authors"));
        assertTrue(secondPost.relationLoaded("author"));
        assertFalse(video.relationLoaded("author"));
    }

    private void seedMorphComment(int id, String type, int commentableId) {
        Map<String, Object> row = new HashMap<>();
        row.put("id", id);
        row.put("body", "c" + id);
        row.put("commentable_type", type);
        row.put("commentable_id", commentableId);
        db.seed("morph_comments", row);
    }

    /** A later group load leaves the relation values of two parents with equal keys unchanged and read-only. */
    @Test
    void autoloadNeverChangesASharedRelationList() {
        db.seed("users", Map.of("id", 4, "name", "Ann"));
        db.seed("posts", Map.of("id", 10, "user_id", 9, "title", "Ann"));
        db.seed("posts", Map.of("id", 11, "user_id", 9, "title", "Ann"));
        db.seed("comments", Map.of("id", 10, "post_id", 10, "body", "c10"));
        ModelQuery.automaticallyEagerLoadRelationships(true);
        ModelCollection<Tagged> tagged = Tagged.QUERY.on(db.db).query().orderBy("id").get();
        ModelCollection<RelationModels.Post> first0 = tagged.get(0).relatedMany("titled");
        ModelCollection<RelationModels.Post> first3 = tagged.get(3).relatedMany("titled");
        assertEquals(first0.size(), first3.size());
        for (int i = 0; i < first0.size(); i++) {
            assertSame(first0.get(i), first3.get(i));
        }
        db.clearLog();

        first0.get(0).relatedMany("comments");

        assertEquals(1, db.sql().size());
        assertSame(first0, tagged.get(0).relatedMany("titled"));
        assertSame(first3, tagged.get(3).relatedMany("titled"));
        assertEquals(2, first0.size());
        assertEquals(2, first3.size());
        RelationModels.Post first = first0.get(0);
        assertThrows(UnsupportedOperationException.class, () -> first0.add(first));
        assertThrows(UnsupportedOperationException.class, () -> first0.remove(0));
        assertThrows(UnsupportedOperationException.class, () -> first3.add(first));
        assertThrows(UnsupportedOperationException.class, () -> first3.remove(0));
    }

    /** A failed group load marks no model as loaded and a later read succeeds. */
    @Test
    void failedGroupLoadLeavesNothingLoaded() {
        ModelQuery.automaticallyEagerLoadRelationships(true);
        ModelCollection<User> users = users();
        db.real.statement("drop table posts");

        assertThrows(RuntimeException.class, () -> users.get(0).relatedMany("posts"));

        for (User user : users) {
            assertFalse(user.relationLoaded("posts"));
        }
        SQLiteSchema.of(db.real).create("posts", t -> {
            t.id();
            t.integer("user_id").nullable();
            t.string("title");
        });
        db.seed("posts", Map.of("id", 1, "user_id", 1, "title", "p1"));
        db.clearLog();

        ModelCollection<RelationModels.Post> annPosts = users.get(0).relatedMany("posts");

        assertEquals(1, db.sql().size());
        assertEquals(1, annPosts.size());
        assertTrue(users.get(1).relationLoaded("posts"));
        assertTrue(users.get(1).<RelationModels.Post>relatedMany("posts").isEmpty());
    }

    /** A group load whose second key chunk fails leaves no model loaded, and a later read loads them. */
    @Test
    void failureInALaterKeyChunkLeavesNothingLoaded() {
        for (int id = 4; id <= ALL_KEYS; id++) {
            db.seed("users", Map.of("id", id, "name", "u" + id));
        }
        db.seed("posts", Map.of("id", 100, "user_id", ALL_KEYS, "title", "late"));
        ModelQuery.automaticallyEagerLoadRelationships(true);
        ModelCollection<ChunkUser> users = ChunkUser.QUERY.on(db.db).query().orderBy("id").get();
        ChunkPost.FAIL_PAST_FIRST_CHUNK.set(true);

        assertThrows(RuntimeException.class, () -> users.get(0).relatedMany("posts"));

        assertEquals(ALL_KEYS, users.size());
        for (ChunkUser user : users) {
            assertFalse(user.relationLoaded("posts"));
        }
        ChunkPost.FAIL_PAST_FIRST_CHUNK.set(false);

        ModelCollection<ChunkPost> annPosts = users.get(0).relatedMany("posts");

        assertEquals(2, annPosts.size());
        assertTrue(users.get(ALL_KEYS - 1).relationLoaded("posts"));
        assertEquals(1, users.get(ALL_KEYS - 1).relatedMany("posts").size());
    }

    /** Models streamed from a cursor read their relations one query each. */
    @Test
    void cursorReadsAreNotGrouped() {
        ModelQuery.automaticallyEagerLoadRelationships(true);
        List<User> streamed = new ArrayList<>();
        try (QueryCursor<User> cursor = User.QUERY.on(db.db).query().orderBy("id").cursor()) {
            for (User user : cursor) {
                streamed.add(user);
            }
        }
        db.clearLog();

        for (User user : streamed) {
            user.relatedMany("posts");
        }

        assertEquals(3, streamed.size());
        assertEquals(3, selectsFrom("posts"));
    }

    /** A lazy sequence groups the models of each page, not the whole sequence. */
    @Test
    void lazyPagesGroupPerPage() {
        ModelQuery.automaticallyEagerLoadRelationships(true);
        List<User> all = new ArrayList<>();
        for (User user : User.QUERY.on(db.db).query().orderBy("id").lazy(2)) {
            all.add(user);
        }
        db.clearLog();

        all.get(0).relatedMany("posts");

        assertEquals(3, all.size());
        assertEquals(1, db.sql().size());
        assertTrue(all.get(1).relationLoaded("posts"));
        assertFalse(all.get(2).relationLoaded("posts"));
    }

    /** A model copied without relations or replicated joins no group. */
    @Test
    void copiesAreNotGrouped() {
        ModelQuery.automaticallyEagerLoadRelationships(true);
        ModelCollection<User> users = users();
        User bare = (User) users.get(0).withoutRelations();
        User replica = users.get(0).replicate();

        bare.relatedMany("posts");
        replica.relatedMany("posts");

        assertFalse(users.get(0).relationLoaded("posts"));
        assertFalse(users.get(1).relationLoaded("posts"));
        assertFalse(users.get(2).relationLoaded("posts"));
    }

    /** A relation that is already loaded, set by hand or loaded as null is not queried again. */
    @Test
    void loadedValuesAreKept() {
        ModelQuery.automaticallyEagerLoadRelationships(true);
        ModelCollection<User> users = users();
        users.get(0).setRelation("posts", null);

        users.get(1).relatedMany("posts");
        users.get(0).related("profile");

        assertNull(users.get(0).getRelation("posts"));
        assertTrue(users.get(2).relationLoaded("profile"));
        db.clearLog();
        assertNull(users.get(2).related("profile"));
        assertNull(users.get(0).relatedMany("posts"));
        assertTrue(db.sql().isEmpty());
    }

    /** An unknown relation name throws before any query runs. */
    @Test
    void unknownRelationRunsNoQuery() {
        ModelQuery.automaticallyEagerLoadRelationships(true);
        ModelCollection<User> users = users();

        RelationNotFoundException failure = assertThrows(RelationNotFoundException.class,
                () -> users.get(0).relatedMany("nope"));

        assertEquals("nope", failure.getRelation());
        assertTrue(db.sql().isEmpty());
    }

    /** Chunks and the three paginators group the models of each page. */
    @Test
    void chunkAndPagesGroupPerPage() {
        db.seed("users", Map.of("id", 4, "name", "Dan"));
        ModelQuery.automaticallyEagerLoadRelationships(true);
        List<Integer> queriesPerChunk = new ArrayList<>();
        List<Boolean> secondLoaded = new ArrayList<>();
        User.QUERY.on(db.db).query().orderBy("id").chunk(2, page -> {
            db.clearLog();
            page.get(0).relatedMany("posts");
            queriesPerChunk.add(selectsFrom("posts"));
            secondLoaded.add(page.get(1).relationLoaded("posts"));
            return true;
        });

        assertEquals(Arrays.asList(1, 1), queriesPerChunk);
        assertEquals(Arrays.asList(true, true), secondLoaded);

        ModelPage<User> page = User.QUERY.on(db.db).query().orderBy("id").paginate(2, 1);
        db.clearLog();
        page.items().get(0).relatedMany("posts");
        assertEquals(1, selectsFrom("posts"));
        assertTrue(page.items().get(1).relationLoaded("posts"));

        SimpleModelPage<User> simple = User.QUERY.on(db.db).query().orderBy("id").simplePaginate(2, 1);
        db.clearLog();
        simple.items().get(0).relatedMany("posts");
        assertEquals(1, selectsFrom("posts"));
        assertTrue(simple.items().get(1).relationLoaded("posts"));

        CursorModelPage<User> cursor = User.QUERY.on(db.db).query().orderBy("id").cursorPaginate(2);
        db.clearLog();
        cursor.items().get(0).relatedMany("posts");
        assertEquals(1, selectsFrom("posts"));
        assertTrue(cursor.items().get(1).relationLoaded("posts"));
    }

    /** A child linked to its parent by a group load reads the parent with no query. */
    @Test
    void inverseLinkedByAGroupLoadNeedsNoQuery() {
        assertFalse(Arrays.asList(Member.QUERY, Note.QUERY).contains(null));
        ModelQuery.automaticallyEagerLoadRelationships(true);
        ModelCollection<Member> members = Member.QUERY.on(db.db).query().orderBy("id").get();
        db.clearLog();

        ModelCollection<Note> annNotes = members.get(0).relatedMany("linkedNotes");
        ModelCollection<Note> bobNotes = members.get(1).relatedMany("linkedNotes");
        db.clearLog();

        Member owner = bobNotes.get(0).related("user");

        assertEquals(2, annNotes.size());
        assertSame(members.get(1), owner);
        assertSame(members.get(0), annNotes.get(1).related("user"));
        assertTrue(db.sql().isEmpty());
    }

    /** Models found by composite keys form one group. */
    @Test
    void compositeFindManyIsOneGroup() {
        db.real.statement("create table autoload_prices (product_id integer, level_id integer,"
                + " primary key (product_id, level_id))");
        db.real.statement("create table autoload_notes (id integer primary key, product_id integer,"
                + " level_id integer, body varchar)");
        for (int[] key : new int[][] {{1, 1}, {1, 2}, {2, 1}}) {
            db.real.statement("insert into autoload_prices (product_id, level_id) values (" + key[0] + ", "
                    + key[1] + ")");
            db.real.statement("insert into autoload_notes (product_id, level_id, body) values (" + key[0] + ", "
                    + key[1] + ", 'n')");
        }
        ModelQuery.automaticallyEagerLoadRelationships(true);
        ModelCollection<Price> prices = Price.QUERY.on(db.db).findMany(
                Arrays.asList(CompositeKey.of(1, 1), CompositeKey.of(1, 2), CompositeKey.of(2, 1)));
        db.clearLog();

        prices.get(0).relatedMany("notes");

        assertEquals(3, prices.size());
        assertEquals(1, selectsFrom("autoload_notes"));
        assertEquals(1, db.sql().size());
        for (Price price : prices) {
            assertTrue(price.relationLoaded("notes"));
            assertEquals(1, price.relatedMany("notes").size());
        }
    }

    /** A relation that sets its own limit reads lazily per model without an exception. */
    @Test
    void limitedRelationStaysLazy() {
        ModelQuery.automaticallyEagerLoadRelationships(true);
        ModelCollection<Limited> users = Limited.QUERY.on(db.db).query().orderBy("id").get();
        db.clearLog();

        ModelCollection<RelationModels.Post> first = users.get(0).relatedMany("latest");

        assertEquals(1, first.size());
        assertEquals(1, db.sql().size());
        assertFalse(users.get(1).relationLoaded("latest"));

        users.get(1).relatedMany("latest");

        assertEquals(2, db.sql().size());
    }

    /** A model bound to a new group reads with that group, not with its earlier one. */
    @Test
    void laterBindWins() {
        ModelQuery.automaticallyEagerLoadRelationships(true);
        ModelCollection<User> users = users();
        ModelCollection<RelationModels.Post> annPosts = users.get(0).relatedMany("posts");
        RelationModels.Post bobPost = users.get(1).<RelationModels.Post>relatedMany("posts").get(0);
        annPosts.withRelationshipAutoloading();
        db.clearLog();

        annPosts.get(0).relatedMany("comments");

        assertEquals(1, db.sql().size());
        assertTrue(annPosts.get(1).relationLoaded("comments"));
        assertFalse(bobPost.relationLoaded("comments"));
    }

    /** value, pluck and a direct hydrate of several rows give no group. */
    @Test
    void internalAndDirectHydrateAreNotGrouped() {
        ModelQuery.automaticallyEagerLoadRelationships(true);
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row(1, "Ann"));
        rows.add(row(2, "Bob"));
        ModelCollection<User> hydrated = User.QUERY.on(db.db).hydrate(rows);
        db.clearLog();

        assertEquals("Ann", User.QUERY.on(db.db).query().orderBy("id").value("name").orElseThrow());
        assertEquals(Arrays.asList("Ann", "Bob", "Cid"),
                new ArrayList<Object>(User.QUERY.on(db.db).query().orderBy("id").pluck("name")));
        db.clearLog();
        hydrated.get(0).relatedMany("posts");

        assertEquals(1, db.sql().size());
        assertFalse(hydrated.get(1).relationLoaded("posts"));
        hydrated.get(1).relatedMany("posts");
        assertEquals(2, db.sql().size());
    }

    private static Map<String, Object> row(int id, String name) {
        Map<String, Object> row = new HashMap<>();
        row.put("id", id);
        row.put("name", name);
        return row;
    }

    /** A grouped result keeps batching after the switch is turned off, and a new result is not grouped. */
    @Test
    void groupOutlivesTheSwitch() {
        ModelQuery.automaticallyEagerLoadRelationships(true);
        ModelCollection<User> grouped = users();
        ModelQuery.automaticallyEagerLoadRelationships(false);

        grouped.get(0).relatedMany("posts");

        assertEquals(1, db.sql().size());
        assertTrue(grouped.get(1).relationLoaded("posts"));
        ModelCollection<User> fresh = users();

        fresh.get(0).relatedMany("posts");

        assertEquals(1, db.sql().size());
        assertFalse(fresh.get(1).relationLoaded("posts"));
    }
}
