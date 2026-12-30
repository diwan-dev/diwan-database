---
name: diwan-usage
description: Sets up Diwan Database in a Java or Android project, configures it and runs SQL and transactions. Use when adding the dependency, configuring with DatabaseConfig.from, DatabaseConfigFile and env names such as DB_CONNECTION, DB_URL or DB_FOREIGN_KEYS, writing a custom Connector, choosing SQLite or PostgreSQL, wrapping work in a transaction, keeping a change log or outbox with onRowsChanged, refreshing a screen with onTablesChanged, reporting raw SQL with tx.tablesChanged, or porting an existing JDBC or SQL layer to Diwan.
---

# Diwan usage

## Steps

1. Add the core module plus one database module: `org.aristonis:diwan-database` with
   `diwan-database-sqlite-jdbc` for SQLite on the JVM (it brings the SQLite JDBC driver) or
   `diwan-database-pgsql` for PostgreSQL. Add `diwan-database-eloquent` for models. On Android, add
   `diwan-database-android` and `diwan-database-sqlite` instead. PostgreSQL also needs its JDBC
   driver. A plain `DataSource` for PostgreSQL fails on first use without `diwan-database-pgsql`.
   A plain `DataSource` for SQLite on the JVM fails on first use without `diwan-database-sqlite-jdbc`.
2. Build one `DatabaseManager` at start-up, with the connection config and the connectors
   (`SQLiteConnector`, `PostgresConnector`). The `driver` setting picks the database. Diwan picks the
   SQL dialect from the JDBC product name; `dialect(...)` on the builder overrides it, and
   `DriverInfo.dialect()` names the one in use (`sqlite`, `postgresql` or `generic`). For PostgreSQL
   on a plain `DataSource`, `.dialect(PostgresDialect.INSTANCE)` is optional: it skips the lookup.
   The config entry is `DatabaseConfig.from(ConfigFile, ConfigSource)`, or `DatabaseConfig.from(ConfigSource)`
   for an app with one config repository, see Configuration below.
3. Get the factories from the manager: `manager.query()`, `manager.schema()`,
   `Migrator.of(manager, name)`. Never import `SQLiteQuery` or `PostgresQuery` in application code.
   Without a manager, use `SQLiteQuery.of(connection)` and the other grammar entry points.
4. Wrap multi-statement work in `db.transaction(tx -> ...)` and use `tx` for everything inside.

## Configuration

`DatabaseConfigFile` (`org.aristonis.diwan.database.config`) is the one place for every key and
default, under the top key `database`. The app only gives env names, through any
`org.aristonis.diwan.contracts.config.ConfigSource` (its own class, or one from diwan-config):

```java
// MapSource is your own ConfigSource; Diwan Database ships none.
ConfigSource env = new MapSource(Map.of(
        "DB_CONNECTION", "sqlite",
        "DB_DATABASE", "/var/lib/shop/shop.db"));
DatabaseManager manager = DatabaseManager.builder()
        .config(DatabaseConfig.from(new DatabaseConfigFile(), env))
        .connector(new SQLiteConnector(), new PostgresConnector())
        .build();
```

Kotlin: `DatabaseConfig.from(DatabaseConfigFile(), env)`.

An app that uses diwan-config and keeps all its config in one repository passes the repository alone:

```java
MapConfigRepository config = MapConfigRepository.of(env,
        new DatabaseConfigFile());   // and the config files of other packages
DatabaseConfig database = DatabaseConfig.from(config);
```

`from(config)` reads the values under `database`, `config.set(...)` changes made before the call
included, and keeps a fixed copy. Connection checks and errors are the same in both ways. Do not mix
them: `from(new DatabaseConfigFile(), config)` ignores the repository's `database` values, and
`from(env)` fails with `CONFIG_KEY_MISSING` for `database.default`. `DatabaseConfigFile` is the
definition (every key and default); `DatabaseConfig` is the loaded result the manager works with.

The file has three connections, `sqlite`, `pgsql` and `android`. The key in `connections` is the
connection name and `driver` is a setting inside it. `DB_CONNECTION` names a connection
(default `sqlite`).

| Env name | Connections | Default |
|---|---|---|
| `DB_URL` | sqlite, pgsql | not set |
| `DB_DATABASE` | sqlite, pgsql | not set |
| `DB_HOST`, `DB_PORT` | pgsql | `127.0.0.1`, `5432` |
| `DB_USERNAME`, `DB_PASSWORD`, `DB_SSLMODE` | pgsql | not set |
| `DB_FOREIGN_KEYS` | sqlite | `true` |
| `DB_LOCK_WAIT`, `DB_TIMEZONE` | all three | not set |

Every other key (`prefix`, `busy_timeout`, `transaction_mode`, `search_path`, `schema`,
`migration_lock`, `strict_transactions`, `thread_bound_transactions`, `read.*`) has a value or
`null` written in the class.

To change a key or a default, to name connections differently, or to use two connections of one
driver: copy the class into the app's own config package (such as `com.example.app.config`), edit
the copy and pass it to `from`. For example, in the copy,
`sqlite.put("transaction_mode", "immediate");`.

Rules:

- Do not extend `DatabaseConfigFile` and do not merge maps over it. Copy it.
- The `env` of `from(file, env)` holds env names (`DB_HOST`), never `database.connections.*` keys. Those are the
  keys of the map the file builds.
- Keep `foreign_keys` in a copy. Without it SQLite runs with foreign keys off.
- A missing key and a `null` value both mean not set. The package adds no default of its own.
- `from` reads the file once. A later change of the env is not seen.
- Values are used exactly as written, nothing is trimmed. A SQLite path with a trailing space
  names a file with that space, and `":memory: "` is a file, not memory.
- An empty value is a value. `DB_PORT=`, `DB_LOCK_WAIT=`, `DB_FOREIGN_KEYS=` and `DB_TIMEZONE=`
  are refused, `DB_PASSWORD=` is an empty password, and an empty `url` is refused: delete the
  line instead.
- `DB_FOREIGN_KEYS` is `true` or `false` in any letter case. `0`, `1`, `yes` and `on` are refused.
- `DB_URL` needs the matching `DB_CONNECTION`. With the default `sqlite`, a PostgreSQL URL is
  refused, because a SQLite URL must start with `jdbc:sqlite:`.
- A value is checked when the connector reads it, as the connection opens, not at start-up. A
  setting the connector does not read is not checked (a bad `port` on `sqlite`, a bad `host` on
  `pgsql` when `url` is set). Do not expect a start-up error for a connection nobody opens.

A custom `Connector` reads each option with `config.option(name, type)`, which refuses a list or
group, and passes `prefix()`, `strictTransactions()` and `threadBoundTransactions()` on only when
present:

```java
Optional<Integer> poolSize = config.option("pool_size", Integer.class);
ConnectionBuilder builder = Connection.builder().name(config.name()).dataSource(dataSource);
config.prefix().ifPresent(builder::tablePrefix);
config.strictTransactions().ifPresent(builder::strictTransactions);
config.threadBoundTransactions().ifPresent(builder::threadBoundTransactions);
```

`config.key(name)` gives the full key for a message. In the config of `readConfig()`, `option`
and `key` use the `read` group for a setting it sets.

A setting takes one value. A list or a map there is refused with `CONFIG_VALUE_INVALID`; an empty
one means not set. `search_path` is text such as `tenant,public`. A SQLite read side is always
read-only and refuses `open_mode`.

Config errors name the full key, such as `database.connections.pgsql.port`, and never a value:

| Problem | Error | Fix |
|---|---|---|
| `database.default` or `driver` missing, or a connection that is a plain value | contracts `CONFIG_KEY_MISSING` | add the key to your config file |
| wrong form (port `abc`, `foreign_keys` `0`), or a map or list where one value belongs | contracts `CONFIG_VALUE_INVALID` | fix the value |
| out of range, unknown default, no database path, no host, empty url, and other database rules | `DatabaseConfigException`, `INVALID_CONFIG`; `key()` is the full key | fix the value |

The two contracts errors are `DiwanContractsConfigException`, not `DiwanDatabaseException`.

## Example

```java
DatabaseManager manager = DatabaseManager.builder()
        .config(DatabaseConfig.from(new DatabaseConfigFile(), env))   // env: your ConfigSource
        .connector(new SQLiteConnector())
        .build();
Connection db = manager.connection();
QueryFactory query = manager.query();

Object orderId = db.transaction(tx -> {
    Order order = Order.query.on(tx).create(Map.of("total", 1200));      // a model call
    query.on(tx).table("stock").where("sku", "A1").decrement("qty", 1);  // a builder call
    tx.afterCommit(() -> mailer.sendReceipt(order.getKey()));
    return order.getKey();
}, 3);                                    // retries up to 3 times on a deadlock
```

Kotlin:

```kotlin
val manager = DatabaseManager.builder()
    .config(DatabaseConfig.from(DatabaseConfigFile(), env))   // env: your ConfigSource
    .connector(SQLiteConnector())
    .build()
val db = manager.connection()
val query = manager.query()

val orderId = db.transaction({ tx ->
    val order = Order.query.on(tx).create(mapOf("total" to 1200))      // a model call
    query.on(tx).table("stock").where("sku", "A1").decrement("qty", 1)  // a builder call
    tx.afterCommit { mailer.sendReceipt(order.key) }
    order.key
}, 3)                                    // retries up to 3 times on a deadlock
```

Refresh a screen or cache when a table changes:

```java
Registration live = db.events().onTablesChanged(List.of("orders"), change -> reload());
```

Kotlin:

```kotlin
val live = db.events().onTablesChanged(listOf("orders")) { reload() }
```

The handler runs on the committing thread inside the write call: only signal there, and re-run the query elsewhere. For a Kotlin `Flow`, see the Kotlin coroutines and Flow page.

## Row changes

Pick the listener by the job:

- Change log or outbox that must be saved with the data: `onRowsChanged`. The hook runs inside the
  transaction of the write.
- Refresh a screen or cache: `onTablesChanged`, which fires after the commit.

Steps for a change log:

1. Give every watched table a not-null primary key or, without one, a not-null unique index.
2. Register the hook with `onRowsChangedExcept`, naming the log table so it is not watched.
3. Write with the `tx` the hook gets, never the root connection. Do database work only: a retried
   transaction runs the hook again.
4. Handle `isEveryRowKnown()` false (truncate, raw SQL): `keys()` is then empty.

`DatabaseManager.builder()` has the same two methods, for every connection the manager builds.

```java
static String keyText(Map<String, Object> key) {
    StringJoiner text = new StringJoiner("|");
    for (Object value : key.values()) {
        if (value instanceof byte[] bytes) {
            StringBuilder hex = new StringBuilder();
            for (byte b : bytes) {
                hex.append(String.format("%02x", b));
            }
            text.add(hex);
        } else {
            text.add(String.valueOf(value));
        }
    }
    return text.toString();
}

db.events().onRowsChangedExcept(List.of("change_log"), (tx, change) -> {
    List<String> keys = change.isEveryRowKnown()
            ? change.keys().stream().map(key -> keyText(key)).collect(Collectors.toList())
            : List.of("*");
    for (String key : keys) {
        query.on(tx).table("change_log").insert(
                Map.of("table_name", change.table(), "kind", change.kind().name(), "row_key", key));
    }
});
```

Kotlin:

```kotlin
fun keyText(key: Map<String, Any?>): String = key.values.joinToString("|") { value ->
    if (value is ByteArray) value.joinToString("") { "%02x".format(it) } else value.toString()
}

db.events().onRowsChangedExcept(listOf("change_log")) { tx, change ->
    val keys = if (change.isEveryRowKnown) change.keys().map { keyText(it) } else listOf("*")
    for (key in keys) {
        query.on(tx).table("change_log").insert(
            mapOf("table_name" to change.table(), "kind" to change.kind().name, "row_key" to key))
    }
}
```

- Bulk import that needs no log: `db.events().withoutRowChanges(() -> importAll())`. It covers the
  current thread only, not `afterCommit` callbacks or `onTablesChanged` handlers. In Kotlin name the
  type when the block returns a value: `withoutRowChanges<Int> { ... }`.
- Raw SQL is not seen. Report it in the same transaction:

  ```java
  db.transaction(tx -> {
      tx.update("update orders set total = 0 where id = ?", 7);
      tx.tablesChanged("orders", TableChangeKind.UPDATED);
      return null;
  });
  ```

- Do not set a key column in a write to a watched table. Name the `upsert` update columns without
  the key: `upsert(rows, List.of("email"), List.of("name"))`.
- `saveQuietly` does not switch the hook off.

The limits, such as cascades and triggers, and the errors are in the docs: Connections and
transactions, section "Row changes".

## Pitfalls

- Inside a transaction, pass `tx` down; never call the root connection there. With thread binding on
  (the default) a `db` call on the same thread joins a `db.transaction(...)`, and another thread runs
  outside it. Inside a `beginTransaction()` scope or a transaction started on a session connection,
  and with `threadBoundTransactions(false)`, strict transactions refuse `db` calls, reads included,
  with a coded `DiwanDatabaseException`. For the query factory or schema, call `db.on(tx)` so the work runs on the transaction.
- Inside `session(s -> s.transaction(tx -> ...))`, use `tx` for every statement and for `afterCommit`
  and `afterRollback`: on `s` those two throw `CALLBACK_ON_WRONG_CONNECTION`. Nest with
  `tx.transaction(...)`; another `s.transaction(...)` is refused with `TRANSACTION_ALREADY_ACTIVE`.
  Docs: Connections and transactions, https://aristonis.org/open-source/diwan-database/docs/main/home
- Bound a lock wait with `db.transaction(cb, TransactionOptions.lockWait(Duration.ofSeconds(2)).withAttempts(3))`
  (outermost transaction only; a nested one throws a coded `DiwanDatabaseException`), or with the connection key
  `lock_wait` (whole milliseconds, such as `5000`; the same as `busy_timeout` on SQLite). A timeout is a
  concurrency `QueryException`, so `attempts` retries it. On PostgreSQL `lock_wait` also bounds
  migration DDL, and PgBouncer transaction pooling may reject it: use `TransactionOptions` there.
- A retried transaction runs the whole callback again, so keep outside effects in `afterCommit`.
  Load a model inside it when you compute a new value from the model; rolled back models are put back
  (see `diwan-models-relations`).
- Any exception out of the callback rolls back, also a checked one from Kotlin, and reaches the caller
  unchanged.
- On SQLite, set `transaction_mode` to `immediate` in your copy of the config file when transactions read then update the same rows. With the default `deferred`, the second one fails at once with a busy error.
- A failed `COMMIT` is never retried. If the connection drops during `COMMIT`, check the database
  before you undo anything.
- Raw `tx.insert(sql, bindings...)` and `tx.update(...)` are for a statement the builder cannot
  express.
- Values go in as `?` bindings. Never join user input into the SQL string.
- `TransactionScope` from `db.beginTransaction()` rolls back on close unless `commit()` ran.
- Errors are unchecked and the message hides binding values. Do not log bindings with personal data.
- Catch `QueryException` and branch on `e.error().code()`, such as `DWN-CST-0001` for a unique
  violation (`DiwanDatabaseDriverErrorCode.UNIQUE_VIOLATION`, via `dwnCode()`), or on `e.errorCode()`,
  a `DiwanDatabaseErrorCode`, `MigrationErrorCode` (migrations and seeding) or, for a code only one module raises, that module's enum (`EloquentErrorCode`, `TestingErrorCode`, `AndroidErrorCode`, `SqliteErrorCode`, `PostgresErrorCode`). `catch (DiwanException e)` covers every Diwan failure, and
  `errorCode().code()` is its code. Never branch on vendor codes or message text.
- Three more driver codes: `DWN-DAT-0001` (`DATA_EXCEPTION`, a value too long, out of range or of the wrong form), `DWN-ACC-0001` (`READ_ONLY`, a write on a read-only database or transaction) and `DWN-RES-0001` (`INSUFFICIENT_RESOURCES`, disk full or memory). For `DATA_EXCEPTION`, `dataReason()` on `DriverException` or `QueryException` names the reason; SQLite gives only `VALUE_TOO_LONG` and `INVALID_VALUE`, so it returns empty for the rest.
- Four more driver codes: `DWN-TXN-0002` (`LOCK_WAIT_TIMEOUT`, a lock that was not free in time: a busy SQLite database or a PostgreSQL lock timeout; a retry works as for `CONCURRENCY_FAILURE`), `DWN-ACC-0002` (`ACCESS_DENIED`, a missing permission; a retry does not help), `DWN-STO-0001` (`IO_ERROR`, the storage failed while reading or writing) and `DWN-STO-0002` (`CORRUPTION`, a damaged database file or index; restore from a backup).
- `DWN-CNX-0002` (`CONNECTION_UNAVAILABLE`, kind `TRANSIENT`): the server or the pool had no free connection; try again later.
- `error().table()` is an `Optional` naming the table of the failure when the driver can tell. On SQLite it is empty for a foreign key or check failure.

  Kotlin:

  ```kotlin
  val table = e.error().table().orElse("unknown")
  ```
- A table-change event fires after the commit and never on rollback. Inside `transaction()` it is one event with every changed table.
- Raw SQL (`statement`, raw `insert`, `update`, `delete`) is reported only through `tx.tablesChanged(...)`. Database-side cascades (`on delete cascade`, triggers) are not reported.
- A handler that throws raises `ListenerFailedException` after every handler ran. Outside a transaction the write call throws it, and the data stays written.

## Testing

- Add `org.aristonis:diwan-database-testing` (test scope; JUnit 5.10+). Register
  `@RegisterExtension static RefreshDatabase db = RefreshDatabase.rollback(() -> SQLiteQuery.of(conn), SQLiteSchema::of, migrations)`
  (`PostgresQuery`/`PostgresSchema` on PostgreSQL). Test methods may take `DatabaseAssertions`,
  `QueryFactory` and `Connection` parameters.
- Migrations run once per run through `Migrator.fresh()`. The supplier must return the same connection
  instance; the same connection with another migration list in one run throws a coded `DiwanDatabaseException`.
- Use `rollback` by default (fast, parallel-safe). Use `truncate` for real commits, `afterCommit` hooks
  and other threads; it must not run under parallel JUnit and does not empty tables a test creates itself.
- Rollback mode: other threads, executors and `@Timeout(SEPARATE_THREAD)` commit for real; `afterCommit`
  never fires.
- Assertions: `assertHas`, `assertMissing`, `assertCount`, `assertEmpty`, `assertModelExists`,
  `assertModelMissing`, `assertSoftDeleted`, `assertNotSoftDeleted` (models need the eloquent module).
- PostgreSQL drop-all leaves types, sequences and functions.

## Porting an existing JDBC or SQL layer

- Map each table to a model and each column to a schema builder call.
- Keep a database rule (check, collation, partial index) only where the builder has a call for it.
- Move every other rule to application validation.
- Report each gap you find.
- Never copy the old DDL as raw SQL per database.

Docs: Getting started, Connections and transactions, and Kotlin coroutines and Flow on https://aristonis.org/open-source/diwan-database/docs/main/home
