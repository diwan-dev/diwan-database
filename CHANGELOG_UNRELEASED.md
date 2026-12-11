# Unreleased changes

> **Work in progress.** This file lists what has changed since the last release, for features that are
> still being built. An entry here can still change or be removed before the release. At the release,
> the entries move into [CHANGELOG.md](CHANGELOG.md) under the new version and this file is emptied.
> Released versions are listed only in [CHANGELOG.md](CHANGELOG.md).

The entries use the [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) sections.

### Added
- Automatic eager loading: `ModelQuery.automaticallyEagerLoadRelationships(true)` groups the models of a multi-model result, so the first read of a relation that is not loaded loads it for the whole result in one query, and nested reads batch too. `ModelCollection.withRelationshipAutoloading()` turns it on for one result.
- `DiwanDatabaseErrorCode`, the error-code enum of the package (namespace `diwan.database`, 268 codes); every error Diwan raises carries a code. `DiwanDatabaseDriverErrorCode` (same namespace) holds the fifteen driver codes (the eight shipped ones and seven new ones), from `UNIQUE_VIOLATION` to `QUERY_CANCELLED`; each one carries its `DWN-...` code through `dwnCode()`.
- `DiwanDatabaseException` (package errors) and `DiwanDatabaseDriverException` (driver failures: `DriverException`, `QueryException`, `UniqueConstraintViolationException`, `ForeignKeyViolationException`) are the two roots of every public exception, both under `DiwanException` from `diwan-contracts`.
- Every exception has `errorCode()` and `context()`.
- `QueryException.error()` returns the driver error directly, so a caller no longer casts the cause.
- Model time zone: the `ModelConfig.timeZone()` hook and `getTimeZone()`; `Connection.getTimeZone()`, `ConnectionBuilder.timeZone(ZoneId)` and `ConnectionConfig.timeZone()`. The `timezone` connection option now works on every driver (SQLite, PostgreSQL, Android).
- `CastValues.toInstant` and `CastValues.parseInstant` overloads that take a zone.
- Driver error kinds `DriverFailureKind.DATA_EXCEPTION`, `READ_ONLY` and `INSUFFICIENT_RESOURCES`, with the driver codes `DWN-DAT-0001`, `DWN-ACC-0001` and `DWN-RES-0001`. `DriverException.dataReason()` and `QueryException.dataReason()` return the `DataReason` (`VALUE_TOO_LONG`, `NUMERIC_OVERFLOW`, `DIVISION_BY_ZERO`, `INVALID_VALUE`, `OTHER`) of a data failure; SQLite reports only `VALUE_TOO_LONG` and `INVALID_VALUE`.
- Driver error kinds `DriverFailureKind.LOCK_WAIT_TIMEOUT`, `ACCESS_DENIED`, `IO_ERROR` and `CORRUPTION`, with the driver codes `DWN-TXN-0002` (a lock that was not free in time: a busy SQLite database or a PostgreSQL lock timeout), `DWN-ACC-0002` (a missing permission), `DWN-STO-0001` (a storage I/O failure) and `DWN-STO-0002` (a damaged database file or index).
- Table change events: `ConnectionEvents.onTablesChanged(...)` (with an optional list of tables) and `ConnectionListener.tablesChanged` receive a `TablesChanged` with each changed table and its `TableChangeKind` (inserted, updated, deleted). The event fires right after the statement outside a transaction, and once after the outermost commit inside one; nothing fires on rollback. It covers writes through the query builder, models and relations only.
- Error code `DATE_VALUE_NOT_STORABLE` (USAGE): raised when a value bound against a model date column cannot be stored for that use: a value finer than the stored form compared with `=`, `<>`, `in` or `not in`; a range on a date pattern that does not sort as text; or a number the column does not store.

### Changed
- **BREAKING**: `DatabaseException` and `EloquentException` are removed. Catch `DiwanDatabaseException` or `DiwanDatabaseDriverException`, or `DiwanException` for both.
- **BREAKING**: `DatabaseConfigException`, `InvalidCastException`, `MigrationChecksumException`, `MissingMigrationsException`, `ForeignKeysOffRequiredException`, `InvalidRelationException` and `UnregisteredModelException` no longer extend `IllegalArgumentException` or `IllegalStateException`; a `catch` of the JDK type no longer sees them.
- **BREAKING**: errors for misuse, configuration, state and environment are now `DiwanDatabaseException` with an error code, where they were `IllegalArgumentException`, `IllegalStateException` or `UnsupportedOperationException`; a `catch` of those JDK types no longer sees them. Null arguments still throw `NullPointerException`; `Iterator.remove` and read-only results still throw `UnsupportedOperationException`.
- **BREAKING**: a `Row` read outside the range of the requested type throws `ROW_VALUE_OUT_OF_RANGE` instead of `ArithmeticException`; an unreadable configuration file throws `CONFIG_READ_FAILED` and a SQLite file failure `DATABASE_FILE_FAILED`, instead of `UncheckedIOException`; a relation of the wrong type throws `RELATION_TYPE_MISMATCH` instead of `ClassCastException`.
- **BREAKING**: every exception message starts with its error code. Code that matches message text must branch on `errorCode()` instead.
- **BREAKING**: the message of `ModelNotFoundException` no longer lists the ids; it carries the model and the count.
- **BREAKING**: the constructors of `ForeignKeysOffRequiredException` and `MassAssignmentException` changed.
- **BREAKING**: requires `org.aristonis:diwan-contracts:0.2.0`.
- Eager loading keeps the related models once: the result of a one-chunk eager query and each parent's matched group are wrapped read-only instead of copied, and query results (`get`, `findMany`, `fresh`) are no longer copied into their `ModelCollection`. Results, order and read-only behaviour are unchanged.
- **BREAKING:** on PostgreSQL the `timezone` option now also sets the zone that models write and read wall time in, so an app that sets a non-UTC zone sees its model timestamps written in that zone. SQLite and Android now read the option too, so a value that is not a valid zone fails when the connection is built.
- **BREAKING**: a PostgreSQL lock timeout (SQL state `55P03`) and a busy SQLite database (`SQLITE_BUSY`, `SQLITE_BUSY_TIMEOUT`) now report `DWN-TXN-0002` and the code `diwan.database.LOCK_WAIT_TIMEOUT`, where they reported `DWN-TXN-0001` and `diwan.database.CONCURRENCY_FAILURE`; the message text changes to name the lock wait timeout. `isConcurrencyFailure()` and the transaction retry are unchanged. Code that matched `DWN-TXN-0001` or `CONCURRENCY_FAILURE` for these failures must also match `DWN-TXN-0002` or `LOCK_WAIT_TIMEOUT`.
- A failure that has both commit outcome unknown and a concurrency or lock wait kind reports `DWN-TXN-0003`, so a commit that may have landed never reports a code that invites a retry. No current driver reports these kinds together.
- A number given for a model date column (in a `where`, a bulk `update`, or `setAttribute` on `created_at` or `updated_at` without a cast) now throws `DATE_VALUE_NOT_STORABLE` instead of being sent as written; on a timestamp cast a `Long` or `Integer` is read as epoch seconds.

### Removed
- **BREAKING**: the internal constant `DiwanErrorCodes.LOCK_WAIT_RESERVED` is removed. `DWN-TXN-0002` is now a real code: read it from `DiwanDatabaseDriverErrorCode.LOCK_WAIT_TIMEOUT.dwnCode()`.

### Fixed
- PostgreSQL `timezone` with a fixed offset such as `+03:00` set the session to UTC-3, because PostgreSQL read it as a POSIX zone; it now sets UTC+3.
- Model query wheres (including `whereBetween`, `whereIn` and date wheres) with an `Instant` or other moment on a model date column now compare against the stored form in the model time zone. Before, on SQLite and Android the value was sent as integer microseconds and matched every row or none.
- Bulk `update`, `increment` and `upsert`, and `setAttribute` on `created_at` or `updated_at` without a cast, now store the stored form instead of integer microseconds.
