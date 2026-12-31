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

## Behavior to respect

**Same row.** Compare rows with `a.is(b)`, never `equals`, which compares objects. Do not use models
as `HashSet` or `HashMap` keys across loads; key them with `users.toMap(User::getKey)`.
https://aristonis.org/open-source/diwan-database/docs/main/models

**Connections.** A model stays on the connection it was loaded from or first inserted into, and a
child saved through a relation goes to the parent's connection. Name every connection differently.
https://aristonis.org/open-source/diwan-database/docs/main/connections-and-transactions

**Rollback.** A rolled-back transaction or savepoint puts the models written in it back to their
state before it. Load a model inside the callback when you compute a new value from it.
https://aristonis.org/open-source/diwan-database/docs/main/models

**Time zone.** Models hand date-times as `Instant`. The zone of stored wall time is
`protected ZoneId timeZone()`, then the connection option `timezone`, then UTC. `toMap()` and
`toJson()` stay UTC. Changing the zone does not move stored rows.
https://aristonis.org/open-source/diwan-database/docs/main/models

**JSON.** Write with `toJson()` or `toPrettyJson()`; the text is not HTML-safe, so escape it in a page.
For your own library implement `JsonCodec` and return it from `jsonCodec()`. A list ignores it: pass
`users.toJson(codec.encoder())`. https://aristonis.org/open-source/diwan-database/docs/main/models

## Casts

- Date formats are Java patterns (`yyyy-MM-dd`).
- For an `instant` column use `Casts.instant()`. Instant `created_at`, `updated_at` or `deleted_at`
  need `timestampFormat()` = `TimestampFormat.INSTANT`.
- For typed elements, a typed map or a DTO, implement `Cast<T>`.
- For money use `Casts.decimal(precision, scale)`, with the numbers of the migration's column. On
  SQLite, above 15 significant digits, use `Casts.decimalText(p, s)` on a text column.
- For `encrypted` or `hashed` use a text column, supply `attributeEncrypter()` or `attributeHasher()`
  (Diwan does no cryptography), and put `hashed` columns in `hidden()`.
- For `binary:uuid` or `binary:ulid` use a `binary()` column, and `BinaryIds.uuidBytes(uuid)` or
  `BinaryIds.ulidBytes(text)` in a `where`.
- `casts()` and `accessors()` are read once per class and must not use instance state.

## Pitfalls

- No reflection and no annotations. Register accessors, casts and relations by name. A relation not in
  the map throws `RelationNotFoundException` (`RELATION_NOT_FOUND`).
- Under R8, override `table()` and name foreign keys, pivot tables and `chaperone` names, or keep the
  model names.
- `getAttribute("posts")` never loads a relation. Use `related`, `relatedMany` or `with`.
- An eager load refuses a `limit` or `offset` constraint, and `cursor()` refuses eager loads: use
  `lazy()`.
- `fill` drops keys outside `fillable()`. Keep `forceFill` and `Model.unguarded` away from request
  data.
- Guard with `fillable()`, not with a `guarded()` list: a list lets every key it does not name through.
- In a model `where` on a date column, pass a `java.time` value, not a number.
- Under automatic eager loading or `with`, a relation condition must not read the parent's own
  attributes: they are null there.
- Model `upsert` and `insertOrIgnore` skip events and casts. `query().fillAndInsert(rows)` applies
  casts but skips events and the fillable guard: never pass it request data.
- A model stored through a JSON cast is a copy of its `toMap()`: hidden attributes are left out,
  `encrypted` ones are written decrypted.
- With a row hook, a watched pivot table needs a key too (see `diwan-change-events`).

Relations: https://aristonis.org/open-source/diwan-database/docs/main/relations. Error codes: https://aristonis.org/open-source/diwan-database/docs/main/error-codes
