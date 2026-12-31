# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project
adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

Changes since the last release are in [CHANGELOG_UNRELEASED.md](CHANGELOG_UNRELEASED.md) until they ship.

## [0.8.0] - 2027-01-01

### Security
- Column and table names are now read in time that grows in step with their length; before, some names taken from a request could keep a CPU core busy. Affects 0.7.0 and earlier. Upgrade, and let users choose sort and filter columns only from a fixed list.
- **BREAKING** for a real column of that name: on a model that guards any key, mass assignment no longer sets `rowid` or `oid`, in any letter case, unless `fillable()` names them; on SQLite they set the primary key. Affects 0.7.0 and earlier. Upgrade, and list a real column of that name in `fillable()`.
- A masked URL no longer shows the part of a password after `;`. Affects 0.7.0 and earlier. Upgrade, and change a database password that may have reached logs.
- **BREAKING**: a SQLite `database` setting that starts with `:resource:` is refused; `url` is used as written. Affects 0.7.0 and earlier. Never take the `database` setting from untrusted input, because `:resource:` made the driver open a packaged or downloaded database.
- **BREAKING**: the standard JSON codec refuses a number literal longer than 10,000 characters with `JSON_DECODE_FAILED`. Affects 0.7.0 and earlier. Upgrade.
- A refused operator is escaped and shortened in the error message. Upgrade.

### Added
- Automatic eager loading: `ModelQuery.automaticallyEagerLoadRelationships(true)` groups the models of a multi-model result, so the first read of a relation that is not loaded loads it for the whole result in one query, and nested reads batch too. `ModelCollection.withRelationshipAutoloading()` turns it on for one result. A result that holds models of several connections runs one query per connection.
- `DiwanDatabaseErrorCode`, the error-code enum of the package (namespace `diwan.database`, the codes any database or module can raise; the codes only one module can raise are in `EloquentErrorCode`, `TestingErrorCode`, `AndroidErrorCode`, `SqliteErrorCode` and `PostgresErrorCode`, and the migration and seeding codes in `MigrationErrorCode`); every error Diwan raises carries a code. `DiwanDatabaseDriverErrorCode` (same namespace) holds the sixteen driver codes (the eight shipped ones and eight new ones), from `UNIQUE_VIOLATION` to `QUERY_CANCELLED`; each one carries its `DWN-...` code through `dwnCode()`.
- `DiwanDatabaseException` (package errors) and `DiwanDatabaseDriverException` (driver failures: `DriverException`, `QueryException`, `UniqueConstraintViolationException`, `ForeignKeyViolationException`) are the two roots of every public exception, both under `DiwanException` from `diwan-contracts`.
- Every exception has `errorCode()` and `context()`.
- `QueryException.error()` returns the driver error directly, so a caller no longer casts the cause.
- Model time zone: the `ModelConfig.timeZone()` hook and `getTimeZone()`; `Connection.getTimeZone()`, `ConnectionBuilder.timeZone(ZoneId)` and `ConnectionConfig.timeZone()`. The `timezone` connection option now works on every driver (SQLite, PostgreSQL, Android). `create` and `fillAndInsert` on a model query convert dates in the zone of the query's connection. The short ids `EST`, `MST` and `HST` are the fixed offsets `-05:00`, `-07:00` and `-10:00` on every Java version. A loaded or saved model keeps reading its dates in the zone it was read or written with, also after the manager is closed or the default resolver is reset.
- `CastValues.toInstant` and `CastValues.parseInstant` overloads that take a zone.
- Driver error kinds `DriverFailureKind.DATA_EXCEPTION`, `READ_ONLY` and `INSUFFICIENT_RESOURCES`, with the driver codes `DWN-DAT-0001`, `DWN-ACC-0001` and `DWN-RES-0001`. `DriverException.dataReason()` and `QueryException.dataReason()` return the `DataReason` (`VALUE_TOO_LONG`, `NUMERIC_OVERFLOW`, `DIVISION_BY_ZERO`, `INVALID_VALUE`, `OTHER`) of a data failure; SQLite reports only `VALUE_TOO_LONG` and `INVALID_VALUE`.
- Driver error kinds `DriverFailureKind.LOCK_WAIT_TIMEOUT`, `ACCESS_DENIED`, `IO_ERROR` and `CORRUPTION`, with the driver codes `DWN-TXN-0002` (a lock that was not free in time: a busy SQLite database or a PostgreSQL lock timeout), `DWN-ACC-0002` (a missing permission), `DWN-STO-0001` (a storage I/O failure) and `DWN-STO-0002` (a damaged database file or index).
- Table change events: `ConnectionEvents.onTablesChanged(...)` (with an optional list of tables) and `ConnectionListener.tablesChanged` receive a `TablesChanged` with each changed table and its `TableChangeKind` (inserted, updated, deleted). The event fires right after the statement outside a transaction, and once after the outermost commit inside one; nothing fires on rollback. It covers writes through the query builder, models and relations only.
- Error code `DATE_VALUE_NOT_STORABLE` (USAGE): raised when a value bound against a model date column cannot be stored for that use: a value finer than the stored form compared with `=`, `<>`, `in` or `not in`; a range on a date pattern that does not sort as text; or a number the column does not store. With a date format that holds an offset, `where` and `whereIn` match either moment of the repeated summer-time hour; without one, the refusal says the local time occurs twice.
- Database dialect seam: every JDBC database plugs its rules in through a `JdbcDialect`. Diwan picks one from the JDBC product name when the first session opens. The SQLite dialect ships in `diwan-database-sqlite-jdbc` and the PostgreSQL dialect in `diwan-database-pgsql`, both found through `ServiceLoader`; an unknown product gets a generic dialect that reads failures by standard SQLSTATE only.
- `Connection.builder().dialect(JdbcDialect)` sets the dialect explicitly. It works in any order with `dataSource(...)` and applies to the read data source too.
- `DriverInfo.dialect()` names the dialect in use (`sqlite`, `postgresql` or `generic`); `databaseName()` still returns the product name.
- Error codes `DIALECT_MODULE_MISSING` (CONFIG), `DIALECT_PROVIDER_FAILED` (CONFIG) and `DIALECT_WITHOUT_JDBC_DRIVER` (USAGE).
- New module `org.aristonis:diwan-database-sqlite-jdbc` with `SQLiteConnector` (package `org.aristonis.diwan.database.sqlite.jdbc`) for JVM apps. It depends on `diwan-database-sqlite` and brings the xerial driver `org.xerial:sqlite-jdbc` 3.54.1.0 as a runtime dependency, so a JVM app adds one line. An app may pin another `sqlite-jdbc` version; Diwan reports the SQLite feature it needs when the engine is older.
- New shared option type `org.aristonis.diwan.database.sqlite.SqliteTransactionMode` (`deferred`, `immediate`, `exclusive`) for the `transaction_mode` option; both SQLite drivers use it.
- `DatabaseConfigFile` (package `org.aristonis.diwan.database.config`), the one place for every config key and default of the package, under the top key `database`, with the connections `sqlite`, `pgsql` and `android`. It reads the `DB_...` names from any contracts `ConfigSource`; to change a key or a default, copy the class into your app.
- `DatabaseConfig.from(ConfigSource config)` reads the values under `database` in the application's one config repository (`MapConfigRepository` of diwan-config, built with `DatabaseConfigFile`), changes made with `set` before the call included, and keeps a fixed copy.
- `ConnectionConfig.option(name, type)` reads one option of a connection and refuses a list or group, and `key(name)` gives its full key. In the config of `readConfig()`, both use the `read` group for a setting it sets.
- `ConnectionConfig.lockWaitMillis()`.
- Result lists gain the `diwan-collections` 0.2 list methods (totals, `sortedBy`, `unique`, `partition`, `chunk`, the `where` filters and more), with `toJson()` and `toPrettyJson()`. On models these two leave hidden attributes out and write with the built-in writer, not the model's `JsonCodec`; with the built-in codec an item is the same text as `Model.toJson()`. A value the writer cannot write throws a `DiwanContractsJsonEncodingException` case; on rows and plucked values that includes dates, times, UUIDs and `byte[]`.
- On a `ModelCollection`, `filter`, `reject`, `sortedBy`, `take`, `skip`, the `where` methods, `concat`, `partition`, `chunk`, the `groupBy` groups and `subList` return a model collection (declared as `EnumerableList`), so `contains(key)` works on the result and it can be passed to `setRelation`. A result that holds `null` is a plain list.
- `Model` implements `Jsonable`: `toJson(JsonEncoder)` writes the model with the encoder you pass, and `toPrettyJson()` writes it with white space for reading.
- A `json` cast accepts a `Jsonable` or `Arrayable` value, such as a model, and stores a copy of its JSON form. A model's copy leaves hidden attributes out, but holds `encrypted` attributes decrypted.
- Row change hook: `ConnectionEvents.onRowsChanged(RowChangeListener)` and `onRowsChangedExcept(tables, listener)`, also on `ConnectionBuilder` and `DatabaseManager.Builder`, call the listener with a `RowsChanged` (table, `RowChangeKind`, keys, columns) inside the transaction of every insert, update, delete and truncate of the query builder, models and relations. A write to a watched table that has no usable key, or that sets a key column, is refused.
- `ConnectionEvents.withoutRowChanges(...)` and the skip list of `onRowsChangedExcept` switch the row hooks off for one call or for a table.
- `Connection.tablesChanged(table, kinds...)` reports a table raw SQL changed to the row hooks and the table-change listeners.
- Error codes `ROW_KEY_MISSING`, `ROW_KEY_CHANGED` and `ROW_CHANGE_UNSUPPORTED` (all USAGE).
- `DriverFailureKind.CONNECTION_UNAVAILABLE` and `DiwanDatabaseDriverErrorCode.CONNECTION_UNAVAILABLE` (`DWN-CNX-0002`, `TRANSIENT`): no connection could be handed out in time, usually because the server (SQL state 53300) or the pool is full. The pool rule is made for HikariCP; Android never raises it. Diwan does not retry it by itself.
- `DiwanDatabaseErrorCode.CALLBACK_ON_WRONG_CONNECTION`, for a commit or rollback callback registered on a session connection while its own transaction runs.

### Changed
- **BREAKING**: a transaction started on a `session(...)` connection while a transaction of that connection is running throws `TRANSACTION_ALREADY_ACTIVE` on every platform; on JDBC it committed the outer writes before. So do calls made through the session connection there that open a transaction themselves: a watched-table write, a `truncate` or schema change of several statements, `saveOrFail()` on a model bound to it and pivot writes of several statements such as `sync()`. A call of one statement, such as a one-statement `truncate` or `attach()`, runs in the outer transaction. Make every call through the connection the transaction callback receives.
- **BREAKING**: `delete` and `update` without a limit or a join throw `UNSUPPORTED_WRITE_CLAUSE` (new, context key `clause`) for an offset above 0, `groupBy`, `having` or a union, instead of ignoring the clause and changing more rows. `orderBy` alone and `offset(0)` still work.
- **BREAKING**: `JsonCodec` returns the contracts `JsonEncoder` it writes with from `encoder()` and keeps `decode`. `encode` and `encodeUnescaped` are removed from it: a custom codec moves its writing into a `JsonEncoder`, and a caller uses `codec.encoder().encode(value)`.
- **BREAKING**: `Model.toJson()` no longer throws `JsonException`. `toJson()` and `toPrettyJson()` throw the `DiwanContractsJsonEncodingException` cases (for example `DiwanContractsJsonNotFiniteException` for NaN or Infinity). `JsonException` is now thrown only for reading.
- A `json` cast that cannot write its value still throws `InvalidCastException`; its cause is now the contracts JSON exception, not `JsonException`.
- **BREAKING**: the JSON casts (`json`, `array`, `collection`, `object` and their `encrypted:` forms) store non-ASCII text as it is, not as `\uXXXX` escapes. Old rows still read the same and stay clean. A text comparison on a text column sees an old spelling and a new spelling of the same text as different.
- **BREAKING**: `toMap()` holds a map, not the live model, where an accessor, a cast or an attribute value gives a model, alone or inside a list or map. The hidden list of that model applies.
- In a pretty list, each model is written on one compact line.
- `json:unicode` stays and behaves as `json`.
- **BREAKING**: `DatabaseManager.migrator(name)` is removed. Use `Migrator.of(manager, name)`, which returns the same `Migrator.Builder` with the connection's lock.
- **BREAKING**: `DatabaseManager.Builder.migrationListener(...)` is removed. Add listeners with `Migrator.of(manager, name).listener(...)`.
- **BREAKING**: `DatabaseManager.seed(supplier)` and `seed(supplier, options)` are removed. Use `Seeding.run(manager, supplier)` and `Seeding.run(manager, supplier, options)`.
- **BREAKING**: `MigrationLock` moves to `org.aristonis.diwan.database.manager`. `MigrationFailedException`, `MigrationChecksumException` and `MissingMigrationsException` move from `org.aristonis.diwan.database.exception` to `org.aristonis.diwan.database.migrations`. An exception serialized by an older version cannot be read back.
- **BREAKING**: the migrations table-name limit follows the database (PostgreSQL 63 bytes, SQLite none) instead of a fixed 63. A migration name is limited to 191 characters counted as Unicode code points, and migrations run in plain string order of their names.
- Migrations and seeding stay in the core artifact, with nothing in core outside them depending on them, so they can become their own module later. A core test guards the boundary.
- **BREAKING**: `DatabaseException` and `EloquentException` are removed. Catch `DiwanDatabaseException` or `DiwanDatabaseDriverException`, or `DiwanException` for both.
- **BREAKING**: `DatabaseConfigException`, `InvalidCastException`, `MigrationChecksumException`, `MissingMigrationsException`, `ForeignKeysOffRequiredException`, `InvalidRelationException` and `UnregisteredModelException` no longer extend `IllegalArgumentException` or `IllegalStateException`; a `catch` of the JDK type no longer sees them.
- **BREAKING**: errors for misuse, configuration, state and environment are now `DiwanDatabaseException` with an error code, where they were `IllegalArgumentException`, `IllegalStateException` or `UnsupportedOperationException`; a `catch` of those JDK types no longer sees them. Null arguments still throw `NullPointerException`; `Iterator.remove` and read-only results still throw `UnsupportedOperationException`.
- **BREAKING**: a `Row` read outside the range of the requested type throws `ROW_VALUE_OUT_OF_RANGE` instead of `ArithmeticException`; a SQLite file failure throws `DATABASE_FILE_FAILED`, instead of `UncheckedIOException`; a relation of the wrong type throws `RELATION_TYPE_MISMATCH` instead of `ClassCastException`.
- **BREAKING**: every exception message starts with its error code. Code that matches message text must branch on `errorCode()` instead.
- **BREAKING**: the message of `ModelNotFoundException` no longer lists the ids; it carries the model and the count.
- **BREAKING**: the constructors of `ForeignKeysOffRequiredException` and `MassAssignmentException` changed.
- **BREAKING**: requires `org.aristonis:diwan-contracts:0.4.0` and `org.aristonis:diwan-collections:0.2.0`.
- **BREAKING**: `AbstractEnumerableList`, from `diwan-collections`, moved from `org.aristonis.diwan.collection` to `org.aristonis.diwan.collection.list`.
- **BREAKING**: `ItemNotFoundException` and `MultipleItemsFoundException` moved from `org.aristonis.diwan.collection` to `org.aristonis.diwan.collection.exception`, renamed `DiwanCollectionsItemNotFoundException` and `DiwanCollectionsMultipleItemsFoundException`.
- **BREAKING**: `groupBy` on `Rows`, `ModelCollection` and cursors returns `EnumerableMap<K, EnumerableList<T>>`.
- **BREAKING** for Kotlin callers: on result lists, `map`, `filter`, `flatMap`, `zip`, `take`, `takeLast`, `takeWhile`, `sortedBy`, `shuffled` and `reverse` now reach the library members, and `partition` returns a `Partition` instead of a `Pair`. Their results are read-only and `reverse()` returns a new list. `take` and `takeLast` with a negative count throw `DiwanCollectionsCountTooSmallException` (for the last `n` items use `takeLast(n)`), and `sortedBy` throws `DiwanCollectionsNullSortKeyException` for a `null` key. `zip` stops at the shorter side, as before; `zipAll` pads the shorter side with `null`. The lambdas are no longer inline: a `return` from the enclosing function, or a suspend call, inside one no longer compiles; use a `for` loop, or call `toList()` first.
- `pluck`, `values` and `modelKeys` no longer copy their list.
- The hint for PostgreSQL SQL state 25001 ("cannot run inside a transaction") now comes from the PostgreSQL module and is carried on `DriverException.hint()`; the `QueryException` message text is unchanged. A failure translated without the PostgreSQL dialect gets no hint.
- **BREAKING**: a plain `DataSource` for PostgreSQL needs the `diwan-database-pgsql` module on the class path or module path; without it, the first use fails with `DIALECT_MODULE_MISSING`. The PostgreSQL dialect is `org.aristonis.diwan.database.pgsql.PostgresDialect` (`PostgresDialect.INSTANCE`), found through `ServiceLoader`.
- **BREAKING**: `ConstraintDetails.postgres(...)`, `ConstraintDetails.sqlite(String)` and `ConstraintDetails.hasServerError(...)` are removed; a dialect passes the names to `ConstraintDetails.of(...)`, which now drops an empty, over-128-character or control-character name.
- **BREAKING**: core treats only SQL state class `08` as a lost connection. A custom driver that reports a PostgreSQL shutdown or restart state (`57P01`, `57P02`, `57P03`, `57P05`) must set `DriverFailureKind.CONNECTION_LOST` to get the automatic retry; the PostgreSQL dialect marks those states for JDBC connections.
- Eager loading keeps the related models once: the result of a one-chunk eager query and each parent's matched group are wrapped read-only instead of copied, and query results (`get`, `findMany`, `fresh`) are no longer copied into their `ModelCollection`. Results, order and read-only behaviour are unchanged.
- **BREAKING:** on PostgreSQL the `timezone` option now also sets the zone that models write and read wall time in, so an app that sets a non-UTC zone sees its model timestamps written in that zone. SQLite and Android now read the option too, so a value that is not a valid zone fails when the connection is built.
- **BREAKING**: a PostgreSQL lock timeout (SQL state `55P03`) and a busy SQLite database (`SQLITE_BUSY`, `SQLITE_BUSY_TIMEOUT`) now report `DWN-TXN-0002` and the code `diwan.database.LOCK_WAIT_TIMEOUT`, where they reported `DWN-TXN-0001` and `diwan.database.CONCURRENCY_FAILURE`; the message text changes to name the lock wait timeout. `isConcurrencyFailure()` and the transaction retry are unchanged. Code that matched `DWN-TXN-0001` or `CONCURRENCY_FAILURE` for these failures must also match `DWN-TXN-0002` or `LOCK_WAIT_TIMEOUT`.
- A failure that has both commit outcome unknown and a concurrency or lock wait kind reports `DWN-TXN-0003`, so a commit that may have landed never reports a code that invites a retry. No current driver reports these kinds together.
- **BREAKING**: a number given for a model date column that stores a date or wall-time text (in a `where`, a bulk `update`, or `setAttribute` on `created_at` or `updated_at` without a cast) now throws `DATE_VALUE_NOT_STORABLE` instead of being sent as written; on a `timestamp` cast a `Long` or `Integer` is read as epoch seconds. Pass a `java.time` value or a `String` in the stored form.
- **BREAKING**: `diwan-database-sqlite` holds the SQLite grammars, schema and engine rules only. JVM SQLite apps replace it with `diwan-database-sqlite-jdbc` and may drop their own `sqlite-jdbc` line. Android apps keep `diwan-database-android` and `diwan-database-sqlite`, unchanged.
- **BREAKING**: `SQLiteConnector` moved from `org.aristonis.diwan.database.sqlite` to `org.aristonis.diwan.database.sqlite.jdbc`, and its `java.util.logging` logger name changed the same way.
- **BREAKING**: `FileMigrationLock` moved from `org.aristonis.diwan.database.migrations` to `org.aristonis.diwan.database.sqlite` (artifact `diwan-database-sqlite`). Code that imports it must change the import.
- **BREAKING**: the SQLite types `SQLiteText` and `SQLiteScripts` moved from `org.aristonis.diwan.database.driver.sqlite` to `org.aristonis.diwan.database.sqlite`. Only code that used these types is affected.
- **BREAKING**: the SQLite JDBC dialect is `org.aristonis.diwan.database.sqlite.jdbc.XerialDialect` (`XerialDialect.INSTANCE`) in `diwan-database-sqlite-jdbc`, found from the JDBC product name. A plain `DataSource` on SQLite without that module fails on first use with `DIALECT_MODULE_MISSING`, which names `diwan-database-sqlite-jdbc`. Before, SQLite was built into the core.
- SQLite constraint failures (unique, foreign key, not null, check and primary key) are classified from the SQLite extended result code that the xerial driver reports. The classification runs before the `[SQLITE_CONSTRAINT_…]` prefix and the message text, so it no longer depends on the message. No API change.
- `diwan-database-android` depends on `diwan-database-sqlite`. Android apps already declare it and need no change.
- An unknown `transaction_mode` on Android reports `must be one of deferred, immediate, exclusive`. `deferred` is still refused on Android with its own message.
- With `sanitizeDriverCause(true)`, every cause below a driver failure is reduced to its class name, SQL state and code. Before, only the JDBC and Android driver exceptions were sanitized.
- **BREAKING**: the builder accepts only the operators the connection's database supports. An unknown or unsupported operator in `where`, `whereColumn`, join `on`, `having`, the date wheres, `whereAll`/`whereAny`/`whereNone`, the subquery forms and `whereRowValues` throws `INVALID_WHERE_OPERATOR` before the clause is added; it is no longer taken as the value. `where(column, value)` is unchanged.
- **BREAKING**: a `null` value goes only with `=`, `<>` and `!=`; another operator with `null` throws `INVALID_WHERE_OPERATOR`. `where(column, "LIKE", null)` no longer becomes `is not null`. `<=>` is not an operator: use `whereNullSafeEquals`.
- **BREAKING**: a custom grammar no longer overrides `getOperators()`, which is now final: it overrides `unsupportedOperators()` for the standard operators its database cannot run and `extraOperators()` for its own. `eagerKeyChunkSize()` and `inlineKeyChunkSize()` are abstract.
- **BREAKING**: SQLite no longer accepts `ilike` and `^`, which SQLite cannot run; PostgreSQL no longer accepts `^` (power there, not xor), `is` and `is not`. On PostgreSQL a `where` or `having` with `&` or `|` is written `(column op ?) <> 0`, so it runs on `smallint`, `integer` and `bigint` columns.
- **BREAKING**: `CopyStrategy` is now an interface. `StandardCopyStrategy.FILE_COPY` (package `org.aristonis.diwan.database.schema`) replaces `CopyStrategy.FILE_COPY`, and `PostgresCopyStrategy.WAL_LOG` (`diwan-database-pgsql`) replaces `CopyStrategy.WAL_LOG`. `RefreshDatabase.strategy(...)` takes the interface.
- **BREAKING**: a custom schema grammar implements `maxIdentifierLength()` and `identifierLength(String)`. An index name over the limit still throws `INVALID_INDEX_DEFINITION`; the message now says "longer than the database's limit of N".
- **BREAKING**: SQLite refuses a copy strategy other than `StandardCopyStrategy.FILE_COPY` with `UNSUPPORTED_BY_DRIVER`; it ignored it before.
- **BREAKING**: `RefreshDatabase.directory(Path)` no longer throws on PostgreSQL; it is ignored there.
- **BREAKING**: `RefreshDatabase.truncate` on PostgreSQL with an empty `search_path` throws `SEARCH_PATH_EMPTY`; it assumed `public` before. The default schema is read from the database (`main` on SQLite, `current_schema()` on PostgreSQL).
- **BREAKING**: `RefreshDatabase.truncate` with a custom `SchemaGrammar` that does not override `defaultSchemaName(Connection)` fails with `UNSUPPORTED_BY_DRIVER`.
- Template mode finds the template engine of each database on the class path (`TemplateCopiesProvider`, one per database module), so the same test class runs on SQLite and PostgreSQL. New error codes `TEMPLATE_PROVIDER_CONFLICT` and `TEMPLATE_PROVIDER_FAILED` (CONFIG); a database with no engine fails with `TEMPLATE_DRIVER_UNSUPPORTED`.
- **BREAKING**: `DatabaseConfig.from` takes a contracts `ConfigFile` and a contracts `ConfigSource`: `DatabaseConfig.from(new DatabaseConfigFile(), env)`. The keys and defaults come from the file, and `env` gives the names the file reads (`DB_CONNECTION`, `DB_DATABASE` and more). It was `from(org.aristonis.diwan.database.config.ConfigSource)` and `from(source, vars)`, where the source held keys such as `database.connections.main.driver`. The new one-argument `from(ConfigSource)` takes the contracts `ConfigSource` and is for the application's config repository (see Added).
- **BREAKING**: `ConfigSource`, `MapConfigSource`, `EnvConfigSource`, `PropertiesConfigSource`, `LayeredConfigSource`, `ConfigInterpolator` and `LockWaitOption` are removed from `org.aristonis.diwan.database.config`, which now holds `DatabaseConfigFile`. Ready-made sources belong to diwan-config; otherwise write a small `ConfigSource` of your own. `${VAR}` is no longer replaced: such text reaches the driver as written.
- **BREAKING**: `DatabaseConfig.builder()`, `DatabaseConfig.Builder`, `ConnectionConfig.builder(...)` and `ConnectionConfig.Builder` are removed.
- **BREAKING**: `ReadSide` and `ConnectionConfig.read()` are removed; use `ConnectionConfig.readConfig()`.
- **BREAKING**: `ConnectionConfig.options()` is removed; a custom connector reads each option with `option(name, type)`.
- **BREAKING**: a list or group where a setting takes one value is refused with `CONFIG_VALUE_INVALID` and the full key. An empty list or group means not set, and a connection entry that is a plain value fails as a missing `driver`.
- **BREAKING**: `ConnectionConfig.prefix()` returns `Optional<String>`, and `strictTransactions()` and `threadBoundTransactions()` return `Optional<Boolean>`; each is empty when the key is not set, so a connector passes the value on only when present.
- **BREAKING**: `PostgresConnector.DEFAULT_PORT` is removed. With no `port` set the URL holds none, and the PostgreSQL driver uses 5432.
- **BREAKING**: a value inside a connection is checked when it is read, not in `from`. `DatabaseConfig.connection(name)` reads nothing, so the error comes when the manager opens the connection, and a setting the connector does not read is not checked, except `timezone` and `lock_wait`, always checked first when a data source is supplied. A bad value in one connection does not stop an app that does not use it.
- **BREAKING**: values are used exactly as written, with no trim. A SQLite `database` with a trailing space names a file with that space, and `:memory: ` with one is a file. Some forms are narrower: `port` is plain digits (`5432`, no `+`, no spaces); `strict_transactions`, `thread_bound_transactions` and `foreign_keys` are `true` or `false` only (no `1`, `0`, `on`, `off`); `transaction_mode` is the enum name in ASCII case; `lock_wait` and `busy_timeout` are whole milliseconds (`5000`, no `5s`, `500ms`, and no `+` for `busy_timeout`); an empty `timezone` fails.
- **BREAKING**: an empty `url` or `read.url` is refused, and so is a SQLite `url` that does not start with `jdbc:sqlite:` (any letter case), unless you supply the data source.
- **BREAKING**: a config without `foreign_keys` runs SQLite with foreign keys off; before, they were turned on. `DatabaseConfigFile` sets the key to `true`, so keep it in a copy of the class.
- **BREAKING**: a missing `database.default` or `driver` throws the contracts `DiwanContractsConfigException` (`CONFIG_KEY_MISSING`), and a value of the wrong form throws it with `CONFIG_VALUE_INVALID`; it is not a `DiwanDatabaseException`. Range and cross-key rules still throw `DatabaseConfigException`.
- **BREAKING**: `DatabaseConfigException.key()` is the full key, such as `database.connections.pgsql.port`, and most messages now read `Config key [<full key>] ...` after the error code (an unknown default connection and a wrong file key do not).
- **BREAKING**: `busy_timeout` above 2147483647 is refused with `DatabaseConfigException`, the same limit as `lock_wait`; the SQLite JDBC driver reads the busy timeout as a 32-bit number.
- **BREAKING**: `ConnectionConfig.toString()` lists option names, not values, leaves out settings that are not set and no longer shows a read side. Secrets stay masked.
- **BREAKING**: a PostgreSQL `host` that holds `/ ? # & ; = @ \`, brackets outside an IPv6 address, `%` outside brackets, a space or a control character is refused with `DatabaseConfigException`, so a host value can no longer add parts to the JDBC URL.
- **BREAKING**: a SQLite `database` value that holds `?` is refused with `DatabaseConfigException`; driver settings belong in `url`.
- **BREAKING**: a SQLite read side is always read-only: an `open_mode` in `read.url`, or in a `url` the read side inherits, is refused with `DatabaseConfigException` naming the full key; before, it replaced the read-only mode. On the write side `open_mode` in `url` is used as given.
- The documented error-code stability rule now follows the contracts rule: a shipped code changes or is removed only as a **BREAKING** change (minor bump in 0.x, major from 1.0), a removed code is never reused, and new codes go at the end of the pin file by convention.
- **BREAKING**: `Model.is` and `isNot` compare the connection the model really uses (the bound one, else the one it was loaded or inserted on, else its class's name or the default), not only the class's `connectionName()`, so rows of two databases differ. A model is now always itself, saved or not. `equals` still compares objects, because a hash made from the key would change at the insert.
- **BREAKING**: `ModelCollection.indexOf` and `lastIndexOf` compare models by row, as `contains` and `Model.is` do, not by object, and also take a primary key. The new `unique`, `duplicates`, `diff`, `intersection` and `mode` use the same rule: `unique()` keeps the first copy and the list's order, and models without a key are never dropped, because they are not stored rows yet.
- **BREAKING**: `Connection.afterCommit` and `afterRollback` on a session connection while its own transaction runs throw `CALLBACK_ON_WRONG_CONNECTION`, strict or not; register them on the transaction connection. The callback would not have waited for the commit.
- **BREAKING**: in strict mode (the default) a transaction started on a session connection counts as the thread's transaction: root calls inside it, reads included, and root `afterCommit`/`afterRollback` inside it or inside a `beginTransaction()` scope throw `ROOT_CONNECTION_IN_TRANSACTION`. This reaches an SQLite table-rebuild migration that reads through the root connection; use the connection the migration is given. On SQLite and Android it also refuses a query listener that uses the root connection while a table rebuild or a truncate of linked tables runs.
- `Connection.canDeferUntilCommit()` is `false` in those cases, so a model with after-commit listeners is refused with `AFTER_COMMIT_UNAVAILABLE`, with the reason, before any row is written.
- **BREAKING**: a related model whose class names a connection is looked up in the resolver of its parent (`ModelQuery.using`), also after `on(Connection)`, `on(QueryFactory)` and `setConnection`; a name that resolver does not have throws `UNKNOWN_CONNECTION` instead of using the default resolver. A model list is grouped by resolver and connection name, or by the bound connection; two resolvers of one manager count as one.
- **BREAKING**: factories write nested models with no connection of their own to the outer factory's connection, also one from `ModelQuery.using` or `on(QueryFactory)`, instead of the default one. `afterMaking` hooks and states of a model that will be created see that connection.
- `QueryFailed.redacted()` also masks the exception: no values and no database text in its bindings, message, causes or suppressed exceptions. The SQL text, constraint, table and column names, and a third-party driver's message are not masked.
- **BREAKING**: a SQLite table rebuild is refused with `UNSUPPORTED_SCHEMA_CHANGE` when it would keep a part that has `ON CONFLICT` (other than `ABORT`) on a primary key, unique or not null constraint, or a `DEFERRABLE INITIALLY DEFERRED` foreign key; the table stays as it was. Before, the rebuild dropped the clause. A change that removes that part, and changes SQLite makes in place, still work.
- **BREAKING**: two result columns with one label throw `DiwanDatabaseException` with `DUPLICATE_COLUMN_LABEL` (kind `USAGE`, context key `column`) instead of `QueryException`, and `queryFailed` does not fire.
- **BREAKING**: on SQLite and Android a statement whose number of values differs from its placeholders is refused before it runs, with `DiwanDatabaseException` and `BINDING_COUNT_MISMATCH` (kind `USAGE`, context keys `expected` and `actual`); before, missing values became `NULL`.

### Removed
- **BREAKING**: `DatabaseFamily` (public enum in `org.aristonis.diwan.database.driver`) is removed. Read the product name from `DriverInfo.databaseName()` and the dialect from `DriverInfo.dialect()`.
- **BREAKING**: the constant `DiwanErrorCodes.LOCK_WAIT_RESERVED` is removed. `DWN-TXN-0002` is now a real code: read it from `DiwanDatabaseDriverErrorCode.LOCK_WAIT_TIMEOUT.dwnCode()`.
- **BREAKING**: the failure rules and capabilities for MySQL/MariaDB, SQL Server and Oracle are removed from the core. Diwan supports SQLite, PostgreSQL and Android; with the other three databases, failures map by standard SQLSTATE only.
- **BREAKING**: `DriverFailureMessages.sqliteCodeName(int)` is removed.
- **BREAKING**: the `JsonException(String)` constructor is removed.
- **BREAKING**: `org.aristonis.diwan.database.seeding.SeedRunner` is no longer public. Use `Seeding.run(manager, supplier)`.
- **BREAKING**: `compileOnConflict` is removed from the grammar; write the `on conflict` text in your own `compileUpsert`.
- **BREAKING**: `SchemaGrammar.supportsCopyStrategy` is removed; a strategy the database does not list is refused with `UNSUPPORTED_BY_DRIVER`.

### Fixed

- When a commit succeeds and only restoring auto-commit fails, the transaction counts as committed, the failure goes to the cleanup failure handler and the connection is discarded.

- A model could be written to the wrong database. A model that gets its connection from a `ConnectionResolver` asked for the default connection on every call, so one loaded inside `usingConnection("tenantB", ...)` and saved after it was saved to the default database. A model now stays on the connection it was loaded from or inserted into: `save`, `delete`, `refresh`, `fresh`, relations, and children created or saved through a relation use it, also after the default changes. Every release since 0.1.0 has the problem. Models bound with `on(...)` or `setConnection(...)`, and model classes that name a connection, are not affected.
- `load` on a model list no longer reads the default database when the first model of the list is new.
- A key condition now limits an earlier `orWhere`, so only rows that match both are read or changed: `delete(id)`, `find`, `findMany`, `chunkById`, `lazyById`, `cursorPaginate`, `updateOrInsert`, `firstOrNew`, `firstOrCreate` and `createOrFirst`. An `or` written inside `whereRaw` text is not bracketed.
- A relation whose parent has no key (a `morphTo` without a type or an id, or a null key) reads, updates and deletes no row; `rawUpdate` on a `morphTo` without an owner updated the whole table. An `or` added through `getQuery()` can still leave the relation's own condition.
- PostgreSQL: `change()` on an auto-increment column throws `AUTO_INCREMENT_COLUMN_LOCKED` and shows the SQL to use, instead of dropping the default so that new rows got no id.
- Testing: template mode on PostgreSQL and SQLite checks which database `perDatabase` opened, on the write side, before it drops anything, and throws `PER_DATABASE_WRONG_PATH` for another one.
- A model date read with a `dateFormat()` that holds an offset or a region, such as `uuuu-MM-dd HH:mm:ssxxx`, now uses it. Before, `2026-01-05 13:00:00+03:00` was read as 13:00 in the model time zone.
- PostgreSQL `insertOrIgnoreUsing` keeps its `on conflict do nothing` when the source query ends in a line comment; before, the clause was commented out and a duplicate row failed the insert.
- A many-to-many `save`, `saveMany`, `create` or `createMany` that rolls back puts every model saved in its transaction back as it was before the call (`exists()`, `wasRecentlyCreated()`, id, attributes, unsaved changes, connection). Before, the model kept the id of a row that was gone, so a later `save()` could update nothing or another row and return `true`. A model on another connection than the parent, and a call whose commit went through, are left as they are.
- Models made, created or read through a relation of the parent in a hook inside `saveOrFail()`, pivots, and `fresh()` or `replicate()` copies now use the transaction while it is open and the parent's connection afterwards, instead of throwing after it; so does a pivot kept from a listener of `attach` or `sync`. After a rollback a model made or read in the hook refuses `save()`, `refresh()` and every other use of the database (`CALLBACK_CONNECTION_ENDED`), also a child saved with `posts().save(new Post())`, which before saved silently by an id that was gone; load it again, or `replicate()` it for a new row.
- Passwords in a connection URL are masked also when they hold a space, or a `?` followed by text that looks like a parameter, and a driver error's cause that quotes the URL is no longer passed on.
- A bad `timezone` or `lock_wait` is found before a data source supplier is called, so no pool is opened for it.
- A map or list that holds itself fails with `DiwanContractsJsonTooDeepException` in `toMap()` and `toJson()`, instead of `StackOverflowError`.
- A lone UTF-16 surrogate is refused on write; before, it was stored and could not be read back.
- `ConnectionConfig.mask` hides every URL parameter whose name ends in `password`, `passwd` or `pwd`, or is `secret` or `token` (`sslpassword`, `PGPASSWORD`), and a user-info password that holds `/`, `?` or `#`.
- The SQLite connector checks only the query part of a URL when it decides whether `foreign_keys`, `busy_timeout` or `transaction_mode` is already set, so a path that holds such a name no longer drops the configured option.
- Schema names (columns and indexes) compare ignoring the case of ASCII letters only, so the Kelvin sign no longer matches `k`.
- PostgreSQL `timezone` with a fixed offset such as `+03:00` set the session to UTC-3, because PostgreSQL read it as a POSIX zone; it now sets UTC+3.
- Model query wheres (including `whereBetween`, `whereIn` and date wheres) with an `Instant` or other moment on a model date column now compare against the stored form in the model time zone. Before, on SQLite and Android the value was sent as integer microseconds and matched every row or none.
- Bulk `update`, `increment` and `upsert`, and `setAttribute` on `created_at` or `updated_at` without a cast, now store the stored form instead of integer microseconds.
- `parent.posts().save(new Post())` on a parent bound with `on(...)` writes the new child to the parent's connection and leaves it bound there, as `create()` does; before, it went to the default connection. A parent's own resolver (`using(resolver)`) is given to such a child too.
- `load`, `loadMissing`, `loadMorph`, the aggregates and `fresh` of a `ModelCollection` run once per connection. Before, the whole list was read on one connection, so models of a second database got rows of the wrong one. A list of one database runs the same queries as before.
- `ModelCollection.fresh` on models of two classes throws `MODEL_CLASS_MISMATCH` before any query, as `load` does.
- When a transaction or a savepoint rolls back, each model written in it gets back, at once, what it had before its first write at that level: `exists()`, `wasRecentlyCreated()`, id, attributes, originals, unsaved changes and connection. This covers `save`, `saveOrFail`, relation saves, `touch`, `increment`, `decrement`, `delete`, `forceDelete`, soft delete and `restore`, so a later `save()` or a retried transaction writes the right row, and a model saved by a nested `saveOrFail()` no longer stays saved after the outer rollback. A value set after that write and not saved is dropped. A rollback by an outside owner of the transaction (Spring, a raw JDBC connection) is not seen.
- A checked exception thrown out of a transaction or session callback, as Kotlin code can do, now rolls back and gives the session back like any other failure, and reaches the caller unchanged.
- On Android, `transaction()` works inside a transaction the app opened on the database with `beginTransaction()`: it takes a savepoint, as on the other drivers. Before, it threw `TRANSACTION_REQUIRED`.
- A nested `transaction()` on a `beginTransaction()` scope or a joined one that rolls back no longer runs its `afterCommit` callbacks, and a cursor opened in it now closes when the nested part ends.

## [0.7.0] - 2026-12-08

### Added
- `Row` and `Model` implement `Arrayable<String, Object>` from `org.aristonis:diwan-contracts`. `Row.toMap()` returns a read-only map; `Model.toMap()` returns a new map on each call.
- Result lists (`Rows`, `ModelCollection`, and the lists returned by `pluck`, `values` and `modelKeys`) offer the `diwan-collections` lookups `findFirst(Predicate)`, `findLast()`, `lastWhere(Predicate)`, `firstOrFail()`, `sole()`, `containsWhere(Predicate)`, `doesntContainWhere(Predicate)`, `isNotEmpty()` and `search(Predicate)`.

### Changed
- The collection types in `org.aristonis.diwan.collection` (`Enumerable`, `EnumerableList`, `AbstractEnumerableList`) now ship in their own artifact, `org.aristonis:diwan-collections`, which `diwan-database` depends on (`org.aristonis:diwan-collections:0.1.0`). Imports, types and behaviour are unchanged; a modular application that requires `org.aristonis.diwan.database` still reads them.
- `diwan-database` now also depends on `org.aristonis:diwan-contracts:0.1.0`; a modular application that requires `org.aristonis.diwan.database` reads it too.

## [0.6.0] - 2026-12-07

### Added
- Read side: `ConnectionBuilder.readDriver(Driver)` or `readDataSource(DataSource)` attaches a second source for reads, and `ConnectionConfig.Builder.read(...)` with the `database.connections.<name>.read.host`, `port`, `database`, `username`, `password` and `url` keys describes it (`ConnectionConfig.read()` and `readConfig()` return it). A `select`, `selectOne`, `scalar` or opened `cursor` whose SQL starts with `SELECT` runs on the read side only outside a transaction, session or thread-bound scope; a statement that writes on the root marks the current sticky scope, and `Connection.stickyWrites(callback)` keeps reads on the write side inside that scope. A connection lost during a read is retried once on the same side. PostgreSQL and SQLite support a read side; SQLite refuses an in-memory read side, and an in-memory write side cannot have one; the SQLite read side opens read-only, so a missing file fails instead of being created, and a read `url` must be a `jdbc:sqlite:` url; Android refuses any read side with `IllegalArgumentException`.
- After a lost connection, a root read outside a transaction (`select`, `selectOne`, `scalar`, opening a `cursor`) whose SQL starts with `SELECT` and holds no second statement runs once more on a fresh connection; writes are never run again.
- The `BEGIN` that starts a transaction runs once more after a lost connection, when starting the transaction reaches the server; the callback still runs once.
- PostgreSQL SQL state `57P05` (idle session timeout) is recognised as a lost connection.
- Isolation level and read-only mode per transaction: `TransactionOptions.isolation(TransactionIsolation)` (`READ_COMMITTED`, `REPEATABLE_READ`, `SERIALIZABLE`) and `TransactionOptions.readOnly()`, for the outermost `transaction(callback, options)`; PostgreSQL runs `SET TRANSACTION` at the start of the transaction, SQLite is always serializable and refuses writes in a read-only transaction, and nothing is left on the connection after it ends; a nested transaction, or one inside a transaction the library did not begin, that asks for either is refused.
- Composite primary keys on models: override `compositeKey()` to key a model by two or more columns, and use `CompositeKey.of(...)` as the key value. `find`, `findOrFail`, `findMany`, `whereKey`, `whereKeyNot` and `destroy` take a `CompositeKey` (or a collection of them), and `save`, `update` and `delete` write by every key column. Relations (`hasOne`, `hasMany`, `belongsTo` and the others) accept lists of key columns, and key paging, relation counts and factories work on such models; a page binds the first key column so the database seeks in the key index. `Model.getKeyNames()` and `isCompositeKey()` describe the key. A single-key model refuses a `CompositeKey`.
- `whereRowValues(columns, operator, values)` and `orWhereRowValues(columns, operator, values)` on the model query builder, as on the query builder.
- `Enumerable<T>` in the new package `org.aristonis.diwan.collection`: a read-only result contract that turns into `List`, `Set` and `Map` (`toList`, `toSet`, `toMap`, `groupBy`, `stream`, `count`, `isEmpty`, `findFirst`). It has no dependency on the database packages.
- `EnumerableList<T>` (a read-only `List` that is also an `Enumerable`, with `EnumerableList.of`) and `AbstractEnumerableList<T>` (a base class whose change methods are final and throw `UnsupportedOperationException`; a subclass supplies `get` and `size`, and declares `RandomAccess` itself when `get` is constant-time). `ModelCollection` is now an `EnumerableList`, so model results also have `toMap`, `groupBy`, `toSet`, `findFirst` and `stream`.
- `Row` (one read-only result row with typed getters `getString`, `getInt`, `getLong`, `getDouble`, `getBigDecimal`, `getBoolean`, `get(column, Class)`, plus `has`, `columns`, `toMap`) and `Rows` (a read-only `List<Row>` that is also an `Enumerable<Row>`, with `values(column)`, `keyed(keyColumn, valueColumn)`, `toMaps()`). `Row.of` and `Rows.of` build them from maps.
- `EloquentBuilder.hydrate(Rows)`.
- `ConnectionBuilder.sanitizeDriverCause(boolean)` (default `false`): when on, the driver's own exceptions in a failure's cause chain, its suppressed failures, and what `onCleanupFailure` receives are replaced by safe copies that keep only the original exception class name, the SQL state, the vendor code and the stack trace, so a printed or logged stack trace cannot show database text such as the values of a unique violation. `DriverException.databaseMessage()` still returns the database's text, and the error code and constraint details are unchanged. Off, the driver's exception stays the cause as before.
- PostgreSQL connection option `migration_lock` (`database.connections.<name>.migration_lock`) names the migration lock, so separate applications that share one database can migrate at the same time. Without it the lock keeps the name `diwan-migrations`; a blank value fails with `DatabaseConfigException`.
- `RetryPolicy`, `RetryAttempt` and `RetryKind` decide whether a failed call runs again. `ConnectionBuilder.retryPolicy(RetryPolicy)` sets the policy for a connection (`null` is refused). The policy is asked only after Diwan has classified the failure and checked its own limits, so it can stop a retry but never allow one Diwan refuses. `RetryPolicy.DEFAULT` keeps today's behaviour, except that it does not retry a lost connection with SQL state `08P01` or `08004`, and `RetryPolicy.NEVER` turns retrying off. A policy that throws means no retry: the original failure stays the main one and the policy's exception is added as suppressed.
- `table.check(name)` builds a named check constraint from one column and one rule: `greaterThan`, `in`, `notBlank`, `between` or `length`. It writes the same SQL on SQLite and PostgreSQL, and its values are escaped literals. `notBlank` ignores spaces only. The raw `check(name, sql)` stays available.
- Migration groups: `Migrator.Builder.group(String)` (also on `DatabaseManager.migrator`) lets several modules keep their own migrations in one database. A grouped migrator runs, rolls back, reports status and resets only its own migrations, and its batch numbers count per group. A migrator with no group sees only ungrouped migrations. Migration names must be unique across all groups, all groups share one migration lock, and `fresh()` is refused on a grouped migrator.
- A migrations table created before groups existed gets the group column added automatically the first time a grouped migrator runs against it.

### Changed
- SQLite schema inspection and drop-all (`dropAllTables`, `Migrator.fresh()` and the testing refresh) now leave `room_master_table` alone, as they do `android_metadata`; drop it by name once Room no longer opens the file.
- The `read.*` keys under a connection, which were previously ignored, are now read or rejected: any other key under `read.` fails with `DatabaseConfigException` naming the connection and key.
- **BREAKING**: a serialization failure (SQLSTATE `40001`) raised by `COMMIT` is now retried while `attempts` allow, as a failed statement is, because the server has already rolled the transaction back; the callback runs again, so side effects outside the database repeat. Before, a failed commit was never retried. Other commit failures are still never retried. See the upgrade guide.
- **BREAKING**: the 24 `boolean caseSensitive` overloads of the escaped search methods (12 on the query builder, 12 on the model builder) and `QueryGrammar.searchPattern(String, SearchWhere.Anchor, boolean)` with its overrides on `SQLiteQueryGrammar` and `PostgresQueryGrammar` (27 members in all), deprecated in 0.5.0, are removed. Use `SearchOptions.caseSensitive()` in place of `true`; a grammar that overrides `searchPattern` moves to the `SearchOptions` form. See the upgrade guide.
- **BREAKING**: the SQL aliases Diwan generates were renamed. The related-table alias in a self-relation existence subquery (`has`, `whereHas`, `withCount` and the other aggregates on a relation whose related table is the parent's table, and the self-join of `belongsToMany`) is now `diwan_self_N` instead of `laravel_reserved_N`, with `N` counting from 0 per outer query. The hidden column that `hasOneThrough` and `hasManyThrough` add to read the first key is now `diwan_through_key` instead of `laravel_through_key`; it is removed from the model before it is returned, so it is not an attribute. Code that names the old alias in a raw constraint or compares generated SQL (a query log, a SQL assertion in a test) must use the new name. See the upgrade guide.
- **BREAKING**: thread-bound transactions are on by default. A root `transaction(...)` binds the calling thread, so that thread's root calls (models, queries, relation writes, cursors, `session`, `afterCommit` and `afterRollback`) run inside the transaction. An outermost `beginTransaction()` scope does not bind. A nested root `transaction(...)` is a savepoint: a lock-wait option there throws and `attempts` is ignored. In strict mode such calls no longer throw; in lenient mode root writes no longer commit on their own session. Query events from them report the real transaction level. Other threads are not joined. Opt out per connection with `ConnectionBuilder.threadBoundTransactions(false)` or `thread_bound_transactions=false`. See the upgrade guide.
- On a connection with a read side, `Schema.connection()` returns the connection's write side (`Schema.of` and `on` bind to it), so schema reads see writes at once. Without a read side nothing changes.
- **BREAKING**: a model soft delete fires `softDeleted` only when its UPDATE changed a row; when the row is already gone, `deleting` and `deleted` still fire and `delete()` still returns `true`. Listeners that relied on `softDeleted` for a vanished row should listen to `deleted`. See the upgrade guide.
- **BREAKING**: a relation's own wheres, declared on the relation (such as `hasMany(Post.class).where("published", true).orWhere("pinned", true)`), are added as one nested group after the parent condition whenever they contain an `or`. This covers lazy reads, eager loads, existence queries (`has`, `whereHas`, `doesntHave`), aggregates (`withCount`, `withExists`, `withSum` and the others), and `wherePivot` clauses on a lazy many-to-many read. Before, they were added flat, so the `or` matched rows of other parents, which gave wrong results and counts. Relations without an `or` keep the same SQL. Code that relied on the wider match must state it with an outer query. See the upgrade guide.
- **BREAKING**: `pluck(column)`, `pluck(column, key)` and `value(column)` on the model query builder now return values as `get()` reads them: through the model's accessor, else its cast (including `withCasts`), by the column's result name (the alias, or the part after the last dot). The key column of `pluck(column, key)` is read the same way, so an enum-cast key gives enum keys. When that name has an accessor or cast, one model is built per row and its `retrieved` hook runs. Before, all three returned raw driver values. `toBase().pluck(...)` and `toBase().value(...)` still return raw values. See the upgrade guide.
- **BREAKING**: query builder `get()` returns `Rows`; `first()` and `find()` return `Optional<Row>`; `chunk`/`chunkById`/`chunkByIdDesc` callbacks take `Rows`, `each`/`eachById` take `Row`, `chunkMap` maps a `Row`; `lazy`/`lazyById`/`lazyByIdDesc` return `Enumerable<Row>`; `cursor()` returns `QueryCursor<Row>`; `SimplePage`, `LengthAwarePage` and `CursorPage` `items()` return `Rows`; `Connection.select` returns `Rows`, `selectOne` returns `Optional<Row>`, `cursor` returns `QueryCursor<Row>`. Reading a column that is not in the row now throws `IllegalArgumentException` instead of returning null. Rows read through a cursor are now read-only. See the upgrade guide.
- **BREAKING**: `lazy`, `lazyById` and `lazyByIdDesc` (query builder, model queries and relations) return `Enumerable` instead of `Iterable`; `QueryCursor` is an `Enumerable`, and any one of its methods is the cursor's single read (`isEmpty()` and `findFirst()` close it); `pluck(column)`, `Rows.values(column)` and `ModelCollection.modelKeys()` return `EnumerableList<Object>` instead of `List<Object>`. `ModelCollection` now refuses every change call, even one that would change nothing (for example `clear()` on an empty result, `addAll` of an empty list, or `removeIf` that matches nothing). Existing Java source compiles unchanged; code compiled against the old types must be recompiled. See the upgrade guide.
- `Connection.session(callback)` drops the session instead of handing it back when, after the callback returns normally, a transaction the library did not begin is still open on it (raw `BEGIN` sent through `statement` or `unprepared`), or when a transaction start inside the session failed and could not be undone. On PostgreSQL the connection is aborted, so the server rolls the open transaction back; on Android the transaction is ended without being committed. A transaction that was already open when the session started (one the caller owns) is never touched. SQLite over JDBC cannot see a raw `BEGIN`, so there the session is handed back as before.
- A lost connection whose SQL state is `08P01` or `08004` is no longer retried by default. Set `RetryPolicy` through `ConnectionBuilder.retryPolicy` to change this.
- A failed database assertion now lists only the compared columns of the similar or matching rows, and a model assertion shows the model's key columns; before, a column named `id` was always shown.
- On SQLite, a new boolean column gets a check that allows only 0 and 1. Existing boolean columns, including when a table is rebuilt, are left as they were.

### Fixed
- When a pooled connection cannot be aborted (PostgreSQL JDBC before 42.7.6 on Java 24 or later), a dropped session now rolls the connection back before handing it to the pool, so the next user does not inherit an open transaction; the abort failure is still reported.
- Config errors for the SQLite and Android options `transaction_mode`, `foreign_keys` and `busy_timeout` no longer echo the given value; they name the connection and the key, as documented.
- A joined transaction scope left open on a thread that ended no longer makes every later call on the connection take a lock, and a thread's binding no longer keeps a dropped connection's scope reachable. Root calls look up the thread's transaction without a lock.
- An Android session no longer keeps the thread that began its transaction alive.
- Dropping a pooled connection after a failure no longer reports the pool's own "connection is closed" error: once the connection is aborted, a lost-connection error from handing it back to the pool is expected and ignored.
- `canDeferUntilCommit()` on a thread joined over a caller-owned transaction now answers for that transaction.
- A root statement or cursor that lost its connection now discards the session instead of handing it back to the pool.
- Masked URLs now hide a password that contains `@`, and a `file:` URI with `vfs=memdb` counts as in-memory.
- The multi-column `chunkById`, `chunkByIdDesc`, `eachById`, `lazyById` and `lazyByIdDesc` overloads read a qualified key column such as `t.a` back under `a` when the rows hold no `t.a` key, so the second page no longer fails with "column is not present".
- Eager loading matches date-time key values whatever their Java type: an `Instant` from a `datetime` cast, a `LocalDateTime`, an `OffsetDateTime`, a `java.sql.Timestamp` and date-time text such as `2024-01-01 10:00:00` that name the same moment now match, compared in UTC (the zone Diwan writes model date-times in), with offsets converted. Relations now bind each key's stored value in their queries instead of its cast value, so a key with a `datetime` cast finds its rows on SQLite and Android and on PostgreSQL in any session time zone; every distinct stored spelling of a key is queried. Before, such a relation loaded empty without an error. Single-column and composite keys alike.
- `ModelCollection.fresh()` looks each model up in one map of the reloaded rows instead of scanning them per model, so large collections no longer take seconds; matching and order are unchanged.
- Composite-key eager loads put at most 1000 key groups in one statement (PostgreSQL could reach 5000, slow to plan).
- `sync` with detaching and `toggle` on a many-to-many relation remove every pivot row whose related key names the same value, also when the rows store it with different spellings (such as `2024-01-01T10:00:00` and `2024-01-01 10:00:00`).
- `cursorPaginate` with a cursor over two or more order columns adds a plain bound on the first column (`>=`, or `<=` for a descending first column) before the keyset condition, so SQLite, Android and PostgreSQL can seek in an index instead of reading from the start on deep pages. No extra rows match, and single-column SQL is unchanged. This applies to every query and model, not only composite-key models ordered by their key.
- A factory whose attributes hold a nested factory or model with a composite key is now refused before any nested row for that model row is created; before, nested rows listed earlier in the attributes were already inserted.
- Renaming an `INSTANT` column now works on the SQLite table rebuild path.
- On PostgreSQL, a text value holding a backslash in a column default, a check or an index condition is now written as an escape string, so it reads the same whatever `standard_conforming_strings` is set to.

## [0.5.0] - 2026-11-13

### Added
- `SearchOptions`, the settings of an escaped text search, and a `SearchOptions` overload of the 12 escaped search methods on the query builder and the model builder.
- `QueryGrammar.searchPattern(String, SearchWhere.Anchor, SearchOptions)` and a `validateSearchOptions` hook a grammar overrides to refuse a setting.
- `Casts.collection()` and `Casts.object()`, and the `collection` and `object` cast strings: a stored JSON array reads as a `List`, a stored JSON object as a `Map`, a value of the other shape throws `InvalidCastException`, and null stores SQL NULL. For typed elements, a typed map or a DTO, implement `Cast<T>` yourself.
- `AttributeEncrypter`, `Model.attributeEncrypter()`, `Casts.encrypted()` and `Casts.encrypted(Cast)`, and the `encrypted`, `encrypted:array`, `encrypted:json`, `encrypted:collection` and `encrypted:object` cast strings. Diwan does no cryptography: the model supplies the encrypter, the column must be text, encrypted columns cannot be searched with `where`, and an encrypter failure surfaces as `InvalidCastException` with the original as cause.
- `AttributeHasher`, `Model.attributeHasher()`, `Casts.hashed()` and the `hashed` cast string. Diwan does no hashing: the model supplies the hasher, the column must be text, the cast takes a `String` only, and a hasher failure surfaces as `InvalidCastException` with the original as cause.
- `Casts.binaryUuid()`, `Casts.binaryUlid()`, `BinaryIds.uuidBytes(UUID)`, `BinaryIds.ulidBytes(String)` and the `binary:uuid` and `binary:ulid` cast strings. The attribute is stored as 16 bytes in a `binary()` column: `binary:uuid` reads and writes a `UUID`, `binary:ulid` reads a lower-case 26-character `String` and writes a strict 26-character ULID in any case. A `where` clause on such a column takes the bytes from `BinaryIds`. A stored value that is not exactly 16 bytes throws `InvalidCastException`. Models whose key is binary do not get a generated key.
- `Factory` and `Sequence` in the new exported package `org.aristonis.diwan.database.eloquent.factory`: build models for tests and seeding with `make`, `create`, `raw` and `insert`, with states, `Supplier` and `Function` values, `afterMaking` and `afterCreating` hooks, `connection`, `trashed` and sequences (`Sequence.of`, `byIndex`, `crossJoin`). Diwan holds no fake data: the definition is your own lambda.
- `Factory.has`, `hasAttached` and `forParent` build related models (HasOne, HasMany, MorphOne, MorphMany, BelongsToMany, MorphToMany, BelongsTo, MorphTo) with parent-aware `state`, `afterMaking` and `afterCreating` overloads; `Factory` and `Model` values in a definition become the key of a created or recycled model; `recycle`, `RecycleMode` and `recycleRandom` share saved models across one call; `withoutParents` turns nested factory values into null. Nested factories use the outer factory's connection and stop at 32 levels.

### Deprecated
- The 24 `boolean caseSensitive` overloads of the escaped search methods (12 on the query builder, 12 on the model builder) and `QueryGrammar.searchPattern(String, SearchWhere.Anchor, boolean)`, for removal in 0.6.0. Use `SearchOptions.caseSensitive()` in place of `true`.

## [0.4.0] - 2026-11-11

### Added
- Partial indexes: `where`, `whereNull` and `whereNotNull` on the `IndexDefinition` that `index` and `unique` return.
- Index order and collation: `asc`, `desc` and `collate` on `IndexDefinition`.
- `IndexInfo.orders()`, `IndexInfo.collations()` and `IndexInfo.where()`.
- `DiwanError.table()`, the table a failure concerns, where the driver can name it.
- Schema inspection: `Schema.getColumns` (with `ColumnInfo` and `ColumnGeneration`), `getColumnListing`, `hasColumns`, `getIndexListing` and four `hasIndex` overloads with the `IndexType` filter (`PRIMARY`, `UNIQUE`), on SQLite, PostgreSQL and Android.
- `OffsetTime` as a binding on every driver (SQLite and Android store it as UTC text, `HH:mm:ss+00:00`) and as a cursor value, so cursor pagination works on a PostgreSQL `timetz` column.
- `DriverCapability.ERROR_ABORTS_TRANSACTION`, declared by the PostgreSQL driver for a driver whose failed statement aborts the transaction.
- PostgreSQL `timezone` connection option (for example `UTC`), off by default: sets the session time zone. Use it, or a `timestamptz` column, when `Instant` values go into plain `timestamp` columns.
- `FileMigrationLock`, a `MigrationLock` that locks a `<database>.migrate.lock` file beside a file database.
- SQLite and Android connectors lock file databases during migrations, so two processes do not migrate one file at once. The `lock_wait` option sets the wait, 60 seconds by default; in-memory databases have no lock.
- `MigrationLock.explain(RuntimeException)`, a default method a lock uses to add a note to a failed run.
- `QueryFactory.restartIdentities(tables)`, which sets the identity and `serial` counters of PostgreSQL tables to the value after the highest committed id, or to the start value of an empty table. SQLite and Android do nothing. Needs PostgreSQL 10 or later.
- `RefreshDatabase.rollback(...).restartingIdentities()`, which restarts those counters before each test, so rollback-mode tests get the same ids on every run. Refused with parallel tests and in truncate mode.
- `Blueprint.temporary()`, which makes `schema.create` write `create temporary table` on SQLite and PostgreSQL. A temporary table lives on one connection; on SQLite a change that needs a table rebuild is refused with `IllegalStateException`; plain additions work.
- `Blueprint.rawIndex(expression, name)`, an index over a raw SQL expression such as `lower(email)`, which returns an `IndexDefinition` so `where` can make it partial. The expression is written as given, so it must never come from user input. SQLite table rebuilds keep the index.
- `Blueprint.comment(text)`, a table comment on PostgreSQL. SQLite skips it without an error.
- `Blueprint.foreignIdFor(ForeignKeySource)` and `foreignIdFor(ForeignKeySource, column)`, which add the column for another table's key, typed by the key kind; `constrained()` then references the key's table and column.
- `ForeignKeySource`, the interface that describes another table's key, with `KeyKind` (`INTEGER`, `UUID`, `ULID`), and `ModelKeys.of(...)` in the eloquent module, which builds one from a model.
- `Schema.createDatabase(name)`, `createDatabase(name, template)` and `createDatabase(name, template, CopyStrategy)`, and `dropDatabaseIfExists(name)` and `dropDatabaseIfExists(name, force)`, on PostgreSQL and SQLite. `CopyStrategy` (`FILE_COPY`, `WAL_LOG`) picks how PostgreSQL 15 and later copy a template; `force` needs PostgreSQL 13 and later. On SQLite a name is a file path, and the template is a file that is copied.
- `RefreshDatabase.template(DataSource, Function<String, DatabaseManager>, Function<Connection, Schema>, List<Migration>)`, template mode: each test gets its own copy of a migrated template, so it may commit and run in parallel. The options `strategy(CopyStrategy)` and `dropStaleTemplates()` (PostgreSQL) and `directory(Path)` (SQLite, required there) tune it. PostgreSQL and SQLite file databases are supported; in-memory SQLite and Android are not yet.

### Changed
- `index` and `unique` return `IndexDefinition` instead of `void`. Code compiled against 0.3.0 must be recompiled.
- PostgreSQL: after a failed statement, the next statement, commit or savepoint release in the same transaction is refused with a clear `IllegalStateException` ("The transaction was aborted by a failed statement; roll back (or roll back to the savepoint) first", the first failure as cause) instead of server error 25P02. Rolling back to a savepoint clears it.
- PostgreSQL: when a pool is too small for the migration lock and the migrator, a failed run says the pool needs two sessions, in a suppressed note on the error.

### Fixed
- Android: a commit that fails on a deferred foreign key now rolls back instead of leaving the transaction open.
- PostgreSQL: reading `NaN` or `Infinity` from a `numeric` column now fails with an error that names the column and never shows the value; `float` columns still return `NaN`.

### Internal
- Large classes split by responsibility (schema grammars, JDBC session, SQLite table state); public API unchanged. New `codeSize` task lists main files over 500 code lines.

## [0.3.1] - 2026-11-09

### Fixed
- SQLite and Android: `truncate()` and `truncate(List)` failed with a foreign key violation on a
  table whose key is declared `restrictOnDelete()` and refers to its own table, which also broke
  `RefreshDatabase` truncate mode. When a restrict key links listed tables, the deletes now run outside a
  transaction with enforcement switched off, and `pragma foreign_key_check` refuses any new orphan
  before the commit. Other keys keep their cascade and set-null actions.
- PostgreSQL: SQL state 23001 (`restrict_violation`) is now a foreign key violation, with the
  constraint name in `DriverException.error().key()`.

## [0.3.0] - 2026-11-09

### Added
- `Casts.decimalText(precision, scale)` and `decimalText(precision, scale, RoundingMode)`: the strict decimal cast for a text column, without the SQLite 15-digit limit.

- `Casts.decimal(precision, scale)` and `Casts.decimal(precision, scale, RoundingMode)`, with the
  `decimal:P,S` and `decimal:P,S,MODE` cast strings. The strict decimal refuses too many integer
  digits, and refuses extra decimals unless a rounding mode is given.
- `whereContains`, `whereStartsWith` and `whereEndsWith` on the query builder and the model builder,
  with `or`, `Not` and `orNot` forms and a `caseSensitive` flag. The search value is always literal.
- `DriverException.error()`, which returns a `DiwanError` with a stable `DWN-` code, the constraint
  or index name (`key()`) and the columns (`columns()`).
- `TransactionOptions` with `lockWait(Duration)`, `attempts(int)` and `withLockWait` / `withAttempts`,
  and `Connection.transaction(callback, options)`. A lock wait applies to the outermost transaction
  only: PostgreSQL runs `SET LOCAL lock_timeout` after `BEGIN`, and SQLite and Android set
  `busy_timeout` before `BEGIN` and restore it afterwards. A timeout is a concurrency failure, so
  attempts retry it.
- `lock(LockStrength, Duration)` on the query builder and the model builder, a timed row lock for
  one statement on PostgreSQL.
- `lock_wait` connection option (`5s`, `500ms` or milliseconds), also the `busy_timeout` alias on
  SQLite and a `PRAGMA` on Android.
- `sumDecimal(column, scale)` and `sumDecimal(column, scale, RoundingMode)` on the query builder and
  the model builder.
- Driver SPI: `DriverSession` lock-wait methods and `LockWaitGuard`, and `Driver.exactDecimalDigits()`,
  all with defaults, so an existing driver keeps compiling.
- `DriverFailureKind.CHECK_VIOLATION` and `NOT_NULL_VIOLATION`, with the codes `DWN-CST-0003` and
  `DWN-CST-0004`.

- Testing module `org.aristonis:diwan-database-testing`: the `RefreshDatabase` JUnit 5 extension
  (`rollback` and `truncate` modes, migrations once per run) and `DatabaseAssertions` (`assertHas`,
  `assertMissing`, `assertCount`, `assertEmpty`, `assertModelExists`, `assertModelMissing`,
  `assertSoftDeleted`, `assertNotSoftDeleted`).
- `Schema.getTables()`, `getTableListing()`, `getViews()`, `dropAllTables()` and `dropAllViews()`,
  with the `TableInfo` and `ViewInfo` values, and `Migrator.fresh()`.
- `QueryFactory.truncate(List)` and `truncate(List, boolean cascade)`: several tables in one call,
  native on PostgreSQL, emulated on SQLite and Android.
- `Connection.beginJoinedTransaction`, an `@Internal` hook the testing module uses.

### Fixed

- SQLite `truncate` failed when the `sqlite_sequence` table did not exist.

### Changed

- Driver failure messages and query exception messages end with the Diwan error code, such as
  `[DWN-CST-0001 unique violation: users_email_unique (email)]`. The rest of each message is
  unchanged.
- The strict decimal cast refuses a value with more than 15 significant digits on SQLite, where a
  decimal column is a double. The `InvalidCastException` names the column, not the value. For
  longer exact values use a text column with `Casts.decimalText(precision, scale)`. PostgreSQL is
  unchanged.
- `Connection.transaction(callback, int)` is now a default method that delegates to
  `transaction(callback, TransactionOptions.attempts(n))`.

### Known limitations

- On PostgreSQL the `lock_wait` option bounds every lock wait of the session, including migration
  DDL; the migration lock itself is exempt. PgBouncer transaction pooling may reject the `options`
  startup parameter, so use `TransactionOptions.lockWait` there.
- A transaction opened outside Diwan gets no lock wait.
- A timed lock on a locking cursor bounds only the opening of the cursor.
- On SQLite `sumDecimal` is a double rounded to the scale: approximate for very large sums.
- `RefreshDatabase` rollback mode: work on other threads, executors and `@Timeout(SEPARATE_THREAD)`
  commits for real, and `afterCommit` callbacks never fire. Truncate mode must not run under parallel
  JUnit and does not empty tables a test creates itself.
- `dropAllTables` on PostgreSQL leaves types, sequences and functions. On SQLite before 3.37 the
  table listing is built from `sqlite_master`.

## [0.2.0] - 2026-11-08

### Added

- `Collation` and `ColumnDefinition.collation(...)`, on PostgreSQL and SQLite, for create, add and
  change. `Collation.BINARY` is a portable byte order that each grammar maps to its own name, and
  `Collation.of(name)` names a database collation.
- `constrained(table, column, indexName)` and `references(column, indexName)` to name a foreign key.
- `fillAndInsert`, `fillAndInsertOrIgnore` and `fillAndInsertGetId` on the model builder.
- `whereBelongsTo` and `orWhereBelongsTo` on the model builder.
- Keyed `pluck(column, key)` on the model builder, which returns a map.
- `Casts.instant()`, a cast that stores an `Instant` whatever the model's timestamp format.
- `transaction_mode` SQLite option, on JDBC and Android, choosing how a transaction begins:
  `deferred`, `immediate` or `exclusive`.

### Changed

- SQLite accepts the `NO_KEY_UPDATE` and `KEY_SHARE` row locks as no-ops.
- The SQLite table rebuild keeps a column's collation instead of refusing the table.
- `MigrationChecksumException` advises restoring the migration and adding a new one.
  `repairChecksums` is for recovery only.
- Driver failure messages name the recognised kinds and the SQLite result code, such as
  `Database failure (SQL state unknown, vendor code 5): concurrency, SQLITE_BUSY`.
- `busy_timeout` applies to SQLite file databases when it is set.
- A model whose instant timestamp columns carry the instant cast while it uses the TEXT timestamp
  format fails at first use, naming the column.

### Fixed

- `cursorPaginate` ordered by a date or time column. A cursor can now hold `LocalDate` and
  `LocalTime`.
- SQLite commit no longer starts a new transaction after committing. A commit that landed could be
  reported as busy under `immediate` mode.
- A commit failure that may have landed says "commit outcome unknown" in its message.

## [0.1.0] - 2026-11-07

The first release: a database layer for Java 17 and Android. Behaviours to know up front are listed
in the [design choices guide](https://aristonis.org/open-source/diwan-database/docs/main/differences-from-laravel).

### Added

#### Modules and platforms

- `diwan-database` (core), `diwan-database-sqlite`, `diwan-database-pgsql`,
  `diwan-database-eloquent` and `diwan-database-android`. No runtime dependencies.
- One Java 17 JAR, tested on JDK 17, 21 and 25, and checked against the Android 28 API.
- Databases: SQLite, PostgreSQL, and Android's own SQLite on Android 9 (API 28) and later.
- Java modules: `org.aristonis.diwan.database`, `.sqlite`, `.pgsql` and `.eloquent` ship a
  `module-info` that exports only the API; `internal` packages stay closed. The Android module is
  named `org.aristonis.diwan.database.android` in its manifest.
- Package layout: API packages for users, `event` for listeners and events, `exception` for
  failures, `*.grammar` for dialect grammars, and `internal` for implementation classes marked
  `@Internal`.

#### Connections and transactions

- `Connection` with the methods `statement`, `affectingStatement`, `insert`, `update`,
  `delete`, `select`, `selectOne`, `scalar`, `unprepared`, `transaction`, `beginTransaction`,
  `pretend`, `transactionLevel`, `getName` and `getTablePrefix`, with bindings as varargs or a
  list. `selectOne` and `scalar` return `Optional`; rows are unmodifiable maps in select order.
- `ConnectionBuilder` from a `DataSource`, a `JdbcConnectionProvider` or any `Driver`, with table
  prefix, error-message, strict-transaction and cleanup-failure settings.
- `DatabaseManager` with configuration, so application code names a driver instead of importing a
  database module. Configuration comes from `MapConfigSource`, `PropertiesConfigSource`,
  `EnvConfigSource` or a `LayeredConfigSource` of them, with `${...}` interpolation.
- Nested transactions through savepoints, and `TransactionScope` for try-with-resources.
- Retry of the whole transaction on a deadlock, a serialization failure or a lock that is not
  available (PostgreSQL 55P03). A failed commit is never retried, and a connection lost during a
  commit reports `COMMIT_OUTCOME_UNKNOWN`.
- Rollback-only state once the database may have dropped the transaction; after-rollback
  callbacks run deepest first.
- Joining a transaction owned by someone else, such as Spring's, through a savepoint without ending
  it.
- Strict transactions, on by default: the outer connection refuses calls from inside its own
  transaction. `QueryFactory.on(Connection)`, `Schema.on(Connection)` and
  `ModelQuery.on(Connection)` carry a factory into the transaction; another kind of database is
  refused with `IllegalArgumentException`.
- `Connection.session` to hold one physical connection. A session whose rollback failed or whose
  connection was lost is discarded, not handed back.
- Pretend mode that records each statement as a `LoggedQuery`.
- Events: `listen` for executed and failed queries and for transaction begin, commit and rollback,
  the query log (`enableQueryLog`, `getQueryLog`), `totalQueryDuration` and
  `whenQueryingForLongerThan`; migration, manager and connection-established events.

#### Drivers

- JDBC adapter (`JdbcDriver`, `DataSourceConnectionProvider`) with failure classification per
  database family, plain Java values for large objects, arrays and dates, and correct handling of
  pools that hand out connections with auto-commit off.
- `AndroidSqliteDriver` over Android's `SQLiteDatabase`, with transactions, savepoints and the same
  failure kinds as JDBC.
- A driver interface (`Driver`, `DriverSession`, `DriverInfo`, `DriverCapability`,
  `DriverException`, `DriverFailureKind`) for drivers that do not use JDBC, and `DatabaseFamily` and
  `DatabaseVersion` to tell databases and versions apart.
- Dates read through `java.time` by column type. SQLite stores dates as `yyyy-MM-dd HH:mm:ss`, and
  `Instant` and `OffsetDateTime` as UTC with `+00:00`; `Blueprint.instant` stores moments as whole
  microseconds on SQLite and `timestamptz` on PostgreSQL. PostgreSQL `infinity` reads as `MAX` /
  `MIN`.

#### Errors

- `DatabaseException`, the parent of every database, driver, migration and model failure, and
  `EloquentException` under it for models. All exceptions live in
  `org.aristonis.diwan.database.exception` and `org.aristonis.diwan.database.eloquent.exception`.
  Mistakes in the calling code keep the JDK's `IllegalArgumentException` and
  `IllegalStateException`.
- `QueryException`, `UniqueConstraintViolationException`, `ForeignKeyViolationException` and
  `MultipleColumnsSelectedException`. The message shows the database's reason and vendor code;
  binding values are hidden by default (`showBindingsInErrors` to show them), and messages are
  escaped and shortened.
- NaN and infinite numbers are refused before any SQL.

#### Schema builder

- `Schema` and `Blueprint`: `create`, `table`, `drop`, `dropIfExists`, `rename`, `hasTable`,
  `hasColumn`, `indexes`, `foreignKeys`, `withoutForeignKeyConstraints`, `statement` and `pretend`.
- Every common column type, the `unsigned*` and `*Increments` forms, `uuid`, `ulid`,
  `jsonb`, `enumColumn`, `set`, and the helpers `timestamps`, `timestampsTz`, `softDeletes`,
  `rememberToken`, `foreignId`, `foreignUuid`, `foreignUlid` and the `morphs` family.
- Modifiers `nullable`, `defaultValue`, `useCurrent`, `unique`, `index`, `primary`,
  `autoIncrement`, `unsigned`, `comment`, `precision`, `virtualAs` and `storedAs`, and check
  constraints with `check` and `dropCheck`.
- Indexes and keys: `index`, `unique`, `primary`, `foreign` and `foreignId().constrained()`, their
  drops, and `renameIndex`, `dropColumn` and `renameColumn`. A column still used by an index or key
  is refused.
- `ColumnDefinition.change()` redefines a column in full.
- On SQLite, key and column changes run as a table rebuild that keeps rows, indexes, checks,
  generated columns and the auto-increment counter.

#### Migrations

- `Migration` contract and `Migrator` with `run`, `rollback`, `rollbackSteps`, `rollbackBatch`,
  `reset`, `status` and pretend forms; one transaction per migration with its record inside it
  where the database allows; named connections.
- The migrations table (`id`, unique `migration`, `batch`), through `MigrationRepository`.
- `PostgresMigrationLock` on an advisory lock, and a `MigrationLock` hook for others.
- Optional checksums: `Migration.checksum()` and `MigrationChecksum.of(String)`. A run stops
  before anything runs when a recorded and a declared checksum differ;
  `Migrator.repairChecksums(List)` and `clearChecksums()` fix the records.
- Rollback and reset refuse when a record has no migration in the migrator
  (`MissingMigrationsException`); `allowMissingOnRollback()` undoes the known
  migrations and reports the unknown records instead.

#### Seeding

- `Seeder`, `SeedRunner` with `run` and `call`, `SeedContext`, `SeedOptions` and `SeederListener`.

#### Query builder

- `QueryFactory` and `Builder` with methods for select, where (nested, `in`, `null`,
  `between`, `like`, dates, `whereInstantBetween`, `whereIntegerInRaw`, `whereRowValues`), order,
  group, having, limit, aggregates, insert, `insertGetId`, update, increment, delete and truncate;
  `toSql`, `getBindings` and `toRawSql`.
- Joins, subqueries and unions: every join kind and `JoinClause`, `fromSub`, `selectSub`,
  subqueries in where and order, `union` and `unionAll`, `insertUsing`, and update or delete through
  a join.
- `insertOrIgnore`, `upsert` and `updateOrInsert`.
- Row locks: `lockForUpdate()`, `sharedLock()` and `lock(LockStrength[, LockWait])`. SQLite ignores
  the plain locks and refuses the PostgreSQL-only ones.
- Chunking and streaming: `chunk`, `each`, `chunkById`, `lazy`, `lazyById` and the descending
  forms, and `cursor()` returning a `QueryCursor` that streams and must be closed.
- Pagination: `paginate`, `simplePaginate` and `cursorPaginate`. The count of a `distinct` query
  counts distinct rows.

#### Models

- `Model` configured by overridable methods, with a static `ModelQuery` entry per model built from a
  constructor reference: no reflection, so it works with R8 on Android.
- `EloquentBuilder` with finders, creators, chunking, cursors and pages returning models,
  and `ModelCollection`.
- Dirty tracking, fillable and guarded lists, timestamps, and UUID version 7 and ULID keys.
- Scopes: local scopes and global scopes with `addGlobalScope`, `withoutGlobalScope` and
  `withoutGlobalScopes`.
- Soft deletes with `withTrashed`, `onlyTrashed`, `withoutTrashed`, `restore` and `forceDelete`.
- Model events (`retrieved`, `creating`, `created`, `updating`, `updated`, `saving`, `saved`,
  `deleting`, `deleted`, `restoring`, `restored`, `forceDeleting`, `forceDeleted`, `replicating`),
  `ModelObserver`, and `afterCommit` to run a listener once the transaction commits.
- Casts: `int`, `float`, `decimal:N`, `string`, `bool`, `date`, `datetime`, `timestamp`, `json`,
  `array`, enums, the `immutable_*` aliases and user `Cast` classes; `mergeCasts` and `withCasts`.
  Bad stored data throws `InvalidCastException`; it is never read as `null`, `0` or `true`.
- Accessors and mutators with `Attribute`, and `toMap()` / `toJson()` with `hidden`, `visible` and
  `appends`.
- `JsonCodec` with a strict built-in RFC 8259 codec; Jackson or Gson can plug in without a library
  dependency.
- `touches()`, `touchOwners()`, `withoutTouching` and `push()`.

#### Relations

- `hasOne`, `hasMany`, `belongsTo` and `belongsToMany` with `Pivot`, `withPivot`, `wherePivot`,
  `withTimestamps` and `using`.
- Many-to-many writes: `attach`, `detach`, `sync`, `syncWithoutDetaching`, `syncWithPivotValues`,
  `toggle` and `updateExistingPivot`, with `SyncResult`.
- Through relations: `hasOneThrough` and `hasManyThrough`.
- Polymorphic relations: `morphTo`, `morphOne`, `morphMany`, `morphToMany` and `morphedByMany`,
  the `MorphMap`, morph queries and per-type eager loading options.
- One-of-many relations: `latestOfMany`, `oldestOfMany` and `ofMany`.
- Eager loading with `with`, `load` and `loadMissing`, with dot paths, column lists and constraints;
  `preventLazyLoading`.
- Existence filters `has`, `whereHas`, `doesntHave`, `whereRelation` and their `or` forms.
- Aggregates `withCount`, `withSum`, `withAvg`, `withMin`, `withMax`, `withExists` and the `load*`
  forms for models already fetched.
- Writes through a relation: `save`, `create`, `associate`, `dissociate` and `withDefault`;
  `chaperone()` links children to their parent without a query.
- Eager loads drop null keys, split long key lists to stay under the parameter
  limits, and refuse an inexact integer key instead of truncating it.

### Security

- Binding values are hidden from error messages by default.
- Every value is bound as a parameter; `whereIntegerInRaw` refuses anything that is not exactly an
  integer.
- `cursorPaginate` quotes an order column as a name; only a select alias is written as an
  expression.

### Known limitations

- `upsert` needs SQLite 3.24 or later (Android API 30 and later); a right join needs SQLite 3.39.
- `updateOrInsert` reads, then writes, and is not atomic.
- On SQLite a `decimal()` column turns values into floating-point numbers; store exact amounts as
  integer minor units.

[Unreleased]: https://github.com/diwan-dev/diwan-database/compare/v0.8.0...HEAD
[0.8.0]: https://github.com/diwan-dev/diwan-database/compare/v0.7.0...v0.8.0
[0.7.0]: https://github.com/diwan-dev/diwan-database/compare/v0.6.0...v0.7.0
[0.6.0]: https://github.com/diwan-dev/diwan-database/compare/v0.5.0...v0.6.0
[0.5.0]: https://github.com/diwan-dev/diwan-database/compare/v0.4.0...v0.5.0
[0.4.0]: https://github.com/diwan-dev/diwan-database/compare/v0.3.1...v0.4.0
[0.3.1]: https://github.com/diwan-dev/diwan-database/compare/v0.3.0...v0.3.1
[0.3.0]: https://github.com/diwan-dev/diwan-database/compare/v0.2.0...v0.3.0
[0.2.0]: https://github.com/diwan-dev/diwan-database/compare/v0.1.0...v0.2.0
[0.1.0]: https://github.com/diwan-dev/diwan-database/releases/tag/v0.1.0
