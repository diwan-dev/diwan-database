---
name: diwan-usage
description: Set up Diwan Database in a Java or Android project and run SQL and transactions. Use when adding the dependency, building a Connection, choosing SQLite or PostgreSQL, wrapping work in a transaction, or porting an existing JDBC or SQL layer to Diwan.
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
   The config entry is `DatabaseConfig.from(ConfigSource)`, with `ConfigSource` from
   `org.aristonis.diwan.contracts.config`. Values are read exactly as written (no trim). A bad value
   or form throws the contracts `DiwanContractsConfigException`, not a `DiwanDatabaseException`. A driver or custom
   connector reads its own options with `config.source()` and the full key, built from
   `DatabaseConfig.CONNECTIONS` (`database.connections.<name>.<option>`).
3. Get the factories from the manager: `manager.query()`, `manager.schema()`,
   `Migrator.of(manager, name)`. Never import `SQLiteQuery` or `PostgresQuery` in application code.
   Without a manager, use `SQLiteQuery.of(connection)` and the other grammar entry points.
4. Wrap multi-statement work in `db.transaction(tx -> ...)` and use `tx` for everything inside.

## Example

```java
DatabaseManager manager = DatabaseManager.builder()
        .config(DatabaseConfig.from(source))      // a contracts ConfigSource: driver, host, database per connection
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
    .config(DatabaseConfig.from(source))      // driver, host, database per connection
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

## Pitfalls

- Strict transactions are on. Calling `db` instead of `tx` inside the callback throws
  a coded `DiwanDatabaseException`. Inside a transaction, pass `tx` down; never call the root connection there. For the query factory or schema, call `db.on(tx)` so the work runs on the transaction.
- Bound a lock wait with `db.transaction(cb, TransactionOptions.lockWait(Duration.ofSeconds(2)).withAttempts(3))`
  (outermost transaction only; a nested one throws a coded `DiwanDatabaseException`), or with the connection key
  `lock_wait` (whole milliseconds, such as `5000`; the same as `busy_timeout` on SQLite). A timeout is a
  concurrency `QueryException`, so `attempts` retries it. On PostgreSQL `lock_wait` also bounds
  migration DDL, and PgBouncer transaction pooling may reject it: use `TransactionOptions` there.
- A retried transaction runs the whole callback again, so keep outside effects in `afterCommit`.
- `foreign_keys` is `true` or `false`.
- On SQLite, set `transaction_mode` to `immediate` when transactions read then update the same rows. With the default `deferred`, the second one fails at once with a busy error.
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
- Three more driver codes: `DWN-DAT-0001` (`DATA_EXCEPTION`, a value too long, out of range or of the wrong form), `DWN-ACC-0001` (`READ_ONLY`, a write on a read-only database or transaction) and `DWN-RES-0001` (`INSUFFICIENT_RESOURCES`, disk full, memory or connection limits). For `DATA_EXCEPTION`, `dataReason()` on `DriverException` or `QueryException` names the reason; SQLite gives only `VALUE_TOO_LONG` and `INVALID_VALUE`, so it returns empty for the rest.
- Four more driver codes: `DWN-TXN-0002` (`LOCK_WAIT_TIMEOUT`, a lock that was not free in time: a busy SQLite database or a PostgreSQL lock timeout; a retry works as for `CONCURRENCY_FAILURE`), `DWN-ACC-0002` (`ACCESS_DENIED`, a missing permission; a retry does not help), `DWN-STO-0001` (`IO_ERROR`, the storage failed while reading or writing) and `DWN-STO-0002` (`CORRUPTION`, a damaged database file or index; restore from a backup).
- `error().table()` is an `Optional` naming the table of the failure when the driver can tell. On SQLite it is empty for a foreign key or check failure.

  Kotlin:

  ```kotlin
  val table = e.error().table().orElse("unknown")
  ```
- A table-change event fires after the commit and never on rollback. Inside `transaction()` it is one event with every changed table.
- Raw SQL (`statement`, raw `insert`, `update`, `delete`) and database-side cascades (`on delete cascade`, triggers) are not reported. Only the table the builder names is.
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
