# 0008. Schema grammar per database module

## Status

Accepted

## Context

The schema builder collects columns and commands in a `Blueprint` and asks a grammar for the
SQL of the connection's database. Diwan Database ships one module per database, and the core must work on
Android and after code shrinking, so it cannot find a grammar by scanning the classpath. Later
releases add indexes, foreign keys, column changes (which SQLite does by rebuilding the table) and
the PostgreSQL and MySQL grammars; each of those must not break grammars written before them.

## Decision

1. The core holds `Schema`, `Blueprint`, `ColumnDefinition`, `ColumnType`, `Command`, `Expression`,
   `SchemaQuery` and the abstract `SchemaGrammar`. Each database module holds its grammar; the first
   is `diwan-database-sqlite` with `SQLiteSchemaGrammar`.
2. The application passes the grammar in: `Schema.of(connection, grammar)`, or a module shortcut such
   as `SQLiteSchema.of(connection)`. No registry and no service loading.
3. A command is a name with read-only attributes. The grammar sends each command to its own compile
   method; every compile method has a body that refuses the command by name, so adding commands
   never breaks an existing grammar. Unknown column types are refused the same way.
4. `compile` and the existence queries receive the `Connection`, so a grammar can read the current
   schema or bind the current database.
5. Names are quoted with embedded quotes doubled; default values are escaped literals; an
   `Expression` is written as given and is for trusted SQL only.
6. Index names are fixed in the blueprint and checked against the grammar's identifier limit.
7. When one call produces several statements, they run in one transaction if the connection is not
   in one and the driver reports transactional DDL.
8. Column names that are Java keywords change: `boolean` is `booleanColumn`, `default` is
   `defaultValue`.

## Consequences

- A database module can be added without touching the core, and a module from an older release keeps
  compiling as commands are added.
- Callers write one extra argument (the grammar).
- A driver that does not report transactional DDL runs multi-statement calls one by one; a failure
  leaves the earlier statements applied.

## Amendment: copy strategies, identifier limits and name case (2026-12-12)

`CopyStrategy` is an interface. Core holds the standard strategy, `StandardCopyStrategy.FILE_COPY`, and one check: a strategy outside the grammar's list (the standard set without `unsupportedCopyStrategies()`, plus `extraCopyStrategies()`) is refused with `UNSUPPORTED_BY_DRIVER` before anything runs. PostgreSQL adds `PostgresCopyStrategy.WAL_LOG` in its own module, so `:testing` and core never name a PostgreSQL type.

`maxIdentifierLength()` and `identifierLength(String)` are abstract: each grammar states its limit and how it counts a name (PostgreSQL: 63 UTF-8 bytes; SQLite: no limit, counted in code points). Core keeps no number and no unit.

Column and index names compare ignoring the case of ASCII letters only, through one helper, so the Kelvin sign and the dotted capital I never match their ASCII look-alikes.

Reason: a new database adds its strategies, limits and counting in its own module, with no core edit.
