---
name: diwan-usage
description: Sets up Diwan Database in a Java, Kotlin or Android project, configures it and runs SQL and transactions. Use when adding the dependency, configuring with DatabaseConfig.from, DatabaseConfigFile and env names such as DB_CONNECTION, DB_URL or DB_FOREIGN_KEYS, writing a custom Connector, choosing SQLite or PostgreSQL, wrapping work in a transaction, catching QueryException and database error codes, testing with RefreshDatabase, or porting an existing JDBC or SQL layer to Diwan.
---

# Diwan usage

## Steps

1. Add `org.aristonis:diwan-database` (0.8.0) plus one database module: `diwan-database-sqlite-jdbc`
   for SQLite on the JVM (it brings the SQLite JDBC driver), or `diwan-database-pgsql` plus the
   PostgreSQL JDBC driver. Add `diwan-database-eloquent` for models. On Android, add
   `diwan-database-android` and `diwan-database-sqlite` instead. A plain `DataSource` needs the
   database module too, or the first use fails.
2. Build one `DatabaseManager` at start-up, with the config and the connectors (`SQLiteConnector`,
   `PostgresConnector`). The `driver` setting picks the database.
3. Get the factories from the manager: `manager.query()`, `manager.schema()`,
   `Migrator.of(manager, name)`. Never import `SQLiteQuery` or `PostgresQuery` in application code.
   Without a manager, use `SQLiteQuery.of(connection)` and the other grammar entry points.
4. Wrap multi-statement work in `db.transaction(tx -> ...)` and use `tx` for everything inside.

## Configuration

`DatabaseConfigFile` (`org.aristonis.diwan.database.config`) holds every key and default. The app
gives the values of env names through its own `org.aristonis.diwan.contracts.config.ConfigSource`,
or one from diwan-config:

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

- To change a key or a default, copy `DatabaseConfigFile` into the app's config package, edit the
  copy and pass it to `from`. Copy the class, never extend it.
- `env` holds env names (`DB_HOST`), never `database.connections.*` keys.
- Keep `foreign_keys` in a copy. Without it SQLite runs with foreign keys off.

The env names, both ways of passing config, custom connectors and config errors are on the
configuration page: https://aristonis.org/open-source/diwan-database/docs/main/configuration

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

## Errors

Errors are unchecked. `catch (DiwanException e)` covers every Diwan failure. For a driver failure
catch `QueryException` and branch on `e.error().code()` or `e.errorCode()`, never on message text or
vendor codes. All codes, when they happen and what to do: https://aristonis.org/open-source/diwan-database/docs/main/error-codes

## Pitfalls

- Inside a transaction, pass `tx` down and never call the root connection. For the query factory or
  schema, call `db.on(tx)`. With `session(s -> s.transaction(tx -> ...))`, use `tx`, not `s`.
- A retried transaction runs the whole callback again: keep outside effects in `afterCommit`, and load
  a model inside the callback when you compute a new value from it.
- On SQLite, set `transaction_mode` to `immediate` in your copy of the config file when transactions
  read then update the same rows.
- A failed `COMMIT` is never retried. If the connection drops during it, check the database before you
  undo anything.
- Raw `tx.insert(sql, bindings...)` and `tx.update(...)` are for a statement the builder cannot
  express. Values go in as `?` bindings. Never join user input into the SQL string.
- Pass exactly one value per `?`, and give two result columns with one name distinct aliases. Both
  mistakes are refused.
- Take the `database` and `url` settings only from trusted configuration, never from a request.
- Do not log bindings with personal data.
- To react to data changes or keep a change log, see `diwan-change-events`.

Lock waits, sessions, strict transactions and retries: https://aristonis.org/open-source/diwan-database/docs/main/connections-and-transactions

## Testing

Add `org.aristonis:diwan-database-testing` (test scope) and register `RefreshDatabase` with
`@RegisterExtension`. Use `RefreshDatabase.rollback(...)` by default, and `truncate` when the test
needs real commits. Setup and assertions: https://aristonis.org/open-source/diwan-database/docs/main/testing

## Porting an existing JDBC or SQL layer

- Map each table to a model and each column to a schema builder call.
- Keep a database rule (check, collation, partial index) only where the builder has a call for it.
  Move every other rule to application validation, and report each gap.
- Never copy the old DDL as raw SQL per database.
