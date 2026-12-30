---
name: diwan-models-relations
description: Define Diwan models, relations, casts, scopes, eager loading and JSON output in diwan-database-eloquent. Use when adding a model class, a hasMany or belongsTo relation, fixing an N+1, comparing models with is, unique, contains or diff, saving through a relation on another connection, setting fillable and casts, or writing a model or a model list to JSON with toJson, toPrettyJson or a custom JsonCodec.
---

# Diwan models and relations

## Steps

1. Extend `Model`. Add the one static entry: `public static final ModelQuery<T> query = ModelQuery.of(T.class, T::new);`.
2. List `fillable()`. Nothing is mass assignable until you do.
3. Override `table()` when the plural guess is wrong, and always on Android.
4. For a relation, add a typed method (`hasMany`, `belongsTo`, ...) and register its name in
   `relations()` with `RelationMap`.
5. Bind to a factory before use: `User.query.on(manager.query())`, or `.on(db.on(tx))` in a transaction.
6. Eager load with `with("posts.comments")` instead of reading a relation in a loop.
7. To avoid N+1 reads without `with`, turn on automatic eager loading once at startup with
   `ModelQuery.automaticallyEagerLoadRelationships(true)`, or for one result with
   `withRelationshipAutoloading()` on the `ModelCollection`. `with(...)` stays the explicit way.
8. To write JSON with your own library, implement `JsonCodec` and return it from `jsonCodec()`: the JSON
   casts and the model's own `toJson()` use it. For a list, pass its encoder: `users.toJson(codec.encoder())`.

## Example

```java
public final class Post extends Model {
    public static final ModelQuery<Post> query = ModelQuery.of(Post.class, Post::new);

    @Override protected List<String> fillable() { return List.of("title", "user_id"); }
    @Override protected String table() { return "posts"; }

    @Override protected RelationMap<?> relations() {
        return RelationMap.of(Post.class).add("author", Post::author);
    }
    public BelongsTo<User> author() { return belongsTo(User.class, "user_id"); }
}

ModelQuery<Post> posts = Post.query.on(manager.query());
ModelCollection<Post> list = posts.with("author").get();
```

Kotlin:

```kotlin
class Post : Model() {
    override fun fillable(): List<String> = listOf("title", "user_id")
    override fun table(): String = "posts"

    override fun relations(): RelationMap<*> {
        return RelationMap.of(Post::class.java).add("author", Post::author)
    }
    fun author(): BelongsTo<User> = belongsTo(User::class.java, "user_id")

    companion object {
        val query: ModelQuery<Post> = ModelQuery.of(Post::class.java, ::Post)
    }
}

val posts = Post.query.on(manager.query())
val list = posts.with("author").get()
```

Keep a model package-private behind a repository that returns an immutable record:

```java
final class UnitRow extends Model {
    static final ModelQuery<UnitRow> query = ModelQuery.of(UnitRow.class, UnitRow::new);
    // Tables is the app's own naming helper
    @Override protected String table() { return Tables.name("units"); }
}
public Optional<Unit> find(long id) {
    return UnitRow.query.on(db).find(id)
            .map(r -> new Unit(r.getLong("id"), r.getString("name")));
}
```

Kotlin:

```kotlin
class UnitRow : Model() {
    // Tables is the app's own naming helper
    override fun table(): String = Tables.name("units")

    companion object {
        val query: ModelQuery<UnitRow> = ModelQuery.of(UnitRow::class.java, ::UnitRow)
    }
}

fun find(id: Long): Optional<UnitInfo> {
    return UnitRow.query.on(db).find(id)
        .map { r -> UnitInfo(r.getLong("id"), r.getString("name")) }
}
```

## Same row

- Compare rows with `a.is(b)`, never `equals`: same key, table and connection name. Whole number keys
  compare by value (`1` and `1L`); `1` and `"1"` differ. A model without a key matches only itself.
- `equals` and `hashCode` compare objects. Do not use models as `HashSet` or `HashMap` keys across loads;
  `toSet()`, `stream().distinct()` and `List.equals` also see two loads as two. Key them instead:
  `users.toMap(User::getKey)`.
- On a `ModelCollection`, `unique`, `duplicates`, `diff`, `intersection`, `mode`, `contains`, `indexOf`
  and `lastIndexOf` compare rows as `is` does. `contains`, `indexOf` and `lastIndexOf` also take a key.
  `diff` and `intersection` take models, not keys; for keys use
  `users.reject(u -> ids.contains(u.getKey()))`.
- `filter`, `sortBy`, `take` and the like return model lists; `map`, `flatMap` and `pluck` return plain
  lists that compare with `equals`.

## Connections

- A model loaded or first inserted on a connection stays on it for `save`, `delete`, `refresh`, `fresh`
  and relations, also after `usingConnection` ends or the default changes. A new model follows the
  default at the moment it is saved. `setConnection`, `on(...)` and `connectionName()` win.
- A new child saved through a relation goes to the parent's connection, unless you bound the child or its
  class names one. A related class that names a connection is looked up in the parent's resolver
  (`using`). A parent class with `connectionName()` passes nothing on: name it on the related class
  too. A child saved through a parent you bound to a transaction (`on(tx)`) cannot be saved again after
  the transaction ends; load it again.
- A model made or read in a hook of `saveOrFail()` works afterwards, unless it rolled back: then
  load it again, or `replicate()` it for a new row.
- Name every connection differently: `is` treats two connections with one name as the same.
- `load`, `loadMissing`, `loadMorph`, the aggregates and `fresh` on a list run once per connection, so a
  list may hold models of several databases. A callback given to them runs once per connection.

## Transactions and rollback

- When a transaction or savepoint rolls back, a model written in it goes back at once to its state
  before its first write at that level: `exists()`, id, attributes, unsaved changes and connection.
  Values set later and not saved are dropped.
- So `transaction(callback, attempts)` works with a model made outside the callback. A value computed
  from the model inside the callback, such as `m.setAttribute("total", m.getLong("total") + 10)`, is applied
  again on each try: load the model inside the callback.
- Any exception out of the callback rolls back, also a checked one from Kotlin, and reaches the caller
  unchanged.
- Not put back: a model only read or refreshed, and any model when an outside owner of the transaction
  (Spring, raw JDBC) rolls back.
- A model made or read in a `saveOrFail()` hook still refuses the database after a rollback (see
  Connections).

## Time zone

- Models hand date-times as `Instant`.
- Stored wall time (text, `LocalDateTime`, a timestamp without a zone) is in the model's zone. The zone
  is the first of: the model hook `protected ZoneId timeZone()`, the connection option `timezone`,
  then UTC. Read it with `getTimeZone()`.
- `toMap()` and `toJson()` stay UTC ISO text with `Z`. For display, `instant.atZone(model.getTimeZone())`.
- A moment in `where(...)`, `whereIn`, `whereBetween`, a date where, or a bulk write value on a model date
  column is converted to the stored form in the model's zone. A `String` is sent as written. A value finer
  than the stored form: a range is rewritten, equality throws `DATE_VALUE_NOT_STORABLE`. Nested closures
  and `toBase()` stay raw.
- Changing the zone does not change the rows already stored. Moving them needs a migration.
- In a repeated DST hour, wall time reads as the earlier moment.

```java
@Override protected ZoneId timeZone() { return ZoneId.of("Asia/Dubai"); }

Instant cutoff = Instant.parse("2026-12-01T00:00:00Z");
Visit.query.on(db).where("created_at", ">=", cutoff);  // compared as wall time in Asia/Dubai
```

Kotlin:

```kotlin
override fun timeZone(): ZoneId = ZoneId.of("Asia/Dubai")

val cutoff = Instant.parse("2026-12-01T00:00:00Z")
Visit.query.on(db).where("created_at", ">=", cutoff)  // compared as wall time in Asia/Dubai
```

## JSON output

- `toJson()` returns one compact JSON text. By default a model and a model list use the same strict
  built-in writer, so the text of a model is the same alone and inside a list.
- `toPrettyJson()` on a model is fully indented; on a list each model is one compact line.
- `jsonCodec()` returns the codec of the model's JSON casts, `toJson()` and `toPrettyJson()`. It defaults
  to `JsonCodec.standard()`. A list does not ask the model: `users.toJson()` uses the built-in writer.
- `toJson(encoder)` writes the model or the list with the encoder you pass, for that call only.
- A `JsonCodec` returns its `JsonEncoder` from `encoder()` and reads with `decode`. Both must be safe to
  share across threads.
- The text is not HTML-safe. Escape it before it goes into a page or a script element.

```java
public final class AppJsonEncoder implements JsonEncoder {
    @Override public String encode(Object value) { return yourJson.compact(value); }
    @Override public String encodePretty(Object value) { return yourJson.pretty(value); }
}

public final class AppJsonCodec implements JsonCodec {
    private static final JsonEncoder ENCODER = new AppJsonEncoder();

    @Override public JsonEncoder encoder() { return ENCODER; }
    @Override public Object decode(String text) { return yourJson.read(text); }
}

public final class User extends Model {
    public static final ModelQuery<User> query = ModelQuery.of(User.class, User::new);
    private static final JsonCodec CODEC = new AppJsonCodec();

    @Override protected JsonCodec jsonCodec() { return CODEC; }
}

ModelCollection<User> users = User.query.on(manager.query()).get();
String plain = users.toJson();                        // built-in writer
String pretty = users.toPrettyJson();                 // one compact line per model
String withYours = users.toJson(new AppJsonEncoder()); // the encoder you pass
String one = users.get(0).toJson();                   // the codec from jsonCodec()
```

`yourJson` stands for your JSON library. Check the encoder with `JsonEncoderContract` from
`diwan-contracts-testing`. Do not wrap the built-in encoder: a nested model would get the inner one.

## Pitfalls

- No reflection and no annotations. Accessors, casts and relations are registered by name in
  `accessors()`, `casts()` and `relations()`. A relation not in the map throws
  `RelationNotFoundException` (code `RELATION_NOT_FOUND`).
- Under R8, defaults taken from class names break. Override `table()`, give foreign keys, pivot
  tables and `chaperone` names explicitly, or keep the model names.
- `getAttribute("posts")` never loads a relation. Use `related`, `relatedMany` or `with`.
- `belongsTo` needs its foreign key. A constraint with `limit` or `offset` on an eager load is refused.
- `cursor()` with eager loads is refused. Use `lazy()`.
- Automatic eager loading does not batch a single-model read, `cursor()`, or a relation with its own limit or offset. It works with `preventLazyLoading(true)`: a grouped read loads and never throws. A held model keeps its whole result in memory.
- `loadMissing` loads only the relations not loaded yet, and does not retry one loaded as null.
- `load` and `fresh` on a list of two model classes throw `DiwanDatabaseException` with `MODEL_CLASS_MISMATCH`.
- `preventLazyLoading(true)` refuses a lazy read on a model from a multi-row result; single-row results, new models and eager loads are allowed.
- `fill` drops keys outside `fillable()`. `forceFill` and `Model.unguarded` bypass the guard, so keep
  them away from request data.
- Date cast formats are Java patterns (`yyyy-MM-dd`).
- An `instant` column needs `Casts.instant()`. Instant `created_at`, `updated_at` or `deleted_at` need `timestampFormat()` = `TimestampFormat.INSTANT`, since the framework writes them directly.
- `casts()` and `accessors()` are read once per class and must not use instance state.
- `collection` and `object` casts read a JSON array as a `List` and a JSON object as a `Map`; the other stored shape throws `InvalidCastException` (a coded `DiwanDatabaseException`, not an `IllegalArgumentException`); null stores SQL NULL. For typed elements, a typed map or a DTO, implement `Cast<T>` yourself.
- `encrypted` casts (`encrypted`, `encrypted:array|json|collection|object`) need a text column, a model `attributeEncrypter()` and no `where` on them; Diwan does no cryptography; an encrypter failure is an `InvalidCastException` with the original as cause.
- `hashed` casts need a text column and a model `attributeHasher()`, accept a `String` only, and belong in `hidden()`; Diwan does no hashing, so bring your own bcrypt or argon2 and verify with your own hasher.
- `binary:uuid` (a `UUID`) and `binary:ulid` (a `String`, read lower-case, written in any case) store 16 bytes in a `binary()` column, not `uuid()`; a `where` on them needs `BinaryIds.uuidBytes(uuid)` or `BinaryIds.ulidBytes(text)`; a stored value that is not 16 bytes is an `InvalidCastException`; binary keys are not generated.
- Money: use `Casts.decimal(precision, scale)` (or `decimal:P,S`) with the same numbers as the
  migration's decimal column. It refuses extra decimals; `decimal:N` rounds half up instead.
- On SQLite the strict decimal cast refuses a value with more than 15 significant digits
  (`InvalidCastException` names the column). For longer exact values use a text column with
  `Casts.decimalText(p, s)` (same strict rules, no 15-digit limit). PostgreSQL is unchanged.
- Model `upsert` and `insertOrIgnore` skip events and casts. `upsert` needs SQLite 3.24.
- With a row hook (`onRowsChanged`), a watched pivot table needs a primary key or a not-null unique
  index too, and `saveQuietly` still calls the hook (see `diwan-usage`).
- `query().fillAndInsert(rows)` inserts many rows in one statement with casts and timestamps, but skips the fillable guard and events.
- `toJson()`, `toPrettyJson()` and the codec forms throw a `DiwanContractsJsonEncodingException` case when a value cannot be written (`JSON_UNSUPPORTED_TYPE`, `JSON_NOT_FINITE`, `JSON_KEY_NOT_STRING`, `JSON_TOO_DEEP`, `JSON_INVALID_TEXT`). Catch the base class to handle all five.
- `JsonException` is for reading JSON text only. A write never throws it.
- A value a JSON cast cannot write throws `InvalidCastException` when it is set (`setAttribute`, `fill`, `create`), not on `save()`; the contracts error is its cause, and the message names the column, never a value.
- A model stored through a JSON cast is a copy of its `toMap()`: hidden attributes are left out, `encrypted` ones
  are written decrypted. Hide them, or use an `encrypted:json` cast.
- The JSON casts (`json`, `json:unicode`, `array`, `collection`, `object`) store non-ASCII characters raw; `json:unicode` equals `json`. Rows written by earlier versions may hold escaped text; reads decode both forms.

Docs: Models and Relations on https://aristonis.org/open-source/diwan-database/docs/main/home
