# 0024. Database manager, configuration and seeders

## Status

Accepted. Superseded in part (2026-12-23): the package ships one config file class,
`DatabaseConfigFile`, and reads it through the contracts `ConfigSource`; see the amendment on
configuration below. Decisions 1 and 2, the map, properties, environment and layering adapters they
name, and the consequences that rely on those adapters describe the earlier design. The rest of
this record stands.

## Context

An application used to build each `Connection`, `QueryFactory` and `Schema` by hand and pass them
around. A manager that reads configuration once, builds a named connection the first time it is
used, and a seeder class that fills the tables replace that.

Diwan Database has no config array, no `.env` loader, no container and no console. It runs on
servers, on desktops, in tests and on Android, where R8 renames classes and removes anything found
by name, and there is no file to read. A seeder that keeps its list of already-called seeders in a
static field that is never cleared would make a second run in the same process skip every
`callOnce` seeder. A `usingConnection` that swaps the one global default would be seen by another
thread in a server.

## Decision

1. Configuration is read through the `ConfigSource` interface: `get(key)` and `keys(prefix)`.
   Adapters cover a map, a `.properties` file, the environment, and a first-match-wins stack of
   sources. The core reads keys under `database.` and needs no file system, so the same code runs
   on Android, on a server and in a test.

2. `${NAME}`, `${NAME:-fallback}` and the escape `$${` are resolved in each value from a second
   `ConfigSource`, the environment by default. A missing variable without a fallback fails the
   load with the key and the variable name and never the value.

3. A database is reached through a `Connector`, one per driver name, registered explicitly on the
   manager. The core depends on no JDBC driver and uses no `ServiceLoader` and no reflection.
   `SQLiteConnector`, `PostgresConnector` and `AndroidConnector` live in their own modules. The
   name `Connector` avoids a clash with the core's low-level `Driver`.

4. Connections are built lazily, once per name. Each name has its own holder with its own lock, so
   a slow connect for one name never blocks another, and nothing runs SQL under the map's lock.

5. A connection built from config uses a `DriverManager` data source. The user name and password
   are passed as properties and never placed in the URL. There is no pool; a server that wants one
   registers its own `DataSource` for the name. `DriverManager` may not see drivers loaded by a
   webapp class loader and keeps them registered across redeploys, which is another reason. Its
   errors are rethrown with the password masked.

6. `usingConnection` changes the default for the calling thread only and nests.

7. A password is masked in every string form of the configuration, in a URL that carries one, and
   in error messages.

8. Eloquent reaches the manager through `ConnectionResolver.of(manager)`. Lookups are lazy and the
   default name follows the manager, including `usingConnection`. `register` and
   `setDefaultConnection` on that resolver throw, because the manager owns that state.

9. An in-memory SQLite database (`:memory:`, or a user url such as `jdbc:sqlite::memory:`,
   `jdbc:sqlite:file::memory:`, `jdbc:sqlite:` or any `mode=memory`) uses one real connection, kept
   until the connection is purged or the manager is closed and lent to one session at a time.
   Each JDBC connection would otherwise see its own empty database. A second session waits up to
   the `busy_timeout` option (default 30000 ms), then fails with a message that the database is
   busy. A second session on the same thread, such as a seeder calling `manager.query()` inside its
   own transaction, waits the full timeout and fails; seeders use the context's `query()` and
   `schema()`. `foreign_keys` is also appended to a user url unless it sets it.
   `hasConnection(name)` is true for configured names, built or not.

10. A seeder is a class with `run(SeedContext)`, created by a supplier. The record of seeders
    already called lives in the run, not in a static field, so every top-level seed starts clean.
    A seeder reached again while it is still running fails with the code `SEEDER_CYCLE` naming the
    chain.

11. Seeding is not wrapped in a transaction unless `SeedOptions.inTransaction(true)` is set. When
    it is, the context's `query()`, `schema()` and `connection()` and every nested call use the
    transaction's connection.

## Consequences

- Tests build a manager from a `MapConfigSource` and an in-memory database, with no file.
- A deployment overrides any key from the environment with no code change, by layering the
  environment above a file.
- Two threads can use different default connections at once. Work handed to another thread does not
  inherit the override.
- A server that does not register a pooled `DataSource` opens a new JDBC connection per checkout.
  This is documented and is the caller's choice to change.
- Purging, disconnecting or closing while a session is running can make that session fail with the
  driver's error.
- A seed run that does not use a transaction leaves earlier rows in place when a later seeder
  fails.
- Seeders are found by supplier, so a seeder cannot be named by a string.

## Alternatives rejected

- YAML, JSON or XML config: each needs a parser dependency and none works on every platform.
- Per-environment sections in a properties file: layering a file under the environment does the
  same job with no section rules.
- Discovering drivers with `ServiceLoader` or class names: R8 removes them on Android.
- Building the connection inside the map's `computeIfAbsent`: a slow connect would block every
  other name and could deadlock on a re-entrant lookup.
- A process-wide `usingConnection`: one request would redirect every other thread's queries.
- Keeping the called-seeders record in a static field: a second run in the same process, such as
  the next test, would silently skip seeders.
- Seeding in a transaction by default: a transaction around a large seed
  changes locking and memory behavior the caller did not ask for.
- A built-in pool: it adds a dependency or a large amount of code, and the user can pass any
  `DataSource`.

## Amendment: SQLite connector module (2026-12-11)

Decision 3 placed `SQLiteConnector` in the SQLite module. From 0.8.0 it lives in `diwan-database-sqlite-jdbc`, package `org.aristonis.diwan.database.sqlite.jdbc`. That module depends on `diwan-database-sqlite`, which keeps the grammars, schema and engine rules, and brings the xerial SQLite JDBC driver. The connector name `sqlite` and its registration on the manager are unchanged.

## Amendment: configuration (2026-12-23)

This replaces decisions 1 and 2.

1. `DatabaseConfigFile`, a contracts `ConfigFile` under the top key `database`, is the one place
   for every key and default. It holds the connections `sqlite`, `pgsql` and `android`. The key of
   a connection is its name, and `driver` is a field inside it. The package adds no default of its
   own: a key that is missing or null is not set. An application changes a key or a default by
   copying the class; there is no extending and no merge.
2. `DatabaseConfig` has two entries. `from(ConfigFile, ConfigSource)` is for an application
   with this library alone: the source gives the environment names the file reads.
   `from(ConfigSource)` is for an application that keeps all its config in one repository, such
   as one of the diwan-config package built with `DatabaseConfigFile`: it reads the values under
   `database` and takes a snapshot, so a later change is not seen. The first entry builds its
   internal source and calls the second, so the connection checks are the same. The package
   ships no source, has no config builder and replaces no `${VAR}`; ready sources belong to the
   diwan-config package.
3. The values of the file are copied once and read through one internal, non-public
   `ConfigSource` over that copy, so a later change of the environment is not seen.
   A `ConnectionConfig` copies no value into itself: it holds the connection name and that
   source, and reads each setting when it is asked for. A connector reads an option with
   `option(name, type)` and names it with `key(name)`. The source itself is not handed out,
   because it holds the passwords of every connection.
4. `from` checks the file's key, the form of the map and `database.default`. A value inside a
   connection is checked when it is read, so a setting no connector reads is not checked. The
   file lists every connection, so checking all of them at startup would let one bad value, such
   as an empty port, stop an application that never uses that connection.
5. Text is converted only by the contracts typed getters. A missing required key and a value of
   the wrong form give the contracts errors; rules of this package, such as a range, give
   `DatabaseConfigException`. No error shows a value.

## Amendment: models stay on their connection (2026-12-24)

This narrows decision 8. The default name of `ConnectionResolver.of(manager)` still follows the
manager, including `usingConnection`, but it now decides only where a new model and a new query go.
A model that was loaded or inserted stays on that connection after the block ends or after
`setDefaultConnection`. See ADR 0015.

