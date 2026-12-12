# System design

Diwan Database is a database layer for Java 17 and Android: connection, query builder, schema
builder, migrations and models. It uses Java's own idioms throughout.

## Layers

| Layer | Holds | Where it is described |
|---|---|---|
| Connection | Running SQL, transactions, pretend mode, errors | [connection-design.md](connection-design.md) |
| Driver interface and adapters | One physical connection per session; JDBC adapter with a dialect per database found by `ServiceLoader`; Android adapter | [connection-design.md](connection-design.md) |
| Schema | Blueprint, column definitions, indexes and foreign keys, schema builder (built); a grammar per database module | [ADR 0008](../adr/0008-schema-grammar-per-database-module.md), [ADR 0010](../adr/0010-sqlite-table-rebuild.md), [requirements](../requirements/schema.md) |
| Migrations | Migration contract, migrations table and migrator (built); commands later | [ADR 0007](../adr/0007-migrations-table-without-a-schema-builder.md), [ADR 0009](../adr/0009-migrator-transactions-and-records.md), [requirements](../requirements/migrator.md) |
| Query builder | Fluent queries (built); a query grammar and processor per database module, passed in through `QueryFactory` | [ADR 0013](../adr/0013-query-grammar.md), [requirements](../requirements/query.md) |
| Models | Active-record models, relations, casts (module `eloquent`) | [requirements](../requirements/eloquent.md) |

## Platforms

Java 17 bytecode with no runtime dependency, so the same JAR runs on Java 17 and later desktop and
server runtimes, inside Spring applications, and on Android 9 (API 28) and later through a driver
that does not need JDBC.

## Modules

| Module | Artifact | Holds |
|---|---|---|
| `core` | `org.aristonis:diwan-database` | The connection, the driver interface, the JDBC adapter with its generic dialect and the dialect SPI, the manager, the schema builder and the query builder with standard SQL only, migrations and seeding (split-ready: nothing else in core depends on them, and `Migrator.of(manager, name)` and `Seeding.run(manager, supplier)` take the manager; `MigrationLock` is in the manager package) |
| `sqlite` | `org.aristonis:diwan-database-sqlite` | The SQLite engine code: schema and query grammars, query processor, table rebuild, engine rules, the `SqliteTransactionMode` option type and the file migration lock, shared by the JVM and Android SQLite drivers |
| `sqlite-jdbc` | `org.aristonis:diwan-database-sqlite-jdbc` | The JVM `SQLiteConnector`, the SQLite JDBC dialect (`XerialDialect`) and the xerial SQLite JDBC driver as a runtime dependency |
| `pgsql` | `org.aristonis:diwan-database-pgsql` | The PostgreSQL schema and query grammars, query processor and migration lock |
| `android` | `org.aristonis:diwan-database-android` | The driver over Android's `SQLiteDatabase`; depends on `sqlite` for the shared engine rules |
| `eloquent` | `org.aristonis:diwan-database-eloquent` | Models, relations and casts |
| `testing` | `org.aristonis:diwan-database-testing` | One test kit for every database: `RefreshDatabase` and assertions; template mode finds the template engine of each database through the `TemplateCopiesProvider` SPI (`sqlite` and `pgsql` providers ship in the kit) |
| one per further database (planned) | `org.aristonis:diwan-<driver>` | That database's grammars and driver details |

## Rules by module

- Core names no database. The JDBC dialects live in `:sqlite-jdbc` (xerial) and `:pgsql` and are found
  by `ServiceLoader`; core holds only the generic dialect. `JdbcDialects` (with `SqlStates`) is the
  one place core names databases: it fails fast with `DIALECT_MODULE_MISSING` and names the artifact
  to add.
- The query and schema grammars in core keep standard SQL only. Each database module lists what it
  cannot run (`unsupportedOperators()`) and what it adds (`extraOperators()`), and the copy
  strategies it offers (`StandardCopyStrategy`, `PostgresCopyStrategy`).
- Error codes are per module. `DiwanDatabaseErrorCode` (core, 137 codes) holds the codes any module can
  raise; `MigrationErrorCode` (core), `EloquentErrorCode`, `TestingErrorCode`, `AndroidErrorCode`,
  `SqliteErrorCode` and `PostgresErrorCode` hold the rest. Every code string is `diwan.database.<NAME>`,
  whichever enum holds the constant. Driver failures use `DiwanDatabaseDriverErrorCode` (`DWN-...` codes).

## Diagram: Diwan Database layers

```mermaid
flowchart TB
    Models --> Query[Query builder]
    Query --> Conn[Connection]
    Migrations --> Schema
    Schema --> Conn
    Migrations --> Conn
    Conn --> Driver[Driver interface]
    Driver --> JDBC[JDBC adapter]
    Driver --> Android[Android adapter]
```

## Query layer

A `QueryFactory` holds a connection, a query grammar and a processor. Each `Builder` it makes
collects clauses as immutable typed objects and bindings in fixed buckets. The grammar compiles them to SQL
with placeholders and prepares the bindings (moments to each database's storage form); the
connection runs the SQL; the processor shapes the result and returns new keys. The core never
names a database module: the module shortcut (`SQLiteQuery.of`, `PostgresQuery.of`) passes its
grammar and processor in.

## Diagram: query flow

```mermaid
flowchart LR
    App[Application] --> Factory[QueryFactory]
    Factory --> Builder
    Builder --> Grammar[QueryGrammar per module]
    Grammar --> Builder
    Builder --> Conn[Connection]
    Conn --> Processor[Processor per module]
    Processor --> App
```
