# 0015. Eloquent models

## Status

Accepted

## Context

Applications read and write rows as maps through the query builder. Callers expect
a model: a class per table with `find`, `save` and `delete`, dirty tracking and mass-assignment
protection. Java has no static calls resolved at runtime
(`User.find(1)`), no `new static` from a parent class, no magic properties and no global container that
holds the connections. The same jar must run on Android API 28, where R8 removes annotations and
reflective constructors unless the app writes keep rules, and where bytecode enhancement needs a
build plugin.

## Decision

1. Models live in their own module, `diwan-database-eloquent`, package
   `org.aristonis.diwan.database.eloquent`. Apps that use only the query builder do not pull it in.
2. Static entry without reflection. Each model declares
   `public static final ModelQuery<User> query = ModelQuery.of(User.class, User::new);`. The
   constructor reference builds every instance; nothing is created by reflection or enhanced at
   build time, so the module works on Android without keep rules or plugins.
3. Configuration by overridable methods, not annotations: `table`, `primaryKey`, `keyType`,
   `incrementing`, `connectionName`, `timestamps`, `createdAtColumn`, `updatedAtColumn`,
   `fillable`, `guarded`, `perPage`, `dateFormat`, `timestampFormat`, `uniqueIdKind`. R8 cannot
   strip a method the code calls.
4. `Model` is not generic. `ModelQuery<T>` and `EloquentBuilder<T>` carry the type, so finders
   return `T`; fluent instance methods return `Model`. A generic `Model<T>` would put a type
   parameter on every user class, and adding one later would break them all.
5. Layers. `Model` stacks configuration, attributes, guards and persistence in package-private
   base classes. `ModelQuery<T>` is the entry, `EloquentBuilder<T>` wraps the query `Builder` and
   turns rows into models, `ModelCollection<T>` is a read-only list with key helpers, and
   `ModelPage`, `SimpleModelPage` and `CursorModelPage` wrap the query pages; the model cursor is
   the query package's `QueryCursor<T>`.
6. Forwarders. `EloquentBuilder` forwards the common `where`, order, limit, paging and select
   methods by name. Everything else is reached through `query(Consumer<Builder>)` or `toBase()`. A
   test lists every public clause of `Builder` and fails when one is neither forwarded nor named
   as omitted.
7. Connections. A model finds its `QueryFactory` (connection, grammar and processor) through
   `ModelQuery.on(QueryFactory)`, through `using(ConnectionResolver)` by its `connectionName`, or
   through a process-wide default resolver installed with `ConnectionResolver.setDefault`, which
   returns a handle that restores the previous default. No connection gives a clear
   `IllegalStateException`. `ModelQuery.on(Connection)` binds the models to a transaction's
   connection and keeps the grammar and processor of the factory they use now.
8. Timestamps. `created_at` and `updated_at`, and the date-time casts, are written as wall-time
   text `yyyy-MM-dd HH:mm:ss` (`dateFormat` can change it), in the model's time zone. The zone
   comes from the model hook `timeZone()`, else the connection's `timezone` option
   (`Connection.getTimeZone()`), else UTC. Zone-less stored values are read in the same zone.
   Serialization stays UTC ISO with `Z`. A model can return `TimestampFormat.INSTANT` to write
   `Instant` values through the query layer, for tables built with instant columns. `getInstant`
   reads both. The clock is injectable and truncated to microseconds. The model query converts
   moments bound in wheres, and in bulk writes (update, increment extras, upsert rows), against model
   date columns into the stored form in the model zone; the query builder stays raw (ADR 0013).
   A value finer than the stored form has its ranges rewritten and its equality refused
   (`DATE_VALUE_NOT_STORABLE`).
9. Dirty rules. A key missing from the original is dirty. `null` equals only `null`. Numbers and
   numeric strings compare by canonical text, so `1`, `1L`, `"1"` and `1.0` are equal and `"1.0"`
   against `1` is dirty, since the comparison is by text. Moments compare as instants whatever
   their stored form; a value that cannot be read as one is compared as is. Byte arrays compare by
   content. Anything else uses `equals`. The check never throws.
10. Mass assignment: `guarded` is `["*"]` and `fillable` is empty, so nothing is
    mass assignable until the model allows it. `fill` drops keys it may not set, and throws
    `MassAssignmentException` when the model is totally guarded or prevents
    silent discards. `forceFill` and `unguarded` bypass the guards.
11. Safe behavior where a naive default would be a trap:
    - `delete()` on a model that is not in the database returns `false` without SQL.
    - `increment` and `decrement` on such a model are refused, since an update with no key
      would change every row.
    - `saveOrFail()` runs in a transaction and throws `IllegalStateException` when a
      non-incrementing model has nothing to insert. `save()` returns `true` with no row
      written.
    - A guarded model's keys are not checked against the table's column listing before filling: it costs a query per model class and the guard lists already decide.
    - The default table name is the snake case of the class name pluralized by a small English rule
      set with a short irregular list, not a full inflector. Anything else overrides
      `table()`.
12. Model events are protected hook methods (`saving`, `creating`, `updating`, `deleting` return
    `boolean`, `false` aborts with no SQL; `saved`, `created`, `updated`, `deleted`, `retrieved`
    return nothing). A dispatcher can be added beside them later without changing their names.

## Consequences

- One line of boilerplate per model (the `query` field) replaces static magic, and the
  same model class runs on JDBC and Android.
- SQL is the query builder's SQL for the same calls; models add no dialect code.
- Models are not thread-safe. Share the `ModelQuery`, not model instances.
- Without casts, a `Boolean` set on a column SQLite stores as `1` stays dirty.
- A `QueryCursor` left open keeps its connection, and so does a `stream()` that is not closed.

## Why Model is not generic

A generic `Model<T extends Model<T>>` would let the fluent setters return the subclass, so
`user.setConnection("archive").setClock(clock)` would produce a `User`. The price is higher than
the gain:

- Every user class writes `extends Model<User>`.
- A shared base class has to carry the parameter too: `AppModel<T extends AppModel<T>>`.
- A model that extends another model gets setters typed to the parent. `Admin extends User` returns
  `User` from `setConnection` unless `User` is generic too, and making `User` generic stops it from
  being used on its own.
- A mixed list needs `Model<?>`, which reads poorly and checks no more.
- Java cannot check that `T` is the class itself. `class Post extends Model<User>` compiles, and
  using a setter's result as the declared type throws `ClassCastException` at runtime.

The current design already returns the subclass where callers need it. Finders and queries return
`T` through `ModelQuery<T>`, so `User.query.find(1)` is a `User` with no cast. Only the fluent
instance methods (`setConnection`, `setClock`, `refresh` and `updateTimestamps`) return `Model`.

A model that needs the narrower type can override one of them covariantly:

```java
@Override
public User setConnection(String name) {
    return (User) super.setConnection(name);
}
```

This escape stays open. A model can add the override today, and Diwan can narrow a return type
later without breaking callers that compile against the wider one. Adding a type parameter later
cannot be done without breaking every model, so not adding one now keeps the future open.

| Library | Fluent setters return | Notes |
|---|---|---|
| Diwan | `Model` | Finders return `T` through `ModelQuery<T>`. Models may override setters covariantly. |
| Generic `Model<T extends Model<T>>` | `T` | Every class writes `extends Model<Self>`, and a wrong `Self` compiles. |
| JavaLite | `<T extends Model> T` | Unchecked: a wrong type fails at runtime. |
| Ebean | `void` | Setters cannot chain. |

## Alternatives rejected

- Reflection (`Class.newInstance`) or bytecode enhancement for `User.find(1)`: breaks under R8
  without keep rules and needs a build plugin.
- Annotations (`@Table`, `@Fillable`): stripped by R8, and a second way to say what a method says.
- A generic `Model<T extends Model<T>>`: noisy in every class and fixed forever once released.
- Forwarding every `Builder` method: a large surface that drifts; the escape hatch plus a drift
  test keeps it honest.
- Storing timestamps as instants by default: does not fit the text columns `timestamps()`
  creates, and breaks reading tables that store timestamps as text.
- A global connection container as the only path: hides state from tests and transactions.

## Amendment: row identity and model lists (2026-12-24)

1. `Model.is` answers whether two objects stand for one row: same key, table and connection name.
   The connection is the one the model uses: the bound factory's, else the one behind its class's
   name, the name it stays on, or the default. Two connections registered under one name count as
   one. Whole number keys compare by value; other key types compare with `equals`, and `byte[]`
   keys never match. A model is always itself, and two models without a key never match. `is` runs
   no statement and builds no connection.
2. `equals` and `hashCode` stay object identity. A model has no key before its insert, so a hash
   made from the key changes while the model sits in a `HashSet`. One constant hash would keep the
   contract but makes a `HashSet` of 10,000 objects take 1.7 s against 0.7 ms. Code that needs
   models by key uses `toMap(User::getKey)`.
3. `ModelCollection` compares rows as `is` does in `contains`, `indexOf`, `lastIndexOf`, `unique`,
   `duplicates`, `diff`, `intersection` and `mode`. `unique` keeps the first copy and the order,
   and never drops a model without a key. `contains`, `indexOf` and `lastIndexOf` also take a key,
   matched as `find` does; `diff` and `intersection` read their argument as models.
4. Filtering, ordering and splitting a model collection gives a model collection, so these rules
   hold on the result. A result that holds `null` is a plain list, and `map`, `flatMap` and `pluck`
   return plain lists that compare with `equals`.

## Amendment: the connection a model stays on (2026-12-24)

This adds to decision 7. A model that gets its connection from a `ConnectionResolver` stays on the
connection it was loaded on or first inserted on: `save`, `delete`, `refresh`, `fresh`, relations,
and children created or saved through a relation use it, whatever the default is by then. Before,
the default was asked on every call, so a model loaded inside `usingConnection` and saved after it
was written to another database. A query keeps the connection it was built on. A new model that is
not saved yet follows the default at the moment of the save, and a replica keeps its source's. A
bound factory (`setConnection`, `on`) wins, and a class with `connectionName()` always uses that
name. A resolver installed later that lacks the kept name fails with `UNKNOWN_CONNECTION` and
writes nowhere else.

### Models made during a transaction

`saveOrFail()` and the link transaction of a many-to-many save lend the model the transaction's
query factory; they do not bind it. A model made or read from one on a loan gets the parent's own
connection and carries the loan beside it:

- While the transaction is open, the model uses it.
- After the commit, the model uses the parent's own connection, and the loan lets go of the
  transaction.
- After a rollback, also one of a transaction the caller opened around it, the model keeps the ended
  factory and refuses every query. It may hold values that were never stored, and an update by the
  id of a row that is gone would change nothing, or another row, without an error. `replicate()`
  gives a new model that can be saved.

Before, such a model was bound to the transaction for good and failed after a commit too. When a
link transaction rolls back, the related models saved in it get back the state they had before the
call, by the same rule as `saveOrFail()`.

## Amendment: a model goes back when a transaction rolls back (2026-12-24)

A write changes the model in memory: the key, `exists()`, the originals. When the transaction around
it rolls back, the row does not keep the write, so the model must not either. Else a later `save()`
updates a row that is gone, or another row that took its id, and returns `true`.

When a transaction level (the transaction or a savepoint) rolls back, each model written in it gets
back what it had before its first write at that level: `exists()`, `wasRecentlyCreated()`,
attributes and key, originals, changes and connection. It covers every write of a model's own row.

1. **At once.** The model is put back before the rolled-back event, before the `afterRollback`
   callbacks and before the next retry, so all of them see what the database holds, and a retried
   callback inserts a model made outside it again.
2. **Per level.** A rolled-back savepoint undoes only its own writes. A released savepoint hands its
   states to the level above, where an older state of the same model wins.
3. **Weakly held.** The connection holds the models weakly. A long transaction that writes many
   models does not keep the ones the application dropped.

Not chosen:

- Refusing later writes on such a model: a retry and a plain second `save()` would fail, and the
  application would have to load or rebuild every model it wrote.
- Keeping values set after the write: the model would mix them with the state from before the write,
  a state it never had. They are dropped instead.

A model that was only read or refreshed, a copy made with `withoutRelations()` and a rollback by an
outside owner of the transaction are not covered. A commit whose outcome is unknown counts as a
rollback, as in `saveOrFail()`, although the row may exist. A model made or read on a loan in a hook
of `saveOrFail()` still refuses the database after a rollback.
