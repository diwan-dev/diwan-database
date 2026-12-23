---
name: diwan-android
description: Run Diwan Database on Android (API 28 and later) over SQLiteDatabase. Use when setting up the Android driver, handling threads and transactions, shrinking with R8, or hitting an API-level limit such as upsert.
---

# Diwan on Android

## Steps

1. Add `diwan-database`, `diwan-database-android`, `diwan-database-sqlite`, and
   `diwan-database-eloquent` if you use models.
2. In your `SQLiteOpenHelper.onConfigure`, call `setForeignKeyConstraintsEnabled(true)` and
   `enableWriteAheadLogging()`.
3. Register `AndroidConnector.of(() -> helper, SQLiteQuery::of, SQLiteSchema::of)` with the
   `DatabaseManager` once. Make the first call off the main thread.
4. Run migrations with `Migrator.of(manager, "app")`, queries with `manager.query()`.
5. Prepare R8: explicit names or a keep rule.

## Example

```java
// MapSource: your own map-backed ConfigSource (diwan-config gives ready ones). It implements get,
// keys and snapshot(prefix); the source that snapshot returns also overrides prefix().
// On Android API 28 use Collections.emptyList() and new HashMap<>(), not List.of or Map.of.
Map<String, String> entries = new HashMap<>();
entries.put("database.default", "app");
entries.put("database.connections.app.driver", "android");
DatabaseConfig config = DatabaseConfig.from(new MapSource(entries));
DatabaseManager manager = DatabaseManager.builder()
        .config(config)
        .connector(AndroidConnector.of(() -> new AppDb(context), SQLiteQuery::of, SQLiteSchema::of))
        .build();
Migrator.of(manager, "app").migrations(migrations).build().run();
QueryFactory db = manager.query();
```

Kotlin:

```kotlin
val config = DatabaseConfig.from(MapSource(mapOf(
    "database.default" to "app",
    "database.connections.app.driver" to "android")))
val manager = DatabaseManager.builder()
    .config(config)
    .connector(AndroidConnector.of({ AppDb(context) }, SQLiteQuery::of, SQLiteSchema::of))
    .build()
Migrator.of(manager, "app").migrations(migrations).build().run()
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
- `transaction_mode` on Android: unset or `exclusive` uses `beginTransaction()`, `immediate` uses `beginTransactionNonExclusive()`, and `deferred` is refused at connect time. The name matches in any ASCII letter case, with no spaces around it.
- `lock_wait` (and `busy_timeout`) is whole milliseconds, such as `5000`.
- `cursor()` refills its window by re-running the query. Prefer `chunkById` or `lazyById`.
- R8 only breaks defaults taken from class names. Override `table()` on models, name relation keys,
  and give each migration a fixed `name()`. Use `checksum()`, not bytecode, to detect an edit.
- `decimal` reads as a double. For exact values use a scaled integer column, or text with a fixed scale.
- Foreign keys are off on Android until you enable them.
- For a live screen, register `onTablesChanged` and re-run the query off the main thread. A transaction your code opened on the driver (`beginTransaction()`) fires the event right after the write, not at its commit.
- In Kotlin, copy the helpers from the Kotlin coroutines and Flow page: `observe(tables) { query }` gives a `Flow` that re-runs the query, and `transactionIO { }` keeps a transaction on one IO thread. The table listener only signals; never query inside it.

Docs: Android and Kotlin coroutines and Flow on https://aristonis.org/open-source/diwan-database/docs/main/home
