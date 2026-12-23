# Database manager and configuration

`DatabaseManager` builds named connections from configuration the first time they are used. It
hands out the `Connection`, the `QueryFactory`, the `Schema` and a `Migrator.Builder` for each
name, and runs seeders (see [seeders](seeders.md)). Configuration is read through the contracts
`ConfigSource`, so one code path serves a server, a desktop app, a test and Android.

## Start here

The package has one entry for configuration: `DatabaseConfig.from(ConfigSource)`, where
`ConfigSource` is `org.aristonis.diwan.contracts.config.ConfigSource`. The package ships no source,
reads no file and no environment variable, replaces no `${VAR}` and has no config builder. Ready
sources belong to the diwan-config package; you can also write your own source, which only has to
follow the `ConfigSource` rules.

The keys a source holds:

```properties
database.default=main
database.connections.main.driver=pgsql
database.connections.main.host=db.internal
database.connections.main.database=shop
database.connections.main.username=shop
database.connections.main.password=...
database.connections.main.sslmode=require
database.connections.cache.driver=sqlite
database.connections.cache.database=/var/lib/shop/cache.db
```

```java
ConfigSource source = ...;   // from diwan-config, or your own

DatabaseManager db = DatabaseManager.builder()
        .config(DatabaseConfig.from(source))
        .connector(new PostgresConnector(), new SQLiteConnector())
        .build();

QueryFactory shop = db.query();              // the default connection, built now
Schema cache = db.schema("cache");           // built on first use
```

In a test, give the same keys from a map-backed source and an in-memory database:

```java
ConfigSource source = ...;   // holds database.default=test,
                             // database.connections.test.driver=sqlite,
                             // database.connections.test.database=:memory:

try (DatabaseManager db = DatabaseManager.builder()
        .config(DatabaseConfig.from(source)).connector(new SQLiteConnector()).build()) {
    // db.query(), db.schema(), Migrator.of(db, "test") ...
}
```

On Android there is no file and no JDBC. The source holds `database.default=app` and
`database.connections.app.driver=android`; register the Android connector, which takes the query
and schema grammars explicitly:

```java
DatabaseManager db = DatabaseManager.builder()
        .config(DatabaseConfig.from(source))
        .connector(AndroidConnector.of(() -> helper, SQLiteQuery::of, SQLiteSchema::of))
        .build();
```

`helper` is your `SQLiteOpenHelper`. It decides where the database lives, so `url`, `host` and
`database` are ignored. The first connection should be built off the main thread.

## Reading the source

`from(source)` reads `keys("database.connections")`, then the keys of each connection, then each
value. Each key is read with one contracts getter exactly as written: nothing is trimmed, no
case is changed and no extra form is accepted. A missing key and a key stored as null both mean
"not set", so the default applies. An empty string is a value and goes to the getter as written.
Connection and option names contain no dot, because a key is walked one segment at a time.

The source must not change while `from` runs, because `keys` and `get` are separate reads. Its
`toString` should list key names only; the configuration keeps the same rule: `ConnectionConfig`
shows option names only, never values.

## Keys

All keys start with `database.`. `database.default` names the default connection; it is required
and must be configured. A connection is `database.connections.<name>.<key>`.

| Key | Getter | Accepted values | Unit | Default |
|---|---|---|---|---|
| `driver` | `getString` | a registered driver name (`sqlite`, `pgsql`, `android`), not blank | none | required |
| `url` | `getString` | a complete JDBC URL, used instead of `host`, `port` and `database` | none | none |
| `host`, `database`, `username`, `password`, `prefix` | `getString` | any text, kept as written (`database` is a file path or `:memory:` for `sqlite`) | none | none; `prefix` is empty |
| `port` | `getInt` | a whole number, 1 to 65535, no plus sign, no space | none | the driver's own (`pgsql` uses 5432) |
| `strict_transactions` | `getBoolean` | `true` or `false`, any ASCII case | none | `true` |
| `thread_bound_transactions` | `getBoolean` | `true` or `false`, any ASCII case | none | `true` |
| `foreign_keys` (`sqlite`) | `getBoolean` | `true` or `false`, any ASCII case | none | on; also added to a `url` unless it sets it |
| `transaction_mode` (`sqlite`) | `getEnum` | `deferred`, `immediate`, `exclusive`, any ASCII case | none | the driver's own |
| `lock_wait` | `getLong` | a whole number above 0 and at most 2147483647 | milliseconds (`5000` is five seconds) | none |
| `busy_timeout` (`sqlite`) | `getLong` | a whole number, 0 or more | milliseconds | 30000 |
| `timezone` | `getString`, then a zone check | a zone id, a short id or a whole-minute offset, as written | none | none |
| `sslmode` (`pgsql`) | `getString` | any text; added to the URL as `sslmode` | none | none |
| `search_path` or `schema` (`pgsql`) | `getString` | any text; added to the URL as `currentSchema` | none | none |
| any other name | `getString` | any text, kept as a string option and given to the connector | none | none |

`strict_transactions` matters when `thread_bound_transactions` is `false`. With
`thread_bound_transactions` `true`, a root transaction binds its thread, so root calls from that
thread join it.

Read-side keys sit under `database.connections.<name>.read.`: `host`, `port`, `database`,
`username`, `password` and `url` only. Strings use `getString`, and `port` uses `getInt` with the
same range.

### Errors

A value of the wrong form is refused by the contracts getter with the contracts
`DiwanContractsConfigException` (code `CONFIG_VALUE_INVALID`). It names the full key, never the
value. It passes through `from` and the connect call as thrown: it is not caught, not wrapped, and
it is not a `DiwanDatabaseException`. This covers a `port` that is not a whole number, a boolean
that is not `true` or `false`, a `transaction_mode` outside the enum, a `lock_wait` or
`busy_timeout` that is not a whole number, and a typed key stored as an empty string.

Rules that the contracts do not know stay `DatabaseConfigException` (a `DiwanDatabaseException`,
code `INVALID_CONFIG`). It names the connection and the key, never the value, so a mistyped secret
stays out of logs:

- `database.default` is missing, or names a connection that is not configured.
- a connection has no `driver`.
- `port` is outside 1 to 65535 (also on the read side).
- `lock_wait` is not above 0, or is above 2147483647.
- `busy_timeout` is negative.
- `lock_wait` and `busy_timeout` are both set and differ.
- `timezone` fails the zone check; a value with a space around it fails.
- the `read` group has its own value, or holds a key that is not one of the six.
- `transaction_mode=deferred` on Android, which does not support it.

### Driver options

A connector reads its options from the source, not from a copy: `ConnectionConfig.source()` holds
the source, and the connector reads the full key, built from `DatabaseConfig.CONNECTIONS`, the
connection name and the option name, for example
`config.source().getString(DatabaseConfig.CONNECTIONS + "." + config.name() + ".sslmode")`.
Options are therefore read and checked when the connection is built, not when `from` runs: a bad
`foreign_keys` or `busy_timeout` fails at connect. The source must not change between `from` and
the connect call. `ConnectionConfig.toString` lists option names only.

## Using connections

| You want | Call |
|---|---|
| the default connection, or a named one | `connection()`, `connection(name)` |
| a query factory | `query()`, `query(name)` |
| a schema builder | `schema()`, `schema(name)` |
| a migrator already tied to that connection's schema | `Migrator.of(manager, name)`, which returns a `Migrator.Builder` |
| the default name | `getDefaultConnection()`, `setDefaultConnection(name)` |
| names built so far | `getConnections()` |
| whether a name is configured, built or not | `hasConnection(name)` |
| run a block against another connection | `usingConnection(name, work)` |
| seed the database | `Seeding.run(manager, supplier)`, `Seeding.run(manager, supplier, options)` |

An unknown connection name, or a driver with no registered connector, throws
`IllegalArgumentException` that lists the known names.

### Connection lifecycle

- A connection is built lazily, on its first use, and once per name, even when several threads ask
  at the same moment. A slow connect for one name does not block another name.
- `purge(name)` and `disconnect(name)` drop the built connection and close what it owns, including a
  data source that is `AutoCloseable`. The configuration stays. The next call builds a new one.
- `reconnect(name)` purges, then builds and returns a new `Connection`.
- `close()` retires every connection. It is idempotent. Afterwards every call throws
  `IllegalStateException`. Use the manager in try-with-resources in a test.
- A session that is running when its connection is purged, disconnected or closed can fail with the
  driver's own error. Do not purge a connection that is busy.
- An in-memory SQLite database lives until the connection is purged or the manager is closed.
  `:memory:` and the user urls `jdbc:sqlite::memory:`, `jdbc:sqlite:file::memory:`, `jdbc:sqlite:`
  and any url with `mode=memory` use one real connection, lent to one session at a time. A second
  session waits up to the `busy_timeout` option (milliseconds, default 30000), then fails with
  `In-memory SQLite database [name] is busy: one session at a time`. A second session on the same
  thread while one is open waits the full timeout and fails. A seeder that calls `manager.query()`
  inside its own transaction does this; use the `SeedContext` `query()` and `schema()` instead.
- `hasConnection(name)` is true for every configured name, built or not. The manager-backed
  `ConnectionResolver.hasConnection` uses it.

### usingConnection

```java
db.usingConnection("cache", () -> {
    db.query().table("entries").insert(row);       // goes to "cache"
});
```

The override applies to the calling thread only, nests, and ends when the block returns or throws.
It does not cross threads: work you hand to an executor inside the block sees the manager's normal
default. Pass the connection name to that work instead.

### No pooling

A connection built from configuration uses `DriverManager`, so each checkout opens a new JDBC
connection. That suits a test, a desktop app and a small tool. A server should give the manager a
pooled `DataSource` for the name. This matters on an application server too: `DriverManager` may
not see a driver loaded by a webapp class loader, and it keeps drivers registered across
redeploys.



```java
DatabaseManager db = DatabaseManager.builder()
        .config(config)
        .connector(new PostgresConnector())
        .dataSource("main", () -> pooledDataSource)    // any pool; closed on purge or close
        .build();
```

The supplier runs when the connection is first built. A data source that implements
`AutoCloseable` is closed with the connection. A name that is not configured is refused when the
manager is built.

## Manager listeners and connection established

```java
DatabaseManager db = DatabaseManager.builder()
        .config(config)
        .connector(new PostgresConnector())
        .listener(new SlowQueryLogger())             // every connection, now and after a rebuild
        .managerListener(new ManagerListener() {
            @Override
            public void connectionEstablished(ConnectionEstablished event) {
                log.info("connected " + event.connectionName() + " via " + event.driver());
            }
        })
        .build();
```

| Builder method | Takes | Effect |
|---|---|---|
| `listener(l)` | a `ConnectionListener` | attached to the events of every connection the manager builds |
| `managerListener(l)` | a `ManagerListener` | told after each connection is built |

Both can be repeated and run in registration order. A null listener is refused with
`NullPointerException`.

### connectionEstablished

- **Timing.** The connection is built, the manager's connection listeners are attached, and then
  `connectionEstablished` fires, all before any caller can see the connection. The event gives the
  connection name, the driver name and the new `Connection`, which the listener may use.
- **Again after a rebuild.** It fires each time a connection is built, so also after `purge`,
  `disconnect` and `reconnect`. Connection listeners attach again too, so a purge never loses them.
- **Failure.** A listener that throws fails the build. The new connection is closed, the failure
  reaches the caller that asked for the connection, and the name stays usable: the next call builds
  again and fires the listeners again. A close that fails too is added as suppressed.
- **Re-entry.** A listener that asks the manager for the connection being built, on the building
  thread, gets `IllegalStateException` naming the connection. Use the connection in the event
  instead. Asking for another name works, but a listener should not call the manager at all: two
  connections whose listeners ask for each other on different threads can deadlock.
- **Cost.** The listener runs while the connection is being built, so keep it short. Threads that
  ask for the same name wait for it; other names are not blocked.

### Migration listeners

The manager keeps no migration listeners. `Migrator.of(manager, name)` returns a builder with the connection and its lock set up; add a listener with `listener(...)`. See [Migration events](../migrator/README.md#migration-events).

## Passwords

The password is passed to the JDBC driver as a property, never as part of the URL.
`ConnectionConfig` prints `***` for it and lists option names without their values.

`ConnectionConfig.mask` masks any text before you log it. It hides the value of every parameter
whose name ends in `password`, `passwd`, `pwd`, `secret` or `token`, and the password in
`scheme://user:password@host`. `ConnectionConfig.toString` and `DriverManagerDataSource.toString`
show URLs through it.

- A URL on its own (a text that starts with `jdbc:` or `scheme://`) hides more when in doubt. A
  parameter value runs to the next `&` or `;`, and a password may hold any character, so a port or
  a host part can disappear.
- In a text around a URL, a value also ends at white space and a password holds none, so the
  words around the URL stay readable.

An error from `DriverManager` is rethrown with its message masked. The driver's cause is not passed
on when any part of it quotes the URL or holds a secret.

## Eloquent

```java
ConnectionResolver resolver = ConnectionResolver.of(db);
ConnectionResolver.setDefault(resolver);
```

A model that names a connection with `connectionName()` resolves it through the manager, so the
connection is built the first time a model uses it. A model that names none gets the manager's
default, including a `usingConnection` override on the current thread. The resolver holds no state
of its own: `register` and `setDefaultConnection` on it throw `UnsupportedOperationException`.
Change the manager instead.

## Design choices

| Area | Here | Reason |
|---|---|---|
| Configuration source | the contracts `ConfigSource`, read by typed getters; the package ships no source | one contract for every package; values are used as written |
| Driver lookup | connectors registered explicitly | R8 and no reflection |
| Connection built | `connectionEstablished` on a `ManagerListener`, fired before the connection is published | no dispatcher; one place to attach listeners |
| `usingConnection` | changes the default for the calling thread | concurrent servers |
| Connection construction | `Connection` built by a `Connector` from a typed `ConnectionConfig` | typed, checked config |
| `disconnect` | drops the connection and keeps the config; also closes an `AutoCloseable` data source | the data source is released |
| `url` | a complete JDBC URL | simpler; the driver parses it |
| A failed config value | the key and connection are named, the value never is | secrets stay out of logs |

## Not in this release

- Connection pooling. Pass a pooled `DataSource` for the name.
- A `db:seed` console command.
- YAML, JSON or XML config files.
- Per-environment sections in a config file. Use a source that layers files and the environment.
- `connectUsing` with a name made up at run time.
- MySQL and SQL Server connectors.

## More

- [Seeders](seeders.md)
- [Connection](README.md)
- [Decision record](../../adr/0024-database-manager-config-seeders.md)
- [Decision: manager wiring](../../adr/0026-model-after-commit-migration-and-manager-events.md)
