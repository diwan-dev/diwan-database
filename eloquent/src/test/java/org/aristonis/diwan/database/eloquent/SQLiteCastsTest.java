// --- about start ---
// desc: Tests casts on an in-memory SQLite database: storage round trips, dirty writes, stored
//   JSON text and JSON output.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.aristonis.diwan.database.eloquent.FakeDb.row;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.aristonis.diwan.contracts.support.exception.DiwanContractsJsonInvalidTextException;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.eloquent.SQLiteModelTest.SingleConnection;
import org.aristonis.diwan.database.eloquent.casts.AttributeEncrypter;
import org.aristonis.diwan.database.eloquent.casts.AttributeHasher;
import org.aristonis.diwan.database.eloquent.casts.BinaryIds;
import org.aristonis.diwan.database.eloquent.casts.Cast;
import org.aristonis.diwan.database.eloquent.casts.Casts;
import org.aristonis.diwan.database.eloquent.exception.InvalidCastException;
import org.aristonis.diwan.database.query.QueryFactory;
import org.aristonis.diwan.database.sqlite.SQLiteQuery;
import org.aristonis.diwan.database.sqlite.SQLiteSchema;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Casts against a real in-memory SQLite database: storage round trips, dirty writes and JSON. */
class SQLiteCastsTest {

    private static final Instant NOW = Instant.parse("2026-11-02T10:15:30.123456Z");
    private static final Instant LATER = Instant.parse("2026-11-03T08:00:00Z");
    private static final Instant PAID = Instant.parse("2026-11-01T09:30:00Z");

    /** An order status stored by constant name. */
    enum Status {
        OPEN, PAID
    }

    /** An order with a decimal, a json document, a datetime, an enum, a collection and an object cast. */
    static final class Order extends Model {
        static final ModelQuery<Order> QUERY = ModelQuery.of(Order.class, Order::new);
        static FakeEncrypter encrypter;
        static FakeHasher hasher;

        @Override
        protected AttributeEncrypter attributeEncrypter() {
            return encrypter;
        }

        @Override
        protected AttributeHasher attributeHasher() {
            return hasher;
        }

        @Override
        protected List<String> fillable() {
            return Arrays.asList("total", "meta", "paid_at", "status", "tags", "opts", "secret", "payload",
                    "password", "uid", "ref");
        }

        @Override
        protected Map<String, Cast<?>> casts() {
            Map<String, Cast<?>> casts = new LinkedHashMap<>();
            casts.put("total", Casts.of("decimal:2"));
            casts.put("meta", Casts.json());
            casts.put("paid_at", Casts.datetime());
            casts.put("status", Casts.enumOf(Status.class));
            casts.put("tags", Casts.collection());
            casts.put("opts", Casts.object());
            casts.put("secret", Casts.of("encrypted"));
            casts.put("payload", Casts.of("encrypted:json"));
            casts.put("password", Casts.of("hashed"));
            casts.put("uid", Casts.of("binary:uuid"));
            casts.put("ref", Casts.of("binary:ulid"));
            return casts;
        }
    }

    private java.sql.Connection jdbc;
    private QueryFactory db;
    private ModelQuery<Order> orders;

    @BeforeEach
    void open() throws SQLException {
        Order.encrypter = new FakeEncrypter();
        Order.hasher = new FakeHasher();
        jdbc = DriverManager.getConnection("jdbc:sqlite::memory:");
        Connection connection = Connection.builder().name("sqlite").connectionProvider(new SingleConnection(jdbc))
                .build();
        db = SQLiteQuery.of(connection);
        SQLiteSchema.of(connection).create("orders", t -> {
            t.id();
            t.decimal("total", 8, 2).nullable();
            t.text("meta").nullable();
            t.dateTime("paid_at").nullable();
            t.string("status").nullable();
            t.text("tags").nullable();
            t.text("opts").nullable();
            t.text("secret").nullable();
            t.text("payload").nullable();
            t.text("password").nullable();
            t.binary("uid").nullable();
            t.binary("ref").nullable();
            t.timestamps();
        });
        orders = Order.QUERY.on(db).withClock(ModelClock.fixed(NOW));
    }

    @AfterEach
    void close() throws SQLException {
        jdbc.close();
    }

    private Order createOrder() {
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("tier", "gold");
        meta.put("tags", Arrays.asList(1L, 2L));
        return orders.create(row("total", new BigDecimal("19.5"), "meta", meta, "paid_at", PAID, "status",
                Status.PAID));
    }

    private Order createShapedOrder() {
        return orders.create(row("tags", new ArrayList<>(Arrays.asList(1L, 2L)), "opts",
                new LinkedHashMap<>(Map.of("a", 1L))));
    }

    @SuppressWarnings("unchecked")
    private static List<Object> tagsOf(Order order) {
        return (List<Object>) order.getAttribute("tags");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> optsOf(Order order) {
        return (Map<String, Object>) order.getAttribute("opts");
    }

    @Test
    void castsSurviveASaveAndAReload() {
        Order created = createOrder();

        Order found = orders.findOrFail(created.getKey());

        assertEquals(new BigDecimal("19.50"), found.getAttribute("total"));
        assertEquals(Map.of("tier", "gold", "tags", Arrays.asList(1L, 2L)), found.getAttribute("meta"));
        assertEquals(PAID, found.getAttribute("paid_at"));
        assertEquals(Status.PAID, found.getAttribute("status"));
        assertEquals("PAID", found.getRawOriginal("status"));
        assertTrue(found.isClean());
    }

    @Test
    void decimalFromRealColumn() {
        db.table("orders").insert(row("total", 0.1));

        Order found = orders.findOrFail(1);

        assertEquals(0.1, found.getAttributes().get("total"));
        assertEquals(new BigDecimal("0.10"), found.getAttribute("total"));
        assertEquals("0.10", found.toMap().get("total"));
        found.setAttribute("total", new BigDecimal("0.10"));
        assertTrue(found.isClean());
    }

    @Test
    void saveWritesOnlyDirtyCast() {
        Order created = createOrder();
        Order found = Order.QUERY.on(db).withClock(ModelClock.fixed(LATER)).findOrFail(created.getKey());
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("tier", "silver");
        meta.put("tags", Arrays.asList(1L, 2L));

        found.setAttribute("meta", meta);
        assertEquals(Set.of("meta"), found.getDirty().keySet());
        assertTrue(found.save());

        assertEquals(Set.of("meta", "updated_at"), found.getChanges().keySet());
        Order reloaded = orders.findOrFail(created.getKey());
        assertEquals("silver", ((Map<?, ?>) reloaded.getAttribute("meta")).get("tier"));
        assertEquals(new BigDecimal("19.50"), reloaded.getAttribute("total"));
        assertEquals(LATER, reloaded.getInstant("updated_at"));
        assertEquals(NOW.truncatedTo(java.time.temporal.ChronoUnit.SECONDS), reloaded.getInstant("created_at"));
    }

    @Test
    void rewritingEqualCastValuesWritesNothing() {
        Order created = createOrder();
        Order found = Order.QUERY.on(db).withClock(ModelClock.fixed(LATER)).findOrFail(created.getKey());

        found.setAttribute("total", "19.500");
        found.setAttribute("status", "PAID");
        found.setAttribute("paid_at", PAID);

        assertFalse(found.isDirty());
        assertTrue(found.save());
        assertEquals(NOW.truncatedTo(java.time.temporal.ChronoUnit.SECONDS),
                orders.findOrFail(created.getKey()).getInstant("updated_at"));
    }

    @Test
    void toJsonUsesTheSerializedForms() {
        Order found = orders.findOrFail(createOrder().getKey());

        Map<String, Object> map = found.toMap();
        String json = found.toJson();

        assertEquals("19.50", map.get("total"));
        assertEquals("PAID", map.get("status"));
        assertEquals("2026-11-01T09:30:00.000000Z", map.get("paid_at"));
        assertEquals(Map.of("tier", "gold", "tags", Arrays.asList(1L, 2L)), map.get("meta"));
        assertTrue(json.contains("\"total\":\"19.50\""), json);
        assertTrue(json.contains("\"meta\":{\"tier\":\"gold\",\"tags\":[1,2]}"), json);
        assertTrue(json.contains("\"status\":\"PAID\""), json);
        assertTrue(json.contains("\"paid_at\":\"2026-11-01T09:30:00.000000Z\""), json);
    }

    @Test
    void collectionAndObjectSurviveASaveAndAReload() {
        Order created = createShapedOrder();

        Order found = orders.findOrFail(created.getKey());

        assertEquals(Arrays.asList(1L, 2L), found.getAttribute("tags"));
        assertEquals(Map.of("a", 1L), found.getAttribute("opts"));
        assertEquals("[1,2]", found.getRawOriginal("tags"));
        assertEquals("{\"a\":1}", found.getRawOriginal("opts"));
        assertTrue(found.isClean());
    }

    @Test
    void nullWriteStoresSqlNullAndWhereNullFindsIt() {
        Order created = createShapedOrder();
        Order found = orders.findOrFail(created.getKey());

        found.setAttribute("tags", null);
        found.setAttribute("opts", null);
        assertTrue(found.save());

        Order reloaded = orders.findOrFail(created.getKey());
        assertNull(reloaded.getRawOriginal("tags"));
        assertNull(reloaded.getRawOriginal("opts"));
        assertNull(reloaded.getAttribute("tags"));
        assertEquals(1, orders.query().whereNull("tags").count());
        assertEquals(1, orders.query().whereNull("opts").count());
    }

    @Test
    void mutatingTheReadListAndMapSavesThem() {
        Order created = createShapedOrder();
        Order found = orders.findOrFail(created.getKey());

        tagsOf(found).add(3L);
        optsOf(found).put("b", 2L);
        assertEquals(Set.of("tags", "opts"), found.getDirty().keySet());
        assertTrue(found.save());

        Order reloaded = orders.findOrFail(created.getKey());
        assertEquals(Arrays.asList(1L, 2L, 3L), reloaded.getAttribute("tags"));
        assertEquals(Map.of("a", 1L, "b", 2L), reloaded.getAttribute("opts"));
    }

    @Test
    void rewritingEqualCollectionWritesNothing() {
        Order created = createShapedOrder();
        Order found = Order.QUERY.on(db).withClock(ModelClock.fixed(LATER)).findOrFail(created.getKey());

        found.setAttribute("tags", new ArrayList<>(Arrays.asList(1L, 2L)));
        found.setAttribute("opts", new LinkedHashMap<>(Map.of("a", 1L)));

        assertFalse(found.isDirty());
        assertTrue(found.save());
        assertEquals(NOW.truncatedTo(java.time.temporal.ChronoUnit.SECONDS),
                orders.findOrFail(created.getKey()).getInstant("updated_at"));
    }

    @Test
    void toJsonEmitsListAndMap() {
        Order found = orders.findOrFail(createShapedOrder().getKey());

        String json = found.toJson();

        assertEquals(Arrays.asList(1L, 2L), found.toMap().get("tags"));
        assertEquals(Map.of("a", 1L), found.toMap().get("opts"));
        assertTrue(json.contains("\"tags\":[1,2]"), json);
        assertTrue(json.contains("\"opts\":{\"a\":1}"), json);
    }

    private Order createEncryptedOrder() {
        return orders.create(row("secret", "hush", "payload", new LinkedHashMap<>(Map.of("a", 1L))));
    }

    @Test
    void encryptedValuesStoreCipherTextAndReadPlain() {
        Order created = createEncryptedOrder();

        Map<String, Object> raw = db.table("orders").first().get().toMap();
        Order found = orders.findOrFail(created.getKey());

        assertNotEquals("hush", raw.get("secret"));
        assertFalse(((String) raw.get("secret")).contains("hush"));
        assertNotEquals("{\"a\":1}", raw.get("payload"));
        assertEquals("hush", found.getAttribute("secret"));
        assertEquals(Map.of("a", 1L), found.getAttribute("payload"));
        assertTrue(found.isClean());
    }

    @Test
    void encryptedNullStoresSqlNullAndWhereNullFindsIt() {
        Order created = createEncryptedOrder();
        Order found = orders.findOrFail(created.getKey());
        int encryptsBefore = Order.encrypter.encrypts;

        found.setAttribute("secret", null);
        found.setAttribute("payload", null);
        assertTrue(found.save());

        Order reloaded = orders.findOrFail(created.getKey());
        assertNull(reloaded.getRawOriginal("secret"));
        assertNull(reloaded.getAttribute("secret"));
        assertEquals(1, orders.query().whereNull("secret").count());
        assertEquals(1, orders.query().whereNull("payload").count());
        assertEquals(encryptsBefore, Order.encrypter.encrypts);
    }

    @Test
    void rewritingEqualEncryptedValuesWritesNothing() {
        Order created = createEncryptedOrder();
        Order found = Order.QUERY.on(db).withClock(ModelClock.fixed(LATER)).findOrFail(created.getKey());
        Object storedCipher = found.getRawOriginal("secret");

        found.setAttribute("secret", "hush");
        found.setAttribute("payload", new LinkedHashMap<>(Map.of("a", 1L)));

        assertTrue(found.getDirty().isEmpty());
        assertTrue(found.save());
        assertEquals(storedCipher, orders.findOrFail(created.getKey()).getRawOriginal("secret"));
    }

    @Test
    void mutatingTheReadEncryptedMapSavesIt() {
        Order created = createEncryptedOrder();
        Order found = orders.findOrFail(created.getKey());

        @SuppressWarnings("unchecked")
        Map<String, Object> payload = (Map<String, Object>) found.getAttribute("payload");
        payload.put("b", 2L);
        assertEquals(Set.of("payload"), found.getDirty().keySet());
        assertTrue(found.save());

        Order reloaded = orders.findOrFail(created.getKey());
        assertEquals(Map.of("a", 1L, "b", 2L), reloaded.getAttribute("payload"));
    }

    @Test
    void toJsonHoldsDecryptedValues() {
        Order found = orders.findOrFail(createEncryptedOrder().getKey());

        String json = found.toJson();

        assertEquals("hush", found.toMap().get("secret"));
        assertEquals(Map.of("a", 1L), found.toMap().get("payload"));
        assertTrue(json.contains("\"secret\":\"hush\""), json);
        assertTrue(json.contains("\"payload\":{\"a\":1}"), json);
        assertFalse(json.contains((String) found.getRawOriginal("secret")), json);
    }

    @Test
    void encrypterFailureSurfacesAsInvalidCastException() {
        Order found = orders.findOrFail(createEncryptedOrder().getKey());
        IllegalArgumentException failure = new IllegalArgumentException("bad key");
        Order.encrypter.decryptFailure = failure;

        InvalidCastException e = assertThrows(InvalidCastException.class, () -> found.getAttribute("secret"));

        assertSame(failure, e.getCause());
        assertEquals("secret", e.getKey());
    }

    @Test
    void hashedValuesStoreTheHashAndReadItBack() {
        Order created = orders.create(row("password", "hunter2"));

        Map<String, Object> raw = db.table("orders").first().get().toMap();
        Order found = orders.findOrFail(created.getKey());

        String stored = (String) raw.get("password");
        assertNotEquals("hunter2", stored);
        assertTrue(Order.hasher.verify("hunter2", stored));
        assertEquals(1, Order.hasher.hashCalls);
        assertEquals(stored, found.getAttribute("password"));
        assertTrue(found.isClean());
        assertEquals(1, Order.hasher.hashCalls);
    }

    @Test
    void hashedNullStoresSqlNullAndWhereNullFindsIt() {
        Order created = orders.create(row("password", "hunter2"));
        Order found = orders.findOrFail(created.getKey());
        int hashesBefore = Order.hasher.hashCalls;

        found.setAttribute("password", null);
        assertTrue(found.save());

        Order reloaded = orders.findOrFail(created.getKey());
        assertNull(reloaded.getRawOriginal("password"));
        assertNull(reloaded.getAttribute("password"));
        assertEquals(1, orders.query().whereNull("password").count());
        assertEquals(hashesBefore, Order.hasher.hashCalls);
    }

    @Test
    void settingTheSamePlainAgainIsDirtyAndSaves() {
        Order created = orders.create(row("password", "hunter2"));
        Order found = Order.QUERY.on(db).withClock(ModelClock.fixed(LATER)).findOrFail(created.getKey());
        Object before = found.getRawOriginal("password");

        found.setAttribute("password", "hunter2");

        assertEquals(Set.of("password"), found.getDirty().keySet());
        assertTrue(found.save());
        Object after = orders.findOrFail(created.getKey()).getRawOriginal("password");
        assertNotEquals(before, after);
        assertTrue(Order.hasher.verify("hunter2", (String) after));
    }

    @Test
    void anAlreadyHashedValueIsStoredAsGiven() {
        String hash = Order.hasher.fakeFrom("hunter2", "bcrypt", 10, 64, 3, 2);

        Order created = orders.create(row("password", hash));

        assertEquals(hash, db.table("orders").first().get().get("password"));
        assertEquals(hash, orders.findOrFail(created.getKey()).getAttribute("password"));
        assertEquals(0, Order.hasher.hashCalls);
    }

    @Test
    void aNonStringValueFailsWithInvalidCastException() {
        Order order = new Order();

        InvalidCastException e = assertThrows(InvalidCastException.class,
                () -> order.setAttribute("password", 424242));

        assertEquals("hashed", e.getCastName());
        assertEquals("password", e.getKey());
        assertTrue(e.getMessage().contains("accepts a String"), e.getMessage());
        assertEquals(0, Order.hasher.hashCalls);
    }

    private static final UUID UID = UUID.fromString("550e8400-e29b-41d4-a716-446655440000");
    private static final String REF_UPPER = "01ARZ3NDEKTSV4RRFFQ69G5FAV";
    private static final String REF_LOWER = "01arz3ndektsv4rrffq69g5fav";

    @Test
    void binaryUuidRoundTripsThroughABlobColumn() {
        Order created = orders.create(row("uid", UID));

        Map<String, Object> raw = db.table("orders").first().get().toMap();
        Order found = orders.findOrFail(created.getKey());

        assertTrue(raw.get("uid") instanceof byte[]);
        assertArrayEquals(BinaryIds.uuidBytes(UID), (byte[]) raw.get("uid"));
        assertEquals(UID, found.getAttribute("uid"));
        assertTrue(found.isClean());
    }

    @Test
    void binaryUlidRoundTripsThroughABlobColumn() {
        Order created = orders.create(row("ref", REF_UPPER));

        Map<String, Object> raw = db.table("orders").first().get().toMap();
        Order found = orders.findOrFail(created.getKey());

        assertEquals(16, ((byte[]) raw.get("ref")).length);
        assertEquals(REF_LOWER, found.getAttribute("ref"));
        assertTrue(found.isClean());
    }

    @Test
    void binaryNullStoresSqlNullAndWhereNullFindsIt() {
        Order created = orders.create(row("uid", UID, "ref", REF_UPPER));
        Order found = orders.findOrFail(created.getKey());

        found.setAttribute("uid", null);
        found.setAttribute("ref", null);
        assertTrue(found.save());

        Order reloaded = orders.findOrFail(created.getKey());
        assertNull(reloaded.getRawOriginal("uid"));
        assertNull(reloaded.getAttribute("uid"));
        assertNull(reloaded.getAttribute("ref"));
        assertEquals(1, orders.query().whereNull("uid").count());
        assertEquals(1, orders.query().whereNull("ref").count());
    }

    @Test
    void whereWithBinaryIdsBytesFindsTheRow() {
        orders.create(row("uid", UID, "ref", REF_UPPER));

        assertEquals(1, orders.query().where("uid", BinaryIds.uuidBytes(UID)).count());
        assertEquals(1, orders.query().where("ref", BinaryIds.ulidBytes(REF_UPPER)).count());
        assertEquals(1, orders.query().where("ref", BinaryIds.ulidBytes(REF_LOWER)).count());
        assertEquals(0, orders.query().where("uid", BinaryIds.uuidBytes(new UUID(1L, 2L))).count());
    }

    @Test
    void aUuidWithValidUtf8BytesRoundTrips() {
        UUID utf8 = new UUID(0x61626364656644c3L, 0xa96768696a6b6c6dL);

        Order created = orders.create(row("uid", utf8));

        Order found = orders.findOrFail(created.getKey());
        assertEquals(utf8, found.getAttribute("uid"));
        assertArrayEquals(BinaryIds.uuidBytes(utf8), (byte[]) found.getRawOriginal("uid"));
        assertTrue(found.isClean());
    }

    @Test
    void changingABinaryValueIsDirtyAndUpdatesTheRow() {
        Order created = orders.create(row("uid", UID));
        Order found = orders.findOrFail(created.getKey());
        UUID other = new UUID(1L, 2L);

        found.setAttribute("uid", other);

        assertEquals(Set.of("uid"), found.getDirty().keySet());
        assertTrue(found.save());
        assertEquals(other, orders.findOrFail(created.getKey()).getAttribute("uid"));
    }

    @Test
    void settingAnEqualBinaryValueIsNotDirty() {
        Order created = orders.create(row("uid", UID, "ref", REF_LOWER));
        Order found = orders.findOrFail(created.getKey());

        found.setAttribute("uid", UUID.fromString(UID.toString()));
        found.setAttribute("ref", REF_UPPER);

        assertTrue(found.isClean());
        assertTrue(found.getDirty().isEmpty());
    }

    @Test
    void aStoredValueOfTheWrongLengthFailsOnRead() {
        db.table("orders").insert(row("uid", new byte[] {1, 2, 3}));

        Order found = orders.findOrFail(1);

        InvalidCastException e = assertThrows(InvalidCastException.class, () -> found.getAttribute("uid"));
        assertEquals("binary", e.getCastName());
        assertEquals("uid", e.getKey());
    }

    private static final String SEPARATOR = String.valueOf((char) 0x2028);
    private static final String TEXT = "caf\u00e9 " + SEPARATOR + " \n\001/";
    private static final String STORED_TEXT = "\"caf\u00e9 " + SEPARATOR + " \\n\\u0001/\"";
    private static final String STORED_MAP = "{\"note\":" + STORED_TEXT + "}";
    private static final String OLD_TEXT = "caf\u00e9 " + SEPARATOR;
    private static final String OLD_STORED = "{\"note\":\"caf\\u00e9 \\u2028\"}";
    private static final List<String> MAP_COLUMNS =
            List.of("plain", "arr", "uni", "opts", "sealed");

    /** A document with one column per JSON cast. */
    static final class Doc extends Model {
        static final ModelQuery<Doc> QUERY = ModelQuery.of(Doc.class, Doc::new);
        static FakeEncrypter encrypter;

        @Override
        protected AttributeEncrypter attributeEncrypter() {
            return encrypter;
        }

        @Override
        protected boolean timestamps() {
            return false;
        }

        @Override
        protected List<String> guarded() {
            return List.of();
        }

        @Override
        protected Map<String, Cast<?>> casts() {
            Map<String, Cast<?>> casts = new LinkedHashMap<>();
            casts.put("plain", Casts.json());
            casts.put("arr", Casts.of("array"));
            casts.put("uni", Casts.of("json:unicode"));
            casts.put("tags", Casts.collection());
            casts.put("opts", Casts.object());
            casts.put("sealed", Casts.of("encrypted:json"));
            return casts;
        }
    }

    private ModelQuery<Doc> docs() throws SQLException {
        Doc.encrypter = new FakeEncrypter();
        Connection connection = Connection.builder().name("sqlite")
                .connectionProvider(new SingleConnection(jdbc)).build();
        SQLiteSchema.of(connection).create("docs", t -> {
            t.id();
            t.string("title").nullable();
            t.text("plain").nullable().unique();
            t.text("arr").nullable();
            t.text("uni").nullable();
            t.text("tags").nullable();
            t.text("opts").nullable();
            t.text("sealed").nullable();
        });
        return Doc.QUERY.on(db);
    }

    private void insertOldDoc() throws SQLException {
        String sql = "insert into docs (plain, arr, uni, tags, opts, sealed) "
                + "values (?, ?, ?, ?, ?, ?)";
        try (java.sql.PreparedStatement insert = jdbc.prepareStatement(sql)) {
            insert.setString(1, OLD_STORED);
            insert.setString(2, OLD_STORED);
            insert.setString(3, OLD_STORED);
            insert.setString(4, "[" + OLD_STORED + "]");
            insert.setString(5, OLD_STORED);
            insert.setString(6, Doc.encrypter.encrypt(OLD_STORED));
            insert.executeUpdate();
        }
    }

    private Map<String, Object> storedDoc() {
        return db.table("docs").first().get().toMap();
    }

    @Test
    void jsonCastsStoreNonAsciiTextUnescaped() throws SQLException {
        ModelQuery<Doc> docs = docs();
        Map<String, Object> value = Map.of("note", TEXT);

        Doc created = docs.create(row("plain", value, "arr", value, "uni", value,
                "tags", List.of(TEXT), "opts", value, "sealed", value));

        Map<String, Object> raw = storedDoc();
        assertEquals(STORED_MAP, raw.get("plain"));
        assertEquals(STORED_MAP, raw.get("arr"));
        assertEquals(STORED_MAP, raw.get("uni"));
        assertEquals("[" + STORED_TEXT + "]", raw.get("tags"));
        assertEquals(STORED_MAP, raw.get("opts"));
        assertEquals(STORED_MAP, Doc.encrypter.decrypt((String) raw.get("sealed")));
        Doc found = docs.findOrFail(created.getKey());
        for (String column : MAP_COLUMNS) {
            assertEquals(value, found.getAttribute(column), column);
        }
        assertEquals(List.of(TEXT), found.getAttribute("tags"));
        assertTrue(found.isClean());
    }

    @Test
    void oldEscapedRowReadsEqualAndIsNotRewritten() throws SQLException {
        ModelQuery<Doc> docs = docs();
        insertOldDoc();
        Map<String, Object> before = storedDoc();
        Doc found = docs.findOrFail(1);
        Map<String, Object> value = Map.of("note", OLD_TEXT);

        for (String column : MAP_COLUMNS) {
            assertEquals(value, found.getAttribute(column), column);
            found.setAttribute(column, value);
        }
        assertEquals(List.of(value), found.getAttribute("tags"));
        found.setAttribute("tags", List.of(value));

        assertTrue(found.isClean());
        found.setAttribute("title", "renamed");
        assertTrue(found.save());
        Map<String, Object> after = storedDoc();
        assertEquals("renamed", after.get("title"));
        for (String column : MAP_COLUMNS) {
            assertEquals(before.get(column), after.get(column), column);
        }
        assertEquals(before.get("tags"), after.get("tags"));
    }

    // SQLite compares text byte for byte, so a unique column takes two spellings of one value.
    @Test
    void uniqueTextColumnTakesBothSpellings() throws SQLException {
        ModelQuery<Doc> docs = docs();
        insertOldDoc();

        docs.create(row("plain", Map.of("note", OLD_TEXT)));

        assertEquals(2, docs.query().count());
    }

    @Test
    void jsonCastRefusesALoneSurrogate() throws SQLException {
        ModelQuery<Doc> docs = docs();

        InvalidCastException e = assertThrows(InvalidCastException.class,
                () -> docs.create(row("plain", Map.of("note", "\uD800"))));

        assertInstanceOf(DiwanContractsJsonInvalidTextException.class, e.getCause());
        assertEquals("plain", e.getKey());
        assertEquals(0, docs.query().count());
    }
}
