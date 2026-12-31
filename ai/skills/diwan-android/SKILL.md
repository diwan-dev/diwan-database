---
name: diwan-android
description: Run Diwan Database on Android (API 28 and later) over SQLiteDatabase. Use when setting up the Android driver, configuring it with DB_CONNECTION=android, DatabaseConfigFile, DB_LOCK_WAIT or transaction_mode, handling threads and transactions, shrinking with R8, or hitting an API-level limit such as upsert.
---

# Diwan on Android

## Steps

1. Add `diwan-database`, `diwan-database-android`, `diwan-database-sqlite`, and
   `diwan-database-eloquent` if you use models.
2. In your `SQLiteOpenHelper.onConfigure`, call `setForeignKeyConstraintsEnabled(true)` and
   `enableWriteAheadLogging()`.
3. Configure with the shipped `DatabaseConfigFile` and your own `ConfigSource` that holds
   `DB_CONNECTION=android`. The `android` connection has no database path key: the helper decides
   where the database lives.
4. Register `AndroidConnector.of(() -> helper, SQLiteQuery::of, SQLiteSchema::of)` with the
   `DatabaseManager` once. Make the first call off the main thread.
5. Run migrations with `Migrator.of(manager, "android")`, queries with `manager.query()`.
6. Prepare R8: explicit names or a keep rule.

## Example

```java
// MapSource: your own map-backed ConfigSource (diwan-config gives ready ones). It implements get,
// keys and snapshot(prefix); the source that snapshot returns also overrides prefix().
// On Android API 28 use Collections.singletonMap or new HashMap<>(), not List.of or Map.of.
ConfigSource env = new MapSource(Collections.singletonMap("DB_CONNECTION", "android"));
DatabaseConfig config = DatabaseConfig.from(new DatabaseConfigFile(), env);
DatabaseManager manager = DatabaseManager.builder()
        .config(config)
        .connector(AndroidConnector.of(() -> new AppDb(context), SQLiteQuery::of, SQLiteSchema::of))
        .build();
Migrator.of(manager, "android").migrations(migrations).build().run();
QueryFactory db = manager.query();
```

Kotlin:

```kotlin
val env = MapSource(mapOf("DB_CONNECTION" to "android"))
val config = DatabaseConfig.from(DatabaseConfigFile(), env)
val manager = DatabaseManager.builder()
    .config(config)
    .connector(AndroidConnector.of({ AppDb(context) }, SQLiteQuery::of, SQLiteSchema::of))
    .build()
Migrator.of(manager, "android").migrations(migrations).build().run()
val db = manager.query()
```

```
-keepnames class * extends org.aristonis.diwan.database.eloquent.Model
```

## Pitfalls

- A transaction and a cursor belong to the thread that opened them. Keep a whole
  `transaction(...)` callback on one thread: no coroutine context switch, no executor hand-off.
- Diwan does not leave the main thread for you. Run database work on a background thread.
- `upsert` needs SQLite 3.24, which is API 30. On API 28 and 29 it throws
  a coded `DiwanDatabaseException`. Use a read-then-write inside a transaction there.
  Right joins need API 34.
- Without write-ahead logging a long transaction blocks reads from other threads.
- Set `transaction_mode` to `immediate` in your copy of `DatabaseConfigFile` to let other threads read
  during a transaction (with write-ahead logging). `deferred` is refused.
- Android has no read side and does not read `busy_timeout`, `DB_DATABASE`, `DB_URL` or
  `DB_FOREIGN_KEYS`. For lock waits set `DB_LOCK_WAIT`, in whole milliseconds. Every key and its errors:
  https://aristonis.org/open-source/diwan-database/docs/main/configuration
- `cursor()` refills its window by re-running the query. Prefer `chunkById` or `lazyById`.
- R8 only breaks defaults taken from class names. Override `table()` on models, name relation keys,
  and give each migration a fixed `name()`. Use `checksum()`, not bytecode, to detect an edit.
- `decimal` reads as a double. For exact values use a scaled integer column, or text with a fixed scale.
- Foreign keys are off on Android until you enable them.
- For a live screen, register `onTablesChanged` and re-run the query off the main thread. A transaction your code opened on the driver (`beginTransaction()`) fires the event right after the write, not at its commit.
- In Kotlin, copy the helpers from the Kotlin coroutines and Flow page: `observe(tables) { query }` gives a `Flow` that re-runs the query, and `transactionIO { }` keeps a transaction on one IO thread. The table listener only signals; never query inside it.
- For a change log or outbox saved with the data, use `onRowsChanged`, not `onTablesChanged` (see `diwan-change-events`).

Docs: Android and Kotlin coroutines and Flow on https://aristonis.org/open-source/diwan-database/docs/main/home
