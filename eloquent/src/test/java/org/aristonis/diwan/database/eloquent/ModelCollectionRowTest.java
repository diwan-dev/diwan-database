// --- about start ---
// desc: Tests that model lists compare by row, stay model lists and reload one class only.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.aristonis.diwan.database.eloquent.FakeDb.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;
import java.util.function.UnaryOperator;
import org.aristonis.diwan.collection.EnumerableList;
import org.aristonis.diwan.collection.list.Partition;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.eloquent.TestModels.BlogPost;
import org.aristonis.diwan.database.eloquent.TestModels.User;
import org.aristonis.diwan.database.eloquent.exception.EloquentErrorCode;
import org.aristonis.diwan.database.eloquent.relations.Pivot;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.query.Processor;
import org.aristonis.diwan.database.query.QueryFactory;
import org.junit.jupiter.api.Test;

class ModelCollectionRowTest {

    /** A price keyed by product and level. */
    static final class Price extends Model {
        static final ModelQuery<Price> QUERY = ModelQuery.of(Price.class, Price::new);

        @Override
        protected List<String> compositeKey() {
            return Arrays.asList("product_id", "level_id");
        }
    }

    /** A pivot read without a key column. */
    static final class Membership extends Pivot {
        static final ModelQuery<Membership> QUERY =
                ModelQuery.of(Membership.class, Membership::new);
    }

    static class Post extends Model {
        static final ModelQuery<Post> QUERY = ModelQuery.of(Post.class, Post::new);
    }

    /** A video that is also a post, so one list can hold both. */
    static final class Video extends Post {
        static final ModelQuery<Video> VIDEOS = ModelQuery.of(Video.class, Video::new);
    }

    private final FakeDb fake = new FakeDb();
    private final ModelQuery<User> users = User.QUERY.on(fake.db);

    private ModelCollection<User> load(ModelQuery<User> query, Object... keys) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Object key : keys) {
            rows.add(row("id", key));
        }
        return query.hydrate(rows);
    }

    private ModelCollection<User> load(Object... keys) {
        return load(users, keys);
    }

    // FakeDb names its connection "fake", so a second name needs a wrapper around it.
    private QueryFactory otherConnection() {
        Connection renamed = (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(), new Class<?>[] {Connection.class},
                (proxy, method, args) ->
                        "getName".equals(method.getName())
                                ? "other" : method.invoke(fake.connection, args));
        return QueryFactory.of(renamed, new FakeDb.Grammar(), new Processor());
    }

    private static long key(User user) {
        return ((Number) user.getKey()).longValue();
    }

    private static void assertModels(List<?> actual, Object... expected) {
        assertEquals(expected.length, actual.size());
        for (int i = 0; i < expected.length; i++) {
            assertSame(expected[i], actual.get(i), "position " + i);
        }
    }

    private static void assertHolds(List<User> result, long present, long absent) {
        assertInstanceOf(ModelCollection.class, result);
        assertTrue(result.contains(present));
        assertFalse(result.contains(absent));
    }

    private static void assertHolds(List<User> result, long present) {
        assertInstanceOf(ModelCollection.class, result);
        assertTrue(result.contains(present));
    }

    private static void assertReadOnly(List<User> list) {
        User model = list.get(0);
        assertThrows(UnsupportedOperationException.class, () -> list.set(0, model));
        assertThrows(UnsupportedOperationException.class, () -> list.sort((a, b) -> 0));
        assertThrows(UnsupportedOperationException.class, () -> list.remove(0));
        assertThrows(UnsupportedOperationException.class,
                () -> list.replaceAll(UnaryOperator.identity()));
        assertThrows(UnsupportedOperationException.class, () -> {
            java.util.Iterator<User> iterator = list.iterator();
            iterator.next();
            iterator.remove();
        });
        ListIterator<User> iterator = list.listIterator();
        iterator.next();
        assertThrows(UnsupportedOperationException.class, () -> iterator.set(model));
        assertThrows(UnsupportedOperationException.class, () -> iterator.add(model));
        assertThrows(UnsupportedOperationException.class, iterator::remove);
    }

    // ---- set operations ----

    @Test
    void uniqueKeepsTheFirstCopyOfEachRow() {
        ModelCollection<User> first = load(3, 1, 2);
        ModelCollection<User> second = load(3, 1, 2);

        EnumerableList<User> unique = first.concat(second).unique();

        assertModels(unique, first.get(0), first.get(1), first.get(2));
    }

    @Test
    void duplicatesListsTheLaterCopiesOfEachRow() {
        ModelCollection<User> first = load(3, 1, 2);
        ModelCollection<User> second = load(3, 1, 2);

        EnumerableList<User> duplicates = first.concat(second).duplicates();

        assertModels(duplicates, second.get(0), second.get(1), second.get(2));
    }

    @Test
    void diffDropsTheRowsOfTheOtherList() {
        ModelCollection<User> models = load(3, 1, 2);

        assertModels(models.diff(load(1)), models.get(0), models.get(2));
        assertTrue(models.diff(load(3, 1, 2)).isEmpty());
    }

    @Test
    void intersectionKeepsTheRowsOfTheOtherList() {
        ModelCollection<User> models = load(3, 1, 2);

        assertModels(models.intersection(load(2, 3)), models.get(0), models.get(2));
        assertModels(models.intersection(load(3, 1, 2)),
                models.get(0), models.get(1), models.get(2));
    }

    @Test
    void modeCountsRowsAndReturnsTheFirstCopy() {
        ModelCollection<User> models = load(3, 1, 2);

        EnumerableList<User> mode = models.concat(load(1)).mode();

        assertModels(mode, models.get(1));
    }

    @Test
    void wholeNumberKeysMatchAcrossWidthsButNotText() {
        ModelCollection<User> models = load(1, 1L, "1", 0, 0L);
        User one = models.get(0);
        User text = models.get(2);
        User zero = models.get(3);

        assertModels(models.unique(), one, text, zero);
        assertModels(models.duplicates(), models.get(1), models.get(4));
        assertModels(models.diff(load(1L)), text, zero, models.get(4));
        assertModels(models.intersection(load(0)), zero, models.get(4));
        assertModels(models.mode(), one, zero);
    }

    @Test
    void decimalKeysOfDifferentScaleStayApart() {
        ModelCollection<User> models =
                load(new BigDecimal("1.0"), new BigDecimal("1.00"), new BigDecimal("1.0"));

        assertModels(models.unique(), models.get(0), models.get(1));
        assertModels(models.duplicates(), models.get(2));
        assertModels(models.diff(load(new BigDecimal("1.0"))), models.get(1));
        assertModels(models.intersection(load(new BigDecimal("1.00"))), models.get(1));
        assertModels(models.mode(), models.get(0));
    }

    @Test
    void aDecimalKeyMatchesAKeyOfEqualValueButNotAModelOfAnotherScale() {
        ModelCollection<User> models = load(new BigDecimal("1.0"));
        User sameValue = load(new BigDecimal("1.00")).get(0);

        assertTrue(models.contains(new BigDecimal("1.00")));
        assertEquals(0, models.indexOf(new BigDecimal("1.00")));
        assertFalse(models.contains(sameValue));
        assertEquals(-1, models.indexOf(sameValue));
    }

    @Test
    void textKeysAreRowsOfTheirOwnButMatchNumbersAsKeys() {
        ModelCollection<User> texts = load("1", "01");
        ModelCollection<User> ones = load(1L);

        assertModels(texts.unique(), texts.get(0), texts.get(1));
        assertTrue(texts.duplicates().isEmpty());
        assertTrue(ones.contains("01"));
        assertEquals(0, ones.indexOf("01"));
        assertFalse(ones.contains(texts.get(1)));
    }

    @Test
    void compositeKeysCompareByEveryPart() {
        ModelQuery<Price> prices = Price.QUERY.on(fake.db);
        ModelCollection<Price> models = prices.hydrate(Arrays.asList(
                row("product_id", 3, "level_id", 1),
                row("product_id", 1, "level_id", 1),
                row("product_id", 3, "level_id", 2),
                row("product_id", 3L, "level_id", 1L)));
        ModelCollection<Price> other =
                prices.hydrate(Arrays.asList(row("product_id", 3, "level_id", 1)));

        assertModels(models.unique(), models.get(0), models.get(1), models.get(2));
        assertModels(models.duplicates(), models.get(3));
        assertModels(models.diff(other), models.get(1), models.get(2));
        assertModels(models.intersection(other), models.get(0), models.get(3));
        assertModels(models.mode(), models.get(0));
    }

    @Test
    void theSameKeyInAnotherTableIsAnotherRow() {
        ModelCollection<User> models = load(3, 1, 2);
        ModelCollection<BlogPost> posts = BlogPost.QUERY.on(fake.db)
                .hydrate(Arrays.asList(row("id", 3), row("id", 1), row("id", 2)));

        assertModels(models.diff(posts), models.get(0), models.get(1), models.get(2));
        assertTrue(models.intersection(posts).isEmpty());
    }

    @Test
    void theSameKeyOnAnotherConnectionIsAnotherRow() {
        ModelCollection<User> here = load(3, 1, 2);
        ModelCollection<User> there = load(User.QUERY.on(otherConnection()), 3, 1, 2);
        EnumerableList<User> both = here.concat(there);
        Object[] all = {here.get(0), here.get(1), here.get(2),
            there.get(0), there.get(1), there.get(2)};

        assertModels(both.unique(), all);
        assertTrue(both.duplicates().isEmpty());
        assertModels(both.mode(), all);
        assertModels(here.diff(there), here.get(0), here.get(1), here.get(2));
        assertTrue(here.intersection(there).isEmpty());
    }

    @Test
    void twoModelClassesOnTwoTablesWithTheSameKeyAreTwoRows() {
        ModelQuery<Post> posts = Post.QUERY.on(fake.db);
        Post post = posts.hydrate(Collections.singletonList(row("id", 1))).get(0);
        Post video = Video.VIDEOS.on(fake.db)
                .hydrate(Collections.singletonList(row("id", 1))).get(0);
        Post videoAgain = Video.VIDEOS.on(fake.db)
                .hydrate(Collections.singletonList(row("id", 1))).get(0);
        ModelCollection<Post> mixed = new ModelCollection<>(Arrays.asList(post, video), posts);
        ModelCollection<Post> withCopy =
                new ModelCollection<>(Arrays.asList(post, video, videoAgain), posts);

        assertModels(mixed.unique(), post, video);
        assertTrue(mixed.duplicates().isEmpty());
        assertModels(withCopy.mode(), video);
    }

    @Test
    void unsavedModelsAreEachARowOfTheirOwn() {
        User first = users.newModel();
        User second = users.newModel();
        ModelCollection<User> models = new ModelCollection<>(Arrays.asList(first, second), users);

        assertModels(models.unique(), first, second);
        assertTrue(models.duplicates().isEmpty());
        assertModels(models.diff(Collections.singletonList(users.newModel())), first, second);
        assertModels(models.intersection(Collections.singletonList(second)), second);
        assertModels(models.mode(), first, second);
    }

    @Test
    void pivotsWithoutAKeyAreEachARowOfTheirOwn() {
        ModelQuery<Membership> memberships = Membership.QUERY.on(fake.db);
        ModelCollection<Membership> models = memberships.hydrate(Arrays.asList(
                row("user_id", 1, "role_id", 1), row("user_id", 1, "role_id", 1)));
        ModelCollection<Membership> other =
                memberships.hydrate(Arrays.asList(row("user_id", 1, "role_id", 1)));

        assertModels(models.unique(), models.get(0), models.get(1));
        assertTrue(models.duplicates().isEmpty());
        assertModels(models.diff(other), models.get(0), models.get(1));
        assertTrue(models.intersection(other).isEmpty());
        assertModels(models.mode(), models.get(0), models.get(1));
    }

    @Test
    void nullInTheOtherListMatchesNoModel() {
        ModelCollection<User> models = load(3, 1, 2);
        List<User> other = Arrays.asList(null, load(1).get(0));

        assertModels(models.diff(other), models.get(0), models.get(2));
        assertModels(models.intersection(other), models.get(1));
    }

    @Test
    void aKeyInTheOtherListMatchesNoModel() {
        ModelCollection<User> models = load(3, 1, 2);
        List<Object> other = Arrays.asList(1L, load(2).get(0));

        assertModels(models.diff(other), models.get(0), models.get(1));
        assertModels(models.intersection(other), models.get(2));
    }

    // ---- results stay model lists ----

    @Test
    void filteredAndOrderedResultsMatchKeys() {
        ModelCollection<User> models = load(3, 1, 2);

        assertHolds(models.filter(user -> key(user) != 2), 1, 2);
        assertHolds(models.reject(user -> key(user) == 2), 3, 2);
        assertHolds(models.sortBy(user -> key(user)), 3);
        assertHolds(models.take(2), 1, 2);
        assertHolds(models.where(User::getKey, 2), 2, 1);
    }

    @Test
    void splitAndGroupedResultsMatchKeys() {
        ModelCollection<User> models = load(3, 1, 2);

        Partition<User> partition = models.partition(user -> key(user) > 1);
        EnumerableList<EnumerableList<User>> chunks = models.chunk(2);
        Map<Boolean, EnumerableList<User>> groups = models.groupBy(user -> key(user) > 1);

        assertHolds(partition.passed(), 2, 1);
        assertHolds(partition.failed(), 1, 2);
        assertHolds(chunks.get(0), 1, 2);
        assertHolds(chunks.get(1), 2, 1);
        assertHolds(groups.get(true), 3, 1);
        assertHolds(groups.get(false), 1, 3);
    }

    @Test
    void concatReturnsAModelListThatTheSourceOfTheItemsCannotChange() {
        List<User> added = new ArrayList<>(load(4));

        EnumerableList<User> joined = load(3, 1, 2).concat(added);
        added.add(load(5).get(0));

        assertHolds(joined, 4);
        assertEquals(4, joined.size());
    }

    @Test
    void concatWithNullGivesAPlainList() {
        ModelCollection<User> models = load(3, 1, 2);

        EnumerableList<User> joined = models.concat(Collections.singletonList(null));

        assertFalse(joined instanceof ModelCollection);
        assertEquals(4, joined.size());
        assertTrue(joined.contains(models.get(1)));
        assertFalse(joined.contains(load(1).get(0)));
    }

    // ---- contains, indexOf, lastIndexOf, subList ----

    @Test
    void aModelIsFoundByItsRow() {
        ModelCollection<User> models = load(1, 2, 1);
        User sameRow = load(1).get(0);

        assertTrue(models.contains(sameRow));
        assertEquals(0, models.indexOf(sameRow));
        assertEquals(2, models.lastIndexOf(sameRow));
    }

    @Test
    void aKeyIsFoundAsFindMatchesIt() {
        ModelCollection<User> models = load(0, 2, 0L);

        assertTrue(models.contains(2L));
        assertEquals(1, models.indexOf(2L));
        assertEquals(1, models.indexOf("2"));
        assertEquals(0, models.indexOf(0));
        assertEquals(2, models.lastIndexOf(0));
    }

    @Test
    void whatIsMissingIsNotFound() {
        ModelCollection<User> models = load(3, 1, 2);

        for (Object missing : new Object[] {load(9).get(0), 9, users.newModel(), null}) {
            assertFalse(models.contains(missing));
            assertEquals(-1, models.indexOf(missing));
            assertEquals(-1, models.lastIndexOf(missing));
        }
    }

    @Test
    void aModelOfAnotherTableOrConnectionIsNotFoundEvenWithTheSameKey() {
        ModelCollection<User> models = load(3, 1, 2);
        BlogPost post = BlogPost.QUERY.on(fake.db)
                .hydrate(Collections.singletonList(row("id", 1))).get(0);
        User elsewhere = load(User.QUERY.on(otherConnection()), 1).get(0);

        for (Object other : new Object[] {post, elsewhere}) {
            assertFalse(models.contains(other));
            assertEquals(-1, models.indexOf(other));
            assertEquals(-1, models.lastIndexOf(other));
        }
    }

    @Test
    void anUnsavedModelInTheListIsFoundOnlyByItself() {
        User unsaved = users.newModel();
        ModelCollection<User> models =
                new ModelCollection<>(Arrays.asList(load(3).get(0), unsaved), users);

        assertEquals(1, models.indexOf(unsaved));
        assertEquals(1, models.lastIndexOf(unsaved));
        assertEquals(-1, models.indexOf(users.newModel()));
        assertFalse(models.contains(null));
    }

    @Test
    void subListIsAModelListOfTheRange() {
        ModelCollection<User> models = load(3, 1, 2);

        List<User> range = models.subList(1, 3);

        assertHolds(range, 2, 3);
        assertModels(range, models.get(1), models.get(2));
        assertEquals(1, range.indexOf(load(2).get(0)));
    }

    @Test
    void subListRejectsABadRange() {
        ModelCollection<User> models = load(3, 1, 2);

        assertThrows(IndexOutOfBoundsException.class, () -> models.subList(-1, 1));
        assertThrows(IndexOutOfBoundsException.class, () -> models.subList(0, 4));
        assertThrows(IllegalArgumentException.class, () -> models.subList(2, 1));
    }

    @Test
    void derivedModelListsRefuseChanges() {
        ModelCollection<User> models = load(3, 1, 2);

        assertReadOnly(models.filter(user -> key(user) > 1));
        assertReadOnly(models.groupBy(user -> key(user) > 1).get(true));
        assertReadOnly(models.subList(1, 3));
    }

    // ---- fresh ----

    @Test
    void freshRefusesModelsOfTwoClassesBeforeAnyQuery() {
        ModelQuery<Post> posts = Post.QUERY.on(fake.db);
        Post post = posts.hydrate(Collections.singletonList(row("id", 1))).get(0);
        Post video = Video.VIDEOS.on(fake.db)
                .hydrate(Collections.singletonList(row("id", 1))).get(0);
        ModelCollection<Post> mixed = new ModelCollection<>(Arrays.asList(post, video), posts);

        DiwanDatabaseException error =
                assertThrows(DiwanDatabaseException.class, mixed::fresh);

        assertEquals(EloquentErrorCode.MODEL_CLASS_MISMATCH, error.errorCode());
        assertTrue(fake.calls.isEmpty());
    }

    @Test
    void freshReloadsModelsOfOneClassInListOrder() {
        ModelCollection<User> models = load(2, 1);
        fake.returns("select * from \"users\" where \"users\".\"id\" in (?, ?)",
                row("id", 1L), row("id", 2L));

        ModelCollection<User> fresh = models.fresh();

        assertEquals(1, fake.calls.size());
        assertEquals(2L, key(fresh.get(0)));
        assertEquals(1L, key(fresh.get(1)));
    }
}
