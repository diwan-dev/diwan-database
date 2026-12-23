// --- about start ---
// desc: Tests a model as a Jsonable: its texts alone and in lists, custom codecs, JSON cast
//   snapshots, models held by values and values that hold themselves.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.aristonis.diwan.database.eloquent.FakeDb.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import org.aristonis.diwan.contracts.support.JsonEncoder;
import org.aristonis.diwan.contracts.support.Jsonable;
import org.aristonis.diwan.contracts.support.exception.DiwanContractsJsonNotFiniteException;
import org.aristonis.diwan.contracts.support.exception.DiwanContractsJsonTooDeepException;
import org.aristonis.diwan.contracts.testing.support.JsonableContract;
import org.aristonis.diwan.database.eloquent.casts.Attribute;
import org.aristonis.diwan.database.eloquent.casts.AttributeEncrypter;
import org.aristonis.diwan.database.eloquent.casts.Cast;
import org.aristonis.diwan.database.eloquent.casts.Casts;
import org.aristonis.diwan.database.eloquent.exception.EloquentErrorCode;
import org.aristonis.diwan.database.eloquent.exception.InvalidCastException;
import org.aristonis.diwan.database.eloquent.json.JsonCodec;
import org.junit.jupiter.api.Test;

class ModelJsonTest {

    // The usual size of a secondary thread's stack on the smallest supported platforms.
    private static final long SMALL_STACK_BYTES = 1024L * 1024L;

    /** Delegates to the standard codec and records every value it is asked to write. */
    static final class RecordingCodec implements JsonCodec, JsonEncoder {
        final List<Object> written = new ArrayList<>();
        final List<Object> writtenPretty = new ArrayList<>();

        @Override
        public JsonEncoder encoder() {
            return this;
        }

        @Override
        public String encode(Object value) {
            written.add(value);
            return JsonCodec.standard().encoder().encode(value);
        }

        @Override
        public String encodePretty(Object value) {
            writtenPretty.add(value);
            return JsonCodec.standard().encoder().encodePretty(value);
        }

        @Override
        public Object decode(String text) {
            return JsonCodec.standard().decode(text);
        }
    }

    /** A person with a hidden attribute and a JSON column. */
    static final class Person extends Model {
        static final ModelQuery<Person> QUERY = ModelQuery.of(Person.class, Person::new);

        @Override
        protected Map<String, Cast<?>> casts() {
            return Map.of("meta", Casts.json());
        }

        @Override
        protected List<String> hidden() {
            return Collections.singletonList("secret");
        }

        @Override
        protected boolean timestamps() {
            return false;
        }
    }

    /** A model that writes through its own codec. */
    static final class Custom extends Model {
        static final ModelQuery<Custom> QUERY = ModelQuery.of(Custom.class, Custom::new);

        final RecordingCodec codec = new RecordingCodec();

        @Override
        protected Map<String, Cast<?>> casts() {
            return Map.of("meta", Casts.json());
        }

        @Override
        protected JsonCodec jsonCodec() {
            return codec;
        }

        @Override
        protected boolean timestamps() {
            return false;
        }
    }

    /** A model whose appended accessor returns the model itself. */
    static final class Mirror extends Model {
        @Override
        protected Map<String, Attribute<?>> accessors() {
            return Map.of("me", Attribute.<Object>get((model, value, attributes) -> model));
        }

        @Override
        protected List<String> appends() {
            return Collections.singletonList("me");
        }

        @Override
        protected boolean timestamps() {
            return false;
        }
    }

    /** A model whose appended accessor returns another model. */
    static final class Buddy extends Model {
        Model friend;

        @Override
        protected Map<String, Attribute<?>> accessors() {
            return Map.of("friend",
                    Attribute.<Object>get((model, value, attributes) -> ((Buddy) model).friend));
        }

        @Override
        protected List<String> appends() {
            return Collections.singletonList("friend");
        }

        @Override
        protected boolean timestamps() {
            return false;
        }
    }

    /** A post whose appended accessor returns its writer. */
    static final class Post extends Model {
        static final ModelQuery<Post> QUERY = ModelQuery.of(Post.class, Post::new);

        Model writer;

        @Override
        protected Map<String, Attribute<?>> accessors() {
            return Map.of("owner",
                    Attribute.<Object>get((model, value, attributes) -> ((Post) model).writer));
        }

        @Override
        protected List<String> appends() {
            return Collections.singletonList("owner");
        }

        @Override
        protected boolean timestamps() {
            return false;
        }
    }

    /** A model with an encrypted attribute that is not hidden. */
    static final class Safe extends Model {
        private final FakeEncrypter encrypter = new FakeEncrypter();

        @Override
        protected Map<String, Cast<?>> casts() {
            return Map.of("code", Casts.encrypted());
        }

        @Override
        protected AttributeEncrypter attributeEncrypter() {
            return encrypter;
        }

        @Override
        protected boolean timestamps() {
            return false;
        }
    }

    private final FakeDb fake = new FakeDb();

    private Person stored() {
        return Person.QUERY.on(fake.db)
                .hydrate(Collections.singletonList(row("id", 1L, "name", "Ann"))).get(0);
    }

    private Post writerOfTwoPosts() {
        Post writer = new Post();
        writer.setRawAttributes(row("name", "Ann"));
        writer.setAppends(Collections.emptyList());
        ModelCollection<Post> posts = Post.QUERY.on(fake.db)
                .hydrate(Arrays.asList(row("title", "a"), row("title", "b")));
        posts.get(0).writer = writer;
        posts.get(1).writer = writer;
        writer.setRelation("posts", posts);
        return writer;
    }

    private static Person person(String name) {
        Person person = new Person();
        person.setRawAttributes(row("name", name));
        return person;
    }

    private static Person withEditor() {
        Person person = person("Ann");
        person.setRelation("editor", person("Bob"));
        return person;
    }

    @Test
    void modelKeepsTheJsonableContract() {
        new JsonableContract(ModelJsonTest::withEditor,
                Map.of("name", "Ann", "editor", Map.of("name", "Bob"))).verifyAll();
    }

    @Test
    void listItemEqualsTheModelText() {
        ModelCollection<Person> people = Person.QUERY.on(fake.db)
                .hydrate(Arrays.asList(row("name", "Ann"), row("name", "Zoë")));
        people.get(0).setRelation("editor", person("Bob"));

        String expected = "[" + people.get(0).toJson() + "," + people.get(1).toJson() + "]";

        assertEquals(expected, people.toJson());
    }

    @Test
    void prettyListKeepsEachModelOnOneLine() {
        ModelCollection<Person> people = Person.QUERY.on(fake.db)
                .hydrate(Arrays.asList(row("name", "Ann"), row("name", "Bob")));

        String expected = "[\n  " + people.get(0).toJson() + ",\n  " + people.get(1).toJson()
                + "\n]";

        assertEquals(expected, people.toPrettyJson());
    }

    @Test
    void prettyModelIndentsItsRelations() {
        Person person = withEditor();

        String pretty = person.toPrettyJson();

        assertTrue(pretty.contains("\n    \"name\": \"Bob\""), pretty);
        assertEquals(JsonCodec.standard().decode(person.toJson()),
                JsonCodec.standard().decode(pretty));
    }

    @Test
    void customCodecWritesCastsAndModelText() {
        Custom model = new Custom();

        model.setAttribute("meta", Map.of("a", 1L));
        model.toJson();

        assertEquals(Map.of("a", 1L), model.codec.written.get(0));
        assertInstanceOf(Map.class, model.codec.written.get(model.codec.written.size() - 1));
        assertTrue(((Map<?, ?>) model.codec.written.get(model.codec.written.size() - 1))
                .containsKey("meta"));
    }

    @Test
    void customCodecWritesTheWholeListWhenPassed() {
        ModelCollection<Custom> models = Custom.QUERY.on(fake.db)
                .hydrate(Collections.singletonList(row("name", "Ann")));
        RecordingCodec codec = new RecordingCodec();

        String text = models.toJson(codec);

        assertEquals("[{\"name\":\"Ann\"}]", text);
        assertEquals(1, codec.written.size());
        assertInstanceOf(List.class, codec.written.get(0));
        assertTrue(models.get(0).codec.written.isEmpty());
    }

    @Test
    void toJsonRejectsANullEncoder() {
        assertThrows(NullPointerException.class, () -> person("Ann").toJson(null));
    }

    @Test
    void listOfDatesIsWrittenAsText() {
        Person person = new Person();
        person.setRawAttributes(row("seen",
                Collections.singletonList(Instant.parse("2026-11-02T10:15:30Z"))));

        assertEquals("{\"seen\":[\"2026-11-02T10:15:30.000000Z\"]}", person.toJson());
    }

    @Test
    void lineSeparatorsAreWrittenRaw() {
        assertEquals("{\"name\":\"a\u2028b\u2029\"}", person("a\u2028b\u2029").toJson());
    }

    @Test
    void selfHoldingMapFailsOnASmallStack() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("self", map);

        assertFailsTooDeep(map);
    }

    @Test
    void selfHoldingListFailsOnASmallStack() {
        List<Object> list = new ArrayList<>();
        list.add(list);

        assertFailsTooDeep(list);
    }

    @Test
    void selfReturningAccessorFailsOnASmallStack() {
        Mirror mirror = new Mirror();

        Throwable failure = failureOnSmallStack(mirror::toJson);

        assertInstanceOf(DiwanContractsJsonTooDeepException.class, failure);
    }

    @Test
    void accessorsReturningEachOtherFailOnASmallStack() {
        Buddy first = new Buddy();
        Buddy second = new Buddy();
        first.friend = second;
        second.friend = first;

        assertInstanceOf(DiwanContractsJsonTooDeepException.class,
                failureOnSmallStack(first::toMap));
    }

    @Test
    void modelReturnedByAnAccessorBecomesAMapWithoutItsHiddenKeys() {
        Buddy holder = new Buddy();
        Person friend = new Person();
        friend.setRawAttributes(row("name", "Bob", "secret", "x"));
        holder.friend = friend;

        assertEquals(Map.of("name", "Bob"), holder.toMap().get("friend"));
        String pretty = holder.toPrettyJson();
        assertTrue(pretty.contains("\n    \"name\": \"Bob\""), pretty);
    }

    @Test
    void accessorLeadingBackToARelationOwnerRepeatsItsAttributesOnly() {
        Post writer = writerOfTwoPosts();

        assertEquals("{\"name\":\"Ann\",\"posts\":["
                + "{\"title\":\"a\",\"owner\":{\"name\":\"Ann\"}},"
                + "{\"title\":\"b\",\"owner\":{\"name\":\"Ann\"}}]}", writer.toJson());
    }

    @Test
    void valueNestedToTheLimitIsCopiedAndOneLevelMoreFails() {
        Person allowed = new Person();
        allowed.setRawAttributes(row("deep", nestedLists(JsonEncoder.DEFAULT_MAX_DEPTH)));
        Person refused = new Person();
        refused.setRawAttributes(row("deep", nestedLists(JsonEncoder.DEFAULT_MAX_DEPTH + 1)));

        assertInstanceOf(List.class, allowed.toMap().get("deep"));
        assertThrows(DiwanContractsJsonTooDeepException.class, refused::toMap);
    }

    private static Object nestedLists(int levels) {
        Object value = "leaf";
        for (int i = 0; i < levels; i++) {
            value = Collections.singletonList(value);
        }
        return value;
    }

    @Test
    void scriptEndTagIsWrittenRaw() {
        assertEquals("{\"name\":\"</script>\"}", person("</script>").toJson());
    }

    @Test
    void prettyModelTextComesFromTheCodecsPrettyWriter() {
        Custom model = new Custom();

        model.toPrettyJson();

        assertEquals(1, model.codec.writtenPretty.size());
        assertTrue(model.codec.written.isEmpty());
    }

    @Test
    void passedEncoderWritesTheModelMap() {
        RecordingCodec codec = new RecordingCodec();

        person("Ann").toJson(codec);

        assertEquals(Collections.singletonList(Map.of("name", "Ann")), codec.written);
    }

    @Test
    void storedModelIsASnapshot() {
        Person holder = stored();
        Person inner = person("Bob");
        holder.setAttribute("meta", inner);
        assertInstanceOf(Map.class, holder.getAttribute("meta"));
        assertTrue(holder.save());

        inner.setAttribute("name", "Eve");

        assertFalse(holder.isDirty());
        assertEquals("{\"name\":\"Bob\"}", holder.getAttributes().get("meta"));
    }

    @Test
    void storedMapHoldingAModelIsASnapshot() {
        Person holder = stored();
        Person inner = person("Bob");
        holder.setAttribute("meta", Map.of("list", Collections.singletonList(inner)));
        assertTrue(holder.save());

        inner.setAttribute("name", "Eve");

        assertFalse(holder.isDirty());
        assertEquals("{\"list\":[{\"name\":\"Bob\"}]}", holder.getAttributes().get("meta"));
    }

    @Test
    void storedModelListIsASnapshot() {
        Person holder = stored();
        ModelCollection<Person> people = Person.QUERY.on(fake.db)
                .hydrate(Collections.singletonList(row("name", "Bob")));
        holder.setAttribute("meta", people);

        people.get(0).setAttribute("name", "Eve");

        assertEquals("[{\"name\":\"Bob\"}]", holder.getAttributes().get("meta"));
    }

    @Test
    void storedModelLeadingBackToItsHolderCanBeReadAndSaved() {
        Person holder = stored();
        Person inner = person("Bob");
        inner.setRelation("owner", holder);

        holder.setAttribute("meta", inner);

        assertTrue(holder.isDirty());
        assertInstanceOf(Map.class, holder.toMap().get("meta"));
        assertTrue(holder.toJson().contains("\"Bob\""));
        assertTrue(holder.save());
        assertFalse(holder.isDirty());
    }

    @Test
    void storedPlainMapEditedInPlaceIsSaved() {
        Person holder = stored();
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("a", 1L);
        holder.setAttribute("meta", meta);
        assertTrue(holder.save());

        meta.put("a", 2L);

        assertTrue(holder.isDirty());
        assertEquals("{\"a\":2}", holder.getAttributes().get("meta"));
    }

    @Test
    void modelPutIntoAStoredMapLaterIsASnapshotFromTheNextSave() {
        Person holder = stored();
        Person inner = person("Bob");
        Map<String, Object> meta = new LinkedHashMap<>();
        holder.setAttribute("meta", meta);
        meta.put("who", inner);
        assertTrue(holder.save());

        inner.setAttribute("name", "Eve");

        assertFalse(holder.isDirty());
        assertEquals("{\"who\":{\"name\":\"Bob\"}}", holder.getAttributes().get("meta"));
    }

    @Test
    void storedModelKeepsItsEncryptedAttributeDecrypted() {
        Safe inner = new Safe();
        inner.setAttribute("code", "open");
        Person holder = new Person();

        holder.setAttribute("meta", inner);

        assertEquals("{\"code\":\"open\"}", holder.getAttributes().get("meta"));
    }

    private static void assertFailsTooDeep(Object value) {
        Person person = new Person();
        person.setRawAttributes(row("loop", value));

        assertInstanceOf(DiwanContractsJsonTooDeepException.class,
                failureOnSmallStack(person::toMap));
        assertInstanceOf(DiwanContractsJsonTooDeepException.class,
                failureOnSmallStack(person::toJson));
    }

    private static Throwable failureOnSmallStack(Runnable work) {
        FutureTask<Void> task = new FutureTask<>(work, null);
        new Thread(null, task, "small-stack", SMALL_STACK_BYTES).start();
        ExecutionException failed = assertThrows(ExecutionException.class, task::get);
        return failed.getCause();
    }

    @Test
    void modelStoredThroughAJsonCastLosesItsHiddenAttributes() {
        Person inner = new Person();
        inner.setRawAttributes(row("name", "Bob", "secret", "x"));
        Person holder = new Person();

        holder.setAttribute("meta", inner);

        assertEquals("{\"name\":\"Bob\"}", holder.getAttributes().get("meta"));
        Person read = new Person();
        read.setRawAttributes(holder.getAttributes());
        assertEquals(Map.of("name", "Bob"), read.getAttribute("meta"));
    }

    @Test
    void jsonableTextIsStoredUnchecked() {
        Jsonable broken = () -> "not json";
        Person holder = new Person();

        holder.setAttribute("meta", broken);

        assertEquals("not json", holder.getAttributes().get("meta"));
        Person read = new Person();
        read.setRawAttributes(holder.getAttributes());
        assertThrows(InvalidCastException.class, () -> read.getAttribute("meta"));
    }

    @Test
    void castWriteFailureNamesKeyAndCast() {
        Person person = new Person();

        InvalidCastException e = assertThrows(InvalidCastException.class,
                () -> person.setAttribute("meta", Map.of("a", Double.NaN)));

        assertEquals(EloquentErrorCode.CAST_FAILED, e.errorCode());
        assertEquals("meta", e.getKey());
        assertEquals("json", e.getCastName());
        assertInstanceOf(DiwanContractsJsonNotFiniteException.class, e.getCause());
    }

    @Test
    void escapedStoredTextReadsEqualAndStaysClean() {
        Person person = new Person();
        person.setRawAttributes(row("meta", "{\"city\":\"caf\\u00e9\"}"), true);

        assertEquals(Map.of("city", "café"), person.getAttribute("meta"));
        person.setAttribute("meta", Map.of("city", "café"));

        assertFalse(person.isDirty());
    }
}
