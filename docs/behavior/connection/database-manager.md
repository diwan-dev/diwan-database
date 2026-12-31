# Database manager and configuration

`DatabaseManager` builds named connections from configuration the first time they are used. It
hands out the `Connection`, the `QueryFactory`, the `Schema` and a `Migrator.Builder` for each
name, and runs seeders (see [seeders](seeders.md)). The keys and defaults come from one config file
class, and values through the contracts `ConfigSource`, so one code path serves a server, a desktop
app, a test and Android.

## Start here

There are two ways to give the database its config. `ConfigFile` and `ConfigSource` are the types
of `org.aristonis.diwan.contracts.config`.

- With this library alone: `DatabaseConfig.from(ConfigFile, ConfigSource)`, described below.
- With all the application's config in one repository:
  [`DatabaseConfig.from(ConfigSource)`](#one-config-repository).

- The file is `org.aristonis.diwan.database.config.DatabaseConfigFile`. It is the one place for
  every key and default, under the top key `database`.
- The source gives the environment names the file reads, such as `DB_DATABASE`. The package ships
  no source and reads no process environment by itself. Ready sources belong to the diwan-config
  package; you can also write your own, which only has to follow the `ConfigSource` rules.

```java
ConfigSource env = ...;   // from diwan-config, or your own; holds DB_CONNECTION, DB_DATABASE, ...

DatabaseManager db = DatabaseManager.builder()
        .config(DatabaseConfig.from(new DatabaseConfigFile(), env))
        .connector(new PostgresConnector(), new SQLiteConnector())
        .build();

QueryFactory main = db.query();              // the default connection, built now
Schema server = db.schema("pgsql");          // built on first use
```

The key of a connection in the list is its name, and `driver` is a field inside it. The shipped
file has `sqlite`, `pgsql` and `android`, and `DB_CONNECTION` picks the default one. With an empty
source the default is `sqlite`, and its first use fails with
`Config key [database.connections.sqlite.database] must name a database path or :memory:`.

In a test, give `DB_CONNECTION=sqlite` and `DB_DATABASE=:memory:` from a map-backed source.

On Android there is no file and no JDBC. Give `DB_CONNECTION=android` and register the Android
connector, which takes the query and schema grammars explicitly:

```java
DatabaseManager db = DatabaseManager.builder()
        .config(DatabaseConfig.from(new DatabaseConfigFile(), env))
        .connector(AndroidConnector.of(() -> helper, SQLiteQuery::of, SQLiteSchema::of))
        .build();
```

`helper` is your `SQLiteOpenHelper`. It decides where the database lives, so `url`, `host` and
`database` are ignored. The first connection should be built off the main thread.

## One config repository

An application that uses the diwan-config package can keep the config of every package in one
`MapConfigRepository`:

```java
ConfigSource env = ...;   // answers DB_CONNECTION, DB_DATABASE, ...
MapConfigRepository config = MapConfigRepository.of(env,
        new DatabaseConfigFile());   // and the config files of other packages

DatabaseConfig database = DatabaseConfig.from(config);
```

`from(config)` reads the values under `database`, changes made with `config.set(...)` before the
call included. It takes a snapshot, so a later change of the repository does not reach a running
database. A connection value is checked at the same moment and with the same errors as with the
file. The names and value types were checked by the repository when it was built. A file whose key
is not `database` is not found, and `from` fails with `CONFIG_KEY_MISSING` for `database.default`.

Do not mix the two ways. `from(new DatabaseConfigFile(), config)` asks the repository for `DB_`
names, so its `database` values are ignored. `from(env)` fails with `CONFIG_KEY_MISSING` for
`database.default`.

`DatabaseConfigFile` is the definition, every key with its default. `DatabaseConfig` is the loaded
result that the manager works with.

## Changing the file

To change a key or a default, to name connections differently, or to use two connections of one
driver, copy `DatabaseConfigFile` into the application's own config package, edit the copy and pass
it to `from`. There is no extending and no merge. A key left out of a copy leaves the choice to the
connection object or the database driver.

A copy without `foreign_keys` runs SQLite with foreign keys off.

## Shipped keys

The file reads each environment name as text. `not set` means the key holds nothing.

| Key | Environment name | Default | Connections |
|---|---|---|---|
| `default` | `DB_CONNECTION` | `sqlite` | |
| `url` | `DB_URL` | not set | `sqlite`, `pgsql` |
| `host` | `DB_HOST` | `127.0.0.1` | `pgsql` |
| `port` | `DB_PORT` | `5432` | `pgsql` |
| `database` | `DB_DATABASE` | not set | `sqlite`, `pgsql` |
| `username`, `password` | `DB_USERNAME`, `DB_PASSWORD` | not set | `pgsql` |
| `foreign_keys` | `DB_FOREIGN_KEYS` | `true` | `sqlite` |
| `lock_wait` | `DB_LOCK_WAIT` | not set | all three |
| `sslmode` | `DB_SSLMODE` | not set | `pgsql` |
| `timezone` | `DB_TIMEZONE` | not set | all three |
| `prefix` | none | empty | all three |
| `strict_transactions`, `thread_bound_transactions` | none | `true` | all three |
| `migration_lock` | none | `diwan-migrations` | `pgsql` |
| `busy_timeout` | none | not set | `sqlite` |
| `transaction_mode` | none | not set | `sqlite`, `android` |
| `search_path`, `schema` | none | not set | `pgsql` |
| `read.url`, `read.database` | none | not set | `sqlite` |
| `read.url`, `read.host`, `read.port`, `read.database`, `read.username`, `read.password` | none | not set | `pgsql` |

`DB_URL`, `DB_DATABASE`, `DB_LOCK_WAIT` and `DB_TIMEZONE` are shared by the shipped connections.
`DB_URL` therefore needs the matching `DB_CONNECTION`.

## When values are read and checked

`from` calls the file once and copies its values, so a later change of the environment is not seen.
It checks only that the file's key is `database`, that the map holds only allowed keys and value
types, and that `default` is set and names a connection.

A value inside a connection is checked when it is read, and the connector reads it when the
connection is opened. `DatabaseConfig.connection(name)` reads nothing and does not throw for a
wrong value. A setting the connector does not read is not checked: a bad `port` on `sqlite`, or a
bad `host` on `pgsql` when `url` is set. So a bad `DB_PORT` never stops an application that uses
only `sqlite`. With a supplied data source, `timezone` and `lock_wait` are always checked first.
A failure is not kept: the next use checks again.

A missing key, a `null` value and an empty list or group all mean not set. Values are used exactly as written: nothing is
trimmed, no case is changed and no `${VAR}` is replaced. An empty text is a value:

- `DB_PORT=`, `DB_LOCK_WAIT=`, `DB_FOREIGN_KEYS=` and `DB_TIMEZONE=` are refused when the
  connection is used.
- `DB_PASSWORD=` is an empty password, and `DB_PASSWORD=null` is the password `null`.
- An empty `url` is refused, so remove the line instead.
- A SQLite path with a trailing space names a file with that space. `:memory: ` with a trailing
  space is a file, not memory.

## Keys

All keys start with `database.`. A connection is `database.connections.<name>.<key>`, and a name
holds no dot.

| Key | Accepted values | Unit | When not set |
|---|---|---|---|
| `driver` | a registered driver name (`sqlite`, `pgsql`, `android`), not blank | none | required |
| `url` | a complete JDBC URL, not empty, used instead of `host`, `port` and `database`; for `sqlite` it must start with `jdbc:sqlite:` in any letter case, unless a data source is supplied | none | none |
| `host`, `database`, `username`, `password`, `prefix` | text (`database` is a file path or `:memory:` for `sqlite`) | none | none; the `prefix` is empty |
| `port` | a whole number, 1 to 65535, no plus sign, no space | none | the URL holds no port, so the PostgreSQL driver uses 5432 |
| `strict_transactions`, `thread_bound_transactions` | `true` or `false`, any ASCII case | none | on |
| `foreign_keys` (`sqlite`) | `true` or `false`, any ASCII case; `0`, `1`, `yes` and `on` are refused | none | nothing is passed, and SQLite runs with foreign keys off |
| `transaction_mode` (`sqlite`, `android`) | `deferred`, `immediate`, `exclusive`, any ASCII case; Android refuses `deferred` | none | the driver's own (`exclusive` on Android) |
| `lock_wait` | a whole number from 1 to 2147483647 | milliseconds (`5000` is five seconds) | the driver's own wait |
| `busy_timeout` (`sqlite`) | a whole number from 0 to 2147483647 | milliseconds | the driver's own wait; 30000 for an in-memory database |
| `timezone` | a zone id, a short id or a whole-minute offset | none | none |
| `sslmode` (`pgsql`) | text, added to the URL as `sslmode` | none | none |
| `search_path` or `schema` (`pgsql`) | text, one schema or several such as `tenant,public`, never a list; added to the URL as `currentSchema` | none | none |
| `migration_lock` (`pgsql`) | text, not blank | none | the lock's own name |

A parameter that the `url` already holds wins over `foreign_keys`, `transaction_mode`,
`busy_timeout`, `sslmode` and the schema keys.

`strict_transactions` refuses root calls from a thread inside a transaction it is not bound to. With
`thread_bound_transactions` `true`, a root transaction binds its thread, so root calls from that
thread join it; a transaction of a session connection and a `beginTransaction()` scope never bind.

Read-side keys sit under `database.connections.<name>.read.`: `host`, `port`, `database`,
`username`, `password` and `url` only, with the same rules as the keys above.

### Errors

Every message starts with its error code. Most config messages then read
`Config key [<full key>] ...`; an unknown default connection and a wrong file key do not.
`DatabaseConfigException.key()` is the full key for every refused config value.
No error shows a value, except that a connection name or a driver name may be named.

| Problem | Error | When |
|---|---|---|
| `database.default` or `driver` is missing or null, or the connection is a plain value | contracts `CONFIG_KEY_MISSING` | `default` in `from`; `driver` at first use |
| a value of the wrong form (`port` `abc`, `foreign_keys` `0`), or a list or group that is not empty where a setting takes one value | contracts `CONFIG_VALUE_INVALID` | when read |
| the file's key is not `database`, or `default` names no connection | `DatabaseConfigException` (`INVALID_CONFIG`) | in `from` |
| a blank `driver`, an empty `url`, an unknown read-side key, a port out of range, a `read` that is a value and not a group | `DatabaseConfigException` | when read |
| `lock_wait` or `busy_timeout` out of range, both set and different, a `timezone` that names no zone, no database path, no host, a SQLite `url` of another driver | `DatabaseConfigException` | when the connection is built |

The contracts errors are `DiwanContractsConfigException`, which is not a `DiwanDatabaseException`.
They pass through as thrown. `DatabaseConfigException.key()` is the full key, for example
`database.connections.pgsql.port`. A refused read-side value names `read.<option>`; a value the
read side inherits names the connection's own option.

### Driver options

A connector reads one option with `ConnectionConfig.option(name, type)`. It returns empty when the
option is not set, and refuses a list or group, or a value it cannot convert, with
`CONFIG_VALUE_INVALID` and the full key. The type is one `ConfigSource.get` converts to.
`ConnectionConfig.key(name)` gives the full key for a message:

```java
config.option("pool_size", Integer.class)
```

In the config of `readConfig()`, `option` and `key` use the `read` group's value and key for a
setting it sets. `prefix()` is an `Optional<String>`, and `strictTransactions()` and
`threadBoundTransactions()` are `Optional<Boolean>`: pass them on only when present.
`ConnectionConfig.toString` masks secrets and lists option names only.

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

An unknown connection name throws `UNKNOWN_CONNECTION`, and a driver with no registered connector
throws `NO_CONNECTOR_REGISTERED`; both list the known names.

### Connection lifecycle

- A connection is built lazily, on its first use, and once per name, even when several threads ask
  at the same moment. A slow connect for one name does not block another name.
- `purge(name)` and `disconnect(name)` drop the built connection and close what it owns, including a
  data source that is `AutoCloseable`. The configuration stays. The next call builds a new one.
- `reconnect(name)` purges, then builds and returns a new `Connection`.
- `close()` retires every connection. It is idempotent. Afterwards every call throws
  `MANAGER_CLOSED`. Use the manager in try-with-resources in a test.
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

A query built inside the block keeps that connection when it runs later, and so does a model loaded
or inserted there; see [Eloquent](#eloquent).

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
  thread, gets `CONNECTION_REQUESTED_WHILE_BUILDING` naming the connection. Use the connection in the event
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
  parameter value runs to the next `&`, so a `;` is part of it, and a password may hold any
  character, so a port or a host part can disappear.
- In a text around a URL, a value also ends at white space and a password holds none, so the
  words around the URL stay readable. A `;` does not end a value there either.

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
of its own: `register` and `setDefaultConnection` on it throw a `DiwanDatabaseException`.
Change the manager instead.

The default decides where a new model goes. A model that was loaded or inserted stays on that
connection: `save`, `delete`, `refresh`, `fresh` and its relations use it after `usingConnection`
ends and after `setDefaultConnection`. A new model that is not saved yet follows the default at the
moment of the save.

## Design choices

| Area | Here | Reason |
|---|---|---|
| Configuration | one config file class, `DatabaseConfigFile`, over the contracts `ConfigSource`; the package ships no source | one place for keys and defaults; values are used as written |
| Config checking | each connection at its first use | a bad value does not stop an application that does not use that connection |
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
- Merging a copied config file with the shipped one.
- `connectUsing` with a name made up at run time.
- MySQL and SQL Server connectors.

## More

- [Seeders](seeders.md)
- [Connection](README.md)
- [Decision record](../../adr/0024-database-manager-config-seeders.md)
- [Decision: manager wiring](../../adr/0026-model-after-commit-migration-and-manager-events.md)
