// --- about start ---
// desc: The error codes of diwan-database, in the diwan.database namespace.
// outline: namespace, caseName, kind, contextKeys
// --- about end ---
package org.aristonis.diwan.database.exception;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import org.aristonis.diwan.contracts.error.ErrorCode;
import org.aristonis.diwan.contracts.error.ErrorKind;

/**
 * The error codes of diwan-database, in the {@code diwan.database} namespace.
 *
 * <p>A code that has shipped never changes or goes away, and new codes are added at the end. These
 * are the package codes, thrown as {@link DiwanDatabaseException}; the codes of driver failures are
 * in {@link DiwanDatabaseDriverErrorCode}.
 *
 * <p>The list grows with each release, so a {@code switch} over it needs a default branch.
 */
public enum DiwanDatabaseErrorCode implements ErrorCode {

    /** The configuration is not valid; kind CONFIG, no context keys. */
    INVALID_CONFIG(ErrorKind.CONFIG),
    /** A query that must select one column selected several; kind USAGE, no context keys. */
    MULTIPLE_COLUMNS_SELECTED(ErrorKind.USAGE),
    /** A listener threw while an event was dispatched; kind USAGE, key {@code causeType}. */
    LISTENER_FAILED(ErrorKind.USAGE, "causeType"),
    /**
     * A migration failed to run; kind ENVIRONMENT (the cause holds the failure, often a database
     * one), keys {@code migration}, {@code direction} and
     * {@code phase}.
     */
    MIGRATION_FAILED(ErrorKind.ENVIRONMENT, "migration", "direction", "phase"),
    /**
     * A foreign key check found rows that break a constraint; kind DATA, keys {@code table},
     * {@code referencedTable} and {@code rowCount}.
     */
    FOREIGN_KEY_CHECK_FAILED(ErrorKind.DATA, "table", "referencedTable", "rowCount"),
    /** A table rebuild needs foreign keys switched off; kind USAGE, key {@code table}. */
    FOREIGN_KEYS_OFF_REQUIRED(ErrorKind.USAGE, "table"),
    /** Applied migrations differ from the migration files; kind USAGE, key {@code count}. */
    MIGRATION_CHECKSUM_MISMATCH(ErrorKind.USAGE, "count"),
    /** Applied migrations have no matching file; kind CONFIG, key {@code count}. */
    MIGRATIONS_MISSING(ErrorKind.CONFIG, "count"),
    /** A model was not found; kind DATA, keys {@code model} and {@code count}. */
    MODEL_NOT_FOUND(ErrorKind.DATA, "model", "count"),
    /** A query that expects one record found several; kind DATA, key {@code count}. */
    MULTIPLE_RECORDS_FOUND(ErrorKind.DATA, "count"),
    /** A relation name is not defined on the model; kind USAGE, keys {@code model} and {@code relation}. */
    RELATION_NOT_FOUND(ErrorKind.USAGE, "model", "relation"),
    /** A relation is defined in a way that cannot work; kind USAGE, key {@code model}. */
    INVALID_RELATION(ErrorKind.USAGE, "model"),
    /** A model class is not registered; kind USAGE, key {@code model}. */
    MODEL_NOT_REGISTERED(ErrorKind.USAGE, "model"),
    /** A relation was loaded lazily where that is forbidden; kind USAGE, keys {@code model} and {@code relation}. */
    LAZY_LOADING_VIOLATION(ErrorKind.USAGE, "model", "relation"),
    /**
     * Attributes were mass assigned that the model does not allow; kind USAGE, keys {@code model}
     * and {@code attributes}.
     */
    MASS_ASSIGNMENT(ErrorKind.USAGE, "model", "attributes"),
    /** A polymorphic relation names a model class that has no morph mapping; kind CONFIG, key {@code model}. */
    MORPH_NOT_MAPPED(ErrorKind.CONFIG, "model"),
    /** A value could not be written as JSON; kind USAGE, no context keys. */
    JSON_ENCODE_FAILED(ErrorKind.USAGE),
    /** A JSON text could not be read; kind DATA, no context keys. */
    JSON_DECODE_FAILED(ErrorKind.DATA),
    /** A cast could not be applied because of the caller's input; kind USAGE, keys {@code key} and {@code cast}. */
    CAST_FAILED(ErrorKind.USAGE, "key", "cast"),
    /** Stored data could not be read by its cast; kind DATA, keys {@code key} and {@code cast}. */
    CAST_DATA_UNREADABLE(ErrorKind.DATA, "key", "cast"),
    /**
     * The driver returned a result Diwan cannot use (wrong shape or type); kind INTERNAL, no context keys.
     */
    UNEXPECTED_DRIVER_RESULT(ErrorKind.INTERNAL),
    /** A column list is empty, has a blank or null name, or repeats a name; kind USAGE, no context keys. */
    INVALID_COLUMN_LIST(ErrorKind.USAGE),
    /** A decimal scale is negative; kind USAGE, keys {@code scale}. */
    INVALID_DECIMAL_SCALE(ErrorKind.USAGE, "scale"),
    /** An operator is not valid for the value, row-value or existence form; kind USAGE, no context keys. */
    INVALID_WHERE_OPERATOR(ErrorKind.USAGE),
    /** A list or subquery was given where one value is needed; kind USAGE, no context keys. */
    WHERE_VALUE_NOT_SCALAR(ErrorKind.USAGE),
    /** A day or month value is not a whole number; kind USAGE, no context keys. */
    INVALID_DATE_PART(ErrorKind.USAGE),
    /** A between clause did not get exactly two values; kind USAGE, keys {@code count}. */
    INVALID_BETWEEN_VALUES(ErrorKind.USAGE, "count"),
    /** A chunk size is below 1; kind USAGE, no context keys. */
    INVALID_CHUNK_SIZE(ErrorKind.USAGE),
    /** The operation needs an order by; kind USAGE, no context keys. */
    ORDER_BY_REQUIRED(ErrorKind.USAGE),
    /** The key column is missing in a chunk or keyset page result; kind USAGE, keys {@code column}. */
    KEY_COLUMN_MISSING(ErrorKind.USAGE, "column"),
    /** A cursor cannot hold a value of this type; kind USAGE, keys {@code type}. */
    UNSUPPORTED_CURSOR_VALUE(ErrorKind.USAGE, "type"),
    /** A cursor token text cannot be decoded; kind DATA, no context keys. */
    INVALID_CURSOR_TOKEN(ErrorKind.DATA),
    /** The JVM lacks UTF-8; kind ENVIRONMENT, no context keys. */
    UTF8_UNAVAILABLE(ErrorKind.ENVIRONMENT),
    /** A union or union part carries a row lock; kind USAGE, no context keys. */
    ROW_LOCK_IN_UNION(ErrorKind.USAGE),
    /** The where-group index is outside the where list; kind USAGE, keys {@code count}. */
    INVALID_WHERE_GROUP_INDEX(ErrorKind.USAGE, "count"),
    /** A write was started on a query with no table name; kind USAGE, no context keys. */
    WRITE_TABLE_REQUIRED(ErrorKind.USAGE),
    /** A column is neither a String nor an Expression; kind USAGE, keys {@code type}. */
    UNSUPPORTED_COLUMN_TYPE(ErrorKind.USAGE, "type"),
    /** Cursor pagination needs an order by a column; kind USAGE, no context keys. */
    CURSOR_ORDER_REQUIRED(ErrorKind.USAGE),
    /** The cursor was made for other order columns; kind USAGE, no context keys. */
    CURSOR_ORDER_MISMATCH(ErrorKind.USAGE),
    /** A cursor was built with no parameter; kind USAGE, no context keys. */
    EMPTY_CURSOR(ErrorKind.USAGE),
    /** The cursor has no parameter of that name; kind USAGE, keys {@code parameter}. */
    CURSOR_PARAMETER_NOT_FOUND(ErrorKind.USAGE, "parameter"),
    /** Grammar and connection use different table prefixes; kind CONFIG, no context keys. */
    TABLE_PREFIX_MISMATCH(ErrorKind.CONFIG),
    /** A table name is null or blank; kind USAGE, no context keys. */
    INVALID_TABLE_NAME(ErrorKind.USAGE),
    /**
     * The connection's database differs from the one the grammar/schema writes SQL for; kind CONFIG, keys
     * {@code expected}, {@code actual}.
     */
    DRIVER_MISMATCH(ErrorKind.CONFIG, "expected", "actual"),
    /** The grammar compiled no aggregate for an aggregate query; kind INTERNAL, no context keys. */
    AGGREGATE_NOT_COMPILED(ErrorKind.INTERNAL),
    /** A one-row insert did not compile; kind INTERNAL, no context keys. */
    INSERT_NOT_COMPILED(ErrorKind.INTERNAL),
    /** The grammar met a having, order or where type it has no case for; kind INTERNAL, keys {@code type}. */
    UNKNOWN_CLAUSE_TYPE(ErrorKind.INTERNAL, "type"),
    /** Insert rows are inconsistent (empty row mixed in, different columns); kind USAGE, no context keys. */
    INVALID_INSERT_ROWS(ErrorKind.USAGE),
    /** An update has no column; kind USAGE, no context keys. */
    EMPTY_UPDATE(ErrorKind.USAGE),
    /** Text with a NUL cannot be written as a SQL literal; kind USAGE, no context keys. */
    NUL_IN_STRING(ErrorKind.USAGE),
    /** A raw expression or raw subquery has no SQL; kind USAGE, no context keys. */
    EMPTY_RAW_SQL(ErrorKind.USAGE),
    /** The page or rows per page is below 1; kind USAGE, no context keys. */
    INVALID_PAGE(ErrorKind.USAGE),
    /** Order direction is not asc or desc; kind USAGE, no context keys. */
    INVALID_ORDER_DIRECTION(ErrorKind.USAGE),
    /** An alias is not of the form "name as alias"; kind USAGE, no context keys. */
    INVALID_ALIAS(ErrorKind.USAGE),
    /** An increment amount is not a finite standard number; kind USAGE, no context keys. */
    INVALID_INCREMENT_AMOUNT(ErrorKind.USAGE),
    /** A where value must be an integer and is not; kind USAGE, no context keys. */
    NOT_AN_INTEGER(ErrorKind.USAGE),
    /** Row-value columns and values differ in count; kind USAGE, no context keys. */
    ROW_VALUE_COUNT_MISMATCH(ErrorKind.USAGE),
    /** An upsert has no unique column or a row with no column; kind USAGE, no context keys. */
    INVALID_UPSERT(ErrorKind.USAGE),
    /** The search value is null; kind USAGE, no context keys. */
    SEARCH_VALUE_REQUIRED(ErrorKind.USAGE),
    /**
     * A table, column, index, collation, check or database name is blank or has illegal characters; kind
     * USAGE, no context keys.
     */
    INVALID_SCHEMA_NAME(ErrorKind.USAGE),
    /** A column has a bad type argument or an invalid modifier mix; kind USAGE, no context keys. */
    INVALID_COLUMN_DEFINITION(ErrorKind.USAGE),
    /** An index has a bad name, columns, expression or condition; kind USAGE, no context keys. */
    INVALID_INDEX_DEFINITION(ErrorKind.USAGE),
    /** A foreign key is declared incompletely or inconsistently; kind USAGE, no context keys. */
    INVALID_FOREIGN_KEY_DEFINITION(ErrorKind.USAGE),
    /** A check constraint has a bad rule or values; kind USAGE, no context keys. */
    INVALID_CHECK_DEFINITION(ErrorKind.USAGE),
    /**
     * A blueprint is invalid as a whole (no column, duplicate column, create-only or alter-only call
     * misused); kind USAGE, no context keys.
     */
    INVALID_BLUEPRINT(ErrorKind.USAGE),
    /**
     * A column, index, foreign key or blueprint was changed after it was used; kind USAGE, no context
     * keys.
     */
    DEFINITION_FROZEN(ErrorKind.USAGE),
    /**
     * A column cannot be dropped or changed because a key, index or foreign key uses it; kind USAGE, keys
     * {@code column}.
     */
    COLUMN_IN_USE(ErrorKind.USAGE, "column"),
    /** Foreign key enforcement was switched off inside a transaction; kind USAGE, no context keys. */
    FOREIGN_KEYS_TOGGLE_IN_TRANSACTION(ErrorKind.USAGE),
    /** A schema command reached the grammar malformed; kind INTERNAL, no context keys. */
    INTERNAL_SCHEMA_COMMAND(ErrorKind.INTERNAL),
    /** The runtime has no SHA-256; kind ENVIRONMENT, no context keys. */
    MISSING_DIGEST_ALGORITHM(ErrorKind.ENVIRONMENT),
    /** The repository keeps no checksums; kind USAGE, no context keys. */
    CHECKSUMS_UNSUPPORTED(ErrorKind.USAGE),
    /** A lock wait is out of range; kind USAGE, no context keys. */
    INVALID_LOCK_WAIT(ErrorKind.USAGE),
    /** This lock object is already held; kind USAGE, no context keys. */
    MIGRATION_LOCK_ALREADY_HELD(ErrorKind.USAGE),
    /** The lock file could not be taken; kind ENVIRONMENT, no context keys. */
    MIGRATION_LOCK_FAILED(ErrorKind.ENVIRONMENT),
    /** The wait for the lock was interrupted (interrupt flag stays set); kind ENVIRONMENT, no context keys. */
    MIGRATION_LOCK_INTERRUPTED(ErrorKind.ENVIRONMENT),
    /** The lock file could not be released; kind ENVIRONMENT, no context keys. */
    MIGRATION_LOCK_RELEASE_FAILED(ErrorKind.ENVIRONMENT),
    /** Another process held the lock past the wait; kind TRANSIENT, keys {@code waitMillis}. */
    MIGRATION_LOCK_TIMEOUT(ErrorKind.TRANSIENT, "waitMillis"),
    /**
     * The session no longer held the advisory lock at release (session ended or pool recycled it); kind
     * ENVIRONMENT, no context keys.
     */
    MIGRATION_LOCK_LOST(ErrorKind.ENVIRONMENT),
    /** Hint attached as suppressed: a pool may drop the lock session; kind CONFIG, no context keys. */
    MIGRATION_LOCK_POOL_HINT(ErrorKind.CONFIG),
    /** fresh() was called on a grouped migrator; kind USAGE, no context keys. */
    FRESH_REFUSED_WITH_GROUP(ErrorKind.USAGE),
    /** Rollback steps are below 1; kind USAGE, no context keys. */
    INVALID_STEPS(ErrorKind.USAGE),
    /** Migrations were started inside an open transaction; kind USAGE, no context keys. */
    MIGRATION_IN_TRANSACTION(ErrorKind.USAGE),
    /** A connection was added twice to the migrator; kind USAGE, keys {@code connection}. */
    DUPLICATE_CONNECTION_NAME(ErrorKind.USAGE, "connection"),
    /** Two migrations share a name; kind USAGE, keys {@code migration}. */
    DUPLICATE_MIGRATION_NAME(ErrorKind.USAGE, "migration"),
    /**
     * A migration names a connection the migrator lacks; kind USAGE, keys {@code migration}, {@code
     * connection}.
     */
    UNKNOWN_MIGRATION_CONNECTION(ErrorKind.USAGE, "migration", "connection"),
    /** A batch number is below 1; kind USAGE, no context keys. */
    INVALID_BATCH(ErrorKind.USAGE),
    /** The name is already recorded in another group; kind DATA, keys {@code migration}. */
    MIGRATION_ALREADY_RECORDED(ErrorKind.DATA, "migration"),
    /** The migrations table lacks a needed column; kind CONFIG, keys {@code table}, {@code column}. */
    MIGRATIONS_TABLE_OUTDATED(ErrorKind.CONFIG, "table", "column"),
    /** The migrations table holds an empty migration name; kind DATA, keys {@code table}. */
    MIGRATIONS_TABLE_UNREADABLE(ErrorKind.DATA, "table"),
    /** A migration name is blank, too long or has control characters; kind USAGE, no context keys. */
    INVALID_MIGRATION_NAME(ErrorKind.USAGE),
    /** The migrations table name breaks the pattern; kind USAGE, no context keys. */
    INVALID_MIGRATIONS_TABLE_NAME(ErrorKind.USAGE),
    /** The group name breaks the pattern; kind USAGE, no context keys. */
    INVALID_MIGRATION_GROUP_NAME(ErrorKind.USAGE),
    /** A migration declared a bad checksum; kind USAGE, keys {@code migration}. */
    INVALID_MIGRATION_CHECKSUM(ErrorKind.USAGE, "migration"),
    /**
     * The driver, grammar or connection cannot do the requested operation (cursor, lock wait,
     * isolation/read-only, JSON path, upsert, truncate cascade, change(), ...); kind USAGE, no context
     * keys.
     */
    UNSUPPORTED_BY_DRIVER(ErrorKind.USAGE),
    /**
     * The server version is too old (or unreadable) for the requested feature; kind USAGE, no context
     * keys.
     */
    UNSUPPORTED_SERVER_VERSION(ErrorKind.USAGE),
    /** Joined transactions exist only on the root connection; kind USAGE, no context keys. */
    JOINED_TRANSACTION_UNSUPPORTED(ErrorKind.USAGE),
    /** A cursor was asked for in pretend mode; kind USAGE, no context keys. */
    UNSUPPORTED_IN_PRETEND_MODE(ErrorKind.USAGE),
    /** beginTransaction was called on a session connection; kind USAGE, no context keys. */
    TRANSACTION_API_NOT_AVAILABLE_IN_SESSION(ErrorKind.USAGE),
    /**
     * The call needs an open transaction (row lock, lock wait, savepoint, end); kind USAGE, no context
     * keys.
     */
    TRANSACTION_REQUIRED(ErrorKind.USAGE),
    /** A one-pass cursor was iterated twice; kind USAGE, no context keys. */
    CURSOR_ALREADY_ITERATED(ErrorKind.USAGE),
    /** A cursor was used after close; kind USAGE, no context keys. */
    CURSOR_CLOSED(ErrorKind.USAGE),
    /** A second statement ran while a cursor is open; kind USAGE, no context keys. */
    CURSOR_ALREADY_OPEN(ErrorKind.USAGE),
    /** An Android cursor was used off its owner thread; kind USAGE, no context keys. */
    CURSOR_WRONG_THREAD(ErrorKind.USAGE),
    /**
     * A connection, scope, session or recorder was used after its callback ended; kind USAGE, no context
     * keys.
     */
    CALLBACK_CONNECTION_ENDED(ErrorKind.USAGE),
    /** The bindings list or array is null; kind USAGE, no context keys. */
    NULL_BINDINGS(ErrorKind.USAGE),
    /** A binding value has a type the driver cannot bind; kind USAGE, keys {@code bindingType}. */
    UNSUPPORTED_BINDING_TYPE(ErrorKind.USAGE, "bindingType"),
    /** Lock wait, isolation or read-only was set on a nested transaction; kind USAGE, no context keys. */
    TRANSACTION_SETTINGS_NOT_OUTERMOST(ErrorKind.USAGE),
    /** Settings changed in a transaction Diwan did not begin; kind USAGE, no context keys. */
    EXTERNAL_TRANSACTION_SETTINGS(ErrorKind.USAGE),
    /** The asked column is absent from the row; kind USAGE, keys {@code column}. */
    COLUMN_NOT_IN_ROW(ErrorKind.USAGE, "column"),
    /**
     * A row value is not the asked type; kind USAGE, keys {@code column}, {@code actualType}, {@code
     * expectedType}.
     */
    ROW_VALUE_TYPE_MISMATCH(ErrorKind.USAGE, "column", "actualType", "expectedType"),
    /** A concurrency failure had no driver cause; kind INTERNAL, no context keys. */
    CONCURRENCY_CAUSE_MISSING(ErrorKind.INTERNAL),
    /** A statement ran after a failed statement aborted the transaction; kind USAGE, no context keys. */
    TRANSACTION_ABORTED(ErrorKind.USAGE),
    /** The transaction can only roll back; kind USAGE, no context keys. */
    TRANSACTION_ROLLBACK_ONLY(ErrorKind.USAGE),
    /** afterCommit was used in an externally owned transaction; kind USAGE, no context keys. */
    AFTER_COMMIT_IN_EXTERNAL_TRANSACTION(ErrorKind.USAGE),
    /** A scope was begun while an inner one is open; kind USAGE, no context keys. */
    INNER_SCOPE_STILL_OPEN(ErrorKind.USAGE),
    /** The root connection was used inside its own transaction; kind USAGE, keys {@code connection}. */
    ROOT_CONNECTION_IN_TRANSACTION(ErrorKind.USAGE, "connection"),
    /** The thread already has a bound transaction; kind USAGE, keys {@code connection}. */
    TRANSACTION_ALREADY_BOUND(ErrorKind.USAGE, "connection"),
    /** A transaction was begun while one is open; kind USAGE, no context keys. */
    TRANSACTION_ALREADY_ACTIVE(ErrorKind.USAGE),
    /** The session is inside a transaction Diwan does not own; kind USAGE, no context keys. */
    EXTERNAL_TRANSACTION_ACTIVE(ErrorKind.USAGE),
    /** Raw SQL left a transaction that would not end within the bound; kind USAGE, keys {@code attempts}. */
    EXTERNAL_TRANSACTION_NOT_ENDED(ErrorKind.USAGE, "attempts"),
    /** A transaction was ended off its owner thread; kind USAGE, no context keys. */
    TRANSACTION_WRONG_THREAD(ErrorKind.USAGE),
    /** A session was used after close; kind USAGE, no context keys. */
    SESSION_CLOSED(ErrorKind.USAGE),
    /** A savepoint name fails the format; kind USAGE, no context keys. */
    INVALID_SAVEPOINT_NAME(ErrorKind.USAGE),
    /** A savepoint name is already used; kind USAGE, keys {@code savepoint}. */
    SAVEPOINT_ALREADY_EXISTS(ErrorKind.USAGE, "savepoint"),
    /** No savepoint of that name; kind USAGE, keys {@code savepoint}. */
    SAVEPOINT_NOT_FOUND(ErrorKind.USAGE, "savepoint"),
    /** An isolation level has no mapping; kind INTERNAL, no context keys. */
    UNHANDLED_ISOLATION_LEVEL(ErrorKind.INTERNAL),
    /** A checked throwable reached the end of a transaction; kind INTERNAL, no context keys. */
    UNEXPECTED_CHECKED_FAILURE(ErrorKind.INTERNAL),
    /** The connection name is not configured or registered; kind USAGE, keys {@code connection}. */
    UNKNOWN_CONNECTION(ErrorKind.USAGE, "connection"),
    /** A connection name is blank; kind USAGE, no context keys. */
    INVALID_CONNECTION_NAME(ErrorKind.USAGE),
    /** An event transaction level is out of range; kind USAGE, no context keys. */
    INVALID_TRANSACTION_LEVEL(ErrorKind.USAGE),
    /** An event duration is negative; kind USAGE, no context keys. */
    INVALID_DURATION(ErrorKind.USAGE),
    /** The query log limit is below 1; kind USAGE, no context keys. */
    INVALID_QUERY_LOG_LIMIT(ErrorKind.USAGE),
    /** A switch met an unknown transaction phase; kind INTERNAL, no context keys. */
    UNHANDLED_TRANSACTION_PHASE(ErrorKind.INTERNAL),
    /** The builder's driver source was set twice; kind USAGE, no context keys. */
    DRIVER_SOURCE_ALREADY_SET(ErrorKind.USAGE),
    /** The table prefix has illegal characters; kind USAGE, no context keys. */
    INVALID_TABLE_PREFIX(ErrorKind.USAGE),
    /** The builder has no name; kind USAGE, no context keys. */
    CONNECTION_NAME_REQUIRED(ErrorKind.USAGE),
    /** The builder has no driver source; kind USAGE, no context keys. */
    DRIVER_SOURCE_REQUIRED(ErrorKind.USAGE),
    /** An attempt count is out of range; kind USAGE, no context keys. */
    INVALID_ATTEMPTS(ErrorKind.USAGE),
    /** Seeders call each other in a cycle; kind USAGE, keys {@code seeder}. */
    SEEDER_CYCLE(ErrorKind.USAGE, "seeder"),
    /** A required config key is absent; kind CONFIG, keys {@code key}. */
    MISSING_CONFIG_KEY(ErrorKind.CONFIG, "key"),
    /** An instant cannot be stored at microsecond precision; kind USAGE, no context keys. */
    INSTANT_NOT_REPRESENTABLE(ErrorKind.USAGE),
    /** A stored value is not an instant; kind DATA, no context keys. */
    INSTANT_DATA_UNREADABLE(ErrorKind.DATA),
    /** NaN or infinity was bound; kind USAGE, no context keys. */
    NON_FINITE_BINDING(ErrorKind.USAGE),
    /** A date is outside years 0000-9999; kind USAGE, no context keys. */
    DATE_NOT_REPRESENTABLE(ErrorKind.USAGE),
    /** No connector is registered for the connection's driver; kind CONFIG, keys {@code connection}. */
    NO_CONNECTOR_REGISTERED(ErrorKind.CONFIG, "connection"),
    /** The manager was used after close; kind USAGE, no context keys. */
    MANAGER_CLOSED(ErrorKind.USAGE),
    /** A driver was registered twice; kind USAGE, keys {@code driver}. */
    DRIVER_ALREADY_REGISTERED(ErrorKind.USAGE, "driver"),
    /** A data source was registered twice; kind USAGE, keys {@code connection}. */
    DATA_SOURCE_ALREADY_REGISTERED(ErrorKind.USAGE, "connection"),
    /** A listener asked for the connection while it was being built; kind USAGE, keys {@code connection}. */
    CONNECTION_REQUESTED_WHILE_BUILDING(ErrorKind.USAGE, "connection"),
    /** The data source supplier returned null; kind CONFIG, keys {@code connection}. */
    DATA_SOURCE_SUPPLIER_RETURNED_NULL(ErrorKind.CONFIG, "connection"),
    /** Closing the data source failed; kind ENVIRONMENT, keys {@code connection}. */
    DATA_SOURCE_CLOSE_FAILED(ErrorKind.ENVIRONMENT, "connection"),
    /** search_path names no existing schema; kind CONFIG, no context keys. */
    SEARCH_PATH_EMPTY(ErrorKind.CONFIG),
    /**
     * An insert with RETURNING gave no row or no key column (also when the connection only pretends); kind
     * INTERNAL, no context keys.
     */
    INSERT_RETURNING_MISSING(ErrorKind.INTERNAL),
    /** A file operation was asked for an in-memory database; kind USAGE, no context keys. */
    IN_MEMORY_DATABASE_HAS_NO_FILE(ErrorKind.USAGE),
    /** The template database file does not exist; kind USAGE, no context keys. */
    TEMPLATE_FILE_NOT_FOUND(ErrorKind.USAGE),
    /** The text is not a valid file path; kind USAGE, no context keys. */
    INVALID_FILE_PATH(ErrorKind.USAGE),
    /**
     * Foreign key enforcement could not be switched back on; the connection was discarded; kind
     * ENVIRONMENT, no context keys.
     */
    FOREIGN_KEYS_RESTORE_FAILED(ErrorKind.ENVIRONMENT),
    /** An auto-increment column is already the primary key; kind USAGE, keys {@code table}. */
    AUTO_INCREMENT_PRIMARY_KEY_CONFLICT(ErrorKind.USAGE, "table"),
    /** A RAW column has no SQL; kind INTERNAL, no context keys. */
    RAW_COLUMN_WITHOUT_DEFINITION(ErrorKind.INTERNAL),
    /**
     * A SQLite table rebuild cannot carry or rewrite this part of the table (temporary table, raw column,
     * expression index, unnamed FK drop, column named in check/index/FK); kind USAGE, keys {@code table}.
     */
    UNSUPPORTED_SCHEMA_CHANGE(ErrorKind.USAGE, "table"),
    /** The table to change does not exist (often a pretend run); kind USAGE, keys {@code table}. */
    TABLE_NOT_FOUND(ErrorKind.USAGE, "table"),
    /** The column name is taken; kind USAGE, keys {@code table}, {@code column}. */
    COLUMN_ALREADY_EXISTS(ErrorKind.USAGE, "table", "column"),
    /** The column does not exist; kind USAGE, keys {@code table}, {@code column}. */
    COLUMN_NOT_FOUND(ErrorKind.USAGE, "table", "column"),
    /** An auto-increment column cannot be changed; kind USAGE, keys {@code table}, {@code column}. */
    AUTO_INCREMENT_COLUMN_LOCKED(ErrorKind.USAGE, "table", "column"),
    /** The check name is used; kind USAGE, keys {@code table}. */
    CHECK_ALREADY_EXISTS(ErrorKind.USAGE, "table"),
    /** No such check; kind USAGE, keys {@code table}. */
    CHECK_NOT_FOUND(ErrorKind.USAGE, "table"),
    /** The table already has a primary key; kind USAGE, keys {@code table}. */
    PRIMARY_KEY_ALREADY_EXISTS(ErrorKind.USAGE, "table"),
    /** The table has no primary key; kind USAGE, keys {@code table}. */
    PRIMARY_KEY_NOT_FOUND(ErrorKind.USAGE, "table"),
    /** No foreign key on those columns; kind USAGE, keys {@code table}. */
    FOREIGN_KEY_NOT_FOUND(ErrorKind.USAGE, "table"),
    /** No such index; kind USAGE, keys {@code table}. */
    INDEX_NOT_FOUND(ErrorKind.USAGE, "table"),
    /** Stored table SQL has a shape the parser cannot read; kind INTERNAL, no context keys. */
    MALFORMED_TABLE_DEFINITION(ErrorKind.INTERNAL),
    /** A timeout is negative; kind USAGE, no context keys. */
    INVALID_TIMEOUT(ErrorKind.USAGE),
    /** A test option does not fit the chosen refresh mode or driver; kind USAGE, no context keys. */
    OPTION_NOT_APPLICABLE(ErrorKind.USAGE),
    /** The mode or option cannot run tests in parallel; kind USAGE, no context keys. */
    PARALLEL_RUN_UNSUPPORTED(ErrorKind.USAGE),
    /** A connection was migrated with a different migration list; kind USAGE, keys {@code connection}. */
    MIGRATION_LIST_CONFLICT(ErrorKind.USAGE, "connection"),
    /** A template was set up with other options; kind USAGE, keys {@code template}. */
    TEMPLATE_OPTIONS_CONFLICT(ErrorKind.USAGE, "template"),
    /** Template mode on in-memory SQLite needs a directory; kind USAGE, no context keys. */
    TEMPLATE_DIRECTORY_REQUIRED(ErrorKind.USAGE),
    /** Template mode does not support this driver; kind USAGE, keys {@code driver}. */
    TEMPLATE_DRIVER_UNSUPPORTED(ErrorKind.USAGE, "driver"),
    /** A copy number is negative; kind USAGE, no context keys. */
    INVALID_COPY_NUMBER(ErrorKind.USAGE),
    /** A run id has the wrong shape; kind USAGE, no context keys. */
    INVALID_RUN_ID(ErrorKind.USAGE),
    /** A generated database name failed the safety check; kind INTERNAL, no context keys. */
    UNSAFE_DATABASE_NAME(ErrorKind.INTERNAL),
    /** perDatabase returned null; kind USAGE, keys {@code database}. */
    PER_DATABASE_RETURNED_NULL(ErrorKind.USAGE, "database"),
    /** perDatabase did not open the given path; kind USAGE, no context keys. */
    PER_DATABASE_WRONG_PATH(ErrorKind.USAGE),
    /** A copy is not in the template directory; kind USAGE, no context keys. */
    COPY_OUTSIDE_TEMPLATE_DIRECTORY(ErrorKind.USAGE),
    /** A template file or directory step failed on disk; kind ENVIRONMENT, no context keys. */
    TEMPLATE_FILE_FAILED(ErrorKind.ENVIRONMENT),
    /** The run lock file could not be held or released; kind ENVIRONMENT, no context keys. */
    TEMPLATE_LOCK_FAILED(ErrorKind.ENVIRONMENT),
    /** The PostgreSQL role lacks CREATEDB; kind CONFIG, no context keys. */
    ROLE_CANNOT_CREATE_DATABASE(ErrorKind.CONFIG),
    /** A session is open on the template database; kind USAGE, no context keys. */
    TEMPLATE_IN_USE(ErrorKind.USAGE),
    /**
     * The thread was interrupted while waiting for a database (flag restored); kind ENVIRONMENT, no context
     * keys.
     */
    WAIT_INTERRUPTED(ErrorKind.ENVIRONMENT),
    /** An assertion got no values to compare; kind USAGE, no context keys. */
    EMPTY_COMPARISON_VALUES(ErrorKind.USAGE),
    /** No manager was opened on the copy; kind USAGE, no context keys. */
    TEST_MANAGER_NOT_OPENED(ErrorKind.USAGE),
    /** A CompositeKey has no value or a null value; kind USAGE, no context keys. */
    INVALID_COMPOSITE_KEY(ErrorKind.USAGE),
    /** A single-key API was used on a composite-key model; kind USAGE, keys {@code model}. */
    MODEL_HAS_COMPOSITE_KEY(ErrorKind.USAGE, "model"),
    /**
     * A feature needing one key column was used on a multi-column relation; kind USAGE, keys {@code
     * model}, {@code relation}.
     */
    RELATION_USES_COMPOSITE_KEY(ErrorKind.USAGE, "model", "relation"),
    /** A key column has no value on insert or key read; kind USAGE, keys {@code model}. */
    COMPOSITE_KEY_VALUE_MISSING(ErrorKind.USAGE, "model"),
    /** The key passed has the wrong shape for the model; kind USAGE, keys {@code model}. */
    KEY_SHAPE_MISMATCH(ErrorKind.USAGE, "model"),
    /** The model's key columns are declared wrongly; kind USAGE, keys {@code model}. */
    INVALID_KEY_DECLARATION(ErrorKind.USAGE, "model"),
    /** A key or constraint query would exceed the per-query binding limit; kind DATA, no context keys. */
    QUERY_BINDING_LIMIT_EXCEEDED(ErrorKind.DATA),
    /** A limit/offset cannot apply because the keys need several queries; kind USAGE, keys {@code count}. */
    LIMIT_SPANS_QUERIES(ErrorKind.USAGE, "count"),
    /** find or findSole got more than one key; kind USAGE, no context keys. */
    SINGLE_KEY_REQUIRED(ErrorKind.USAGE),
    /**
     * The constructor given to ModelQuery.of returned null or a wrong type; kind USAGE, keys {@code
     * model}.
     */
    MODEL_FACTORY_MISMATCH(ErrorKind.USAGE, "model"),
    /**
     * A soft-delete operation was used on a model that does not soft-delete; kind USAGE, keys {@code
     * model}.
     */
    SOFT_DELETES_NOT_ENABLED(ErrorKind.USAGE, "model"),
    /** The deleted-at column is null or blank; kind USAGE, keys {@code model}. */
    INVALID_SOFT_DELETE_COLUMN(ErrorKind.USAGE, "model"),
    /**
     * A global scope has a blank or unstable name or changed more than clauses; kind USAGE, no context
     * keys.
     */
    INVALID_GLOBAL_SCOPE(ErrorKind.USAGE),
    /** An internal access or event state Diwan did not expect; kind INTERNAL, no context keys. */
    INVARIANT_BROKEN(ErrorKind.INTERNAL),
    /** A unique id was asked from a model that generates none; kind USAGE, no context keys. */
    UNIQUE_ID_NOT_ENABLED(ErrorKind.USAGE),
    /** An operation needs a primary key the model lacks; kind USAGE, keys {@code model}. */
    NO_PRIMARY_KEY(ErrorKind.USAGE, "model"),
    /** A model with no attributes and no key was inserted; kind USAGE, keys {@code model}. */
    EMPTY_INSERT(ErrorKind.USAGE, "model"),
    /** The operation needs a saved model; kind USAGE, keys {@code model}. */
    MODEL_NOT_PERSISTED(ErrorKind.USAGE, "model"),
    /** No connection is bound or installed for the model; kind CONFIG, keys {@code model}. */
    NO_CONNECTION_FOR_MODEL(ErrorKind.CONFIG, "model"),
    /** A write operation was called on a read-through resolver; kind USAGE, no context keys. */
    RESOLVER_READ_ONLY(ErrorKind.USAGE),
    /** A stored number is outside int range; kind DATA, no context keys. */
    ATTRIBUTE_OUT_OF_RANGE(ErrorKind.DATA),
    /**
     * After-commit listeners cannot run on an externally owned transaction; kind USAGE, keys {@code
     * model}.
     */
    AFTER_COMMIT_UNAVAILABLE(ErrorKind.USAGE, "model"),
    /** The event cannot wait for commit; kind USAGE, keys {@code event}. */
    AFTER_COMMIT_EVENT_UNSUPPORTED(ErrorKind.USAGE, "event"),
    /** A relation was read before it was loaded; kind USAGE, keys {@code model}, {@code relation}. */
    RELATION_NOT_LOADED(ErrorKind.USAGE, "model", "relation"),
    /** A relation value is not a model, a model collection or null; kind USAGE, no context keys. */
    INVALID_RELATION_VALUE(ErrorKind.USAGE),
    /** An appended attribute has no accessor; kind USAGE, keys {@code model}. */
    APPEND_ACCESSOR_MISSING(ErrorKind.USAGE, "model"),
    /** foreignIdFor got a key type it does not support; kind USAGE, keys {@code model}. */
    UNSUPPORTED_KEY_TYPE(ErrorKind.USAGE, "model"),
    /** Eager loading was combined with cursor(); kind USAGE, no context keys. */
    CURSOR_EAGER_LOAD_UNSUPPORTED(ErrorKind.USAGE),
    /** An eager-load path lists an empty column; kind USAGE, no context keys. */
    INVALID_EAGER_LOAD_PATH(ErrorKind.USAGE),
    /** A factory save was stopped by a hook or stored no row; kind DATA, keys {@code model}. */
    FACTORY_SAVE_FAILED(ErrorKind.DATA, "model"),
    /** A factory call used a relation of the wrong kind; kind USAGE, keys {@code model}, {@code relation}. */
    RELATION_TYPE_MISMATCH(ErrorKind.USAGE, "model", "relation"),
    /** raw() was used where a related model must be created; kind USAGE, no context keys. */
    RAW_CANNOT_CREATE_RELATED(ErrorKind.USAGE),
    /**
     * An attribute value function did not accept the attribute map; kind USAGE, keys {@code model}, {@code
     * attribute}.
     */
    INVALID_FACTORY_ATTRIBUTE(ErrorKind.USAGE, "model", "attribute"),
    /** Factories create each other beyond the depth limit; kind USAGE, keys {@code limit}. */
    FACTORY_RECURSION_LIMIT(ErrorKind.USAGE, "limit"),
    /** A factory helper got an empty list or sequence; kind USAGE, no context keys. */
    EMPTY_FACTORY_INPUT(ErrorKind.USAGE),
    /** A crossJoin result exceeds the largest sequence; kind USAGE, no context keys. */
    SEQUENCE_TOO_LARGE(ErrorKind.USAGE),
    /** A model needed as a key source has no key value; kind USAGE, keys {@code model}. */
    MODEL_KEY_MISSING(ErrorKind.USAGE, "model"),
    /**
     * Models of the wrong class were given to a relation or loader; kind USAGE, keys {@code
     * expectedModel}, {@code actualModel}.
     */
    MODEL_CLASS_MISMATCH(ErrorKind.USAGE, "expectedModel", "actualModel"),
    /** A relation option was set after its query was built; kind USAGE, keys {@code model}. */
    RELATION_QUERY_ALREADY_BUILT(ErrorKind.USAGE, "model"),
    /** The ofMany alias is blank; kind USAGE, no context keys. */
    INVALID_OFMANY_ALIAS(ErrorKind.USAGE),
    /** ofMany has no column or a non-plain column; kind USAGE, no context keys. */
    INVALID_OFMANY_COLUMNS(ErrorKind.USAGE),
    /** The ofMany aggregate is not MIN or MAX; kind USAGE, no context keys. */
    INVALID_OFMANY_AGGREGATE(ErrorKind.USAGE),
    /** A key-list relation has fewer than 2 pairs; kind USAGE, no context keys. */
    RELATION_KEY_LIST_TOO_SHORT(ErrorKind.USAGE),
    /** associate(Object) got a model instead of a key; kind USAGE, no context keys. */
    ASSOCIATE_KEY_EXPECTED(ErrorKind.USAGE),
    /** An existence constraint uses groupBy/having/distinct/union; kind USAGE, no context keys. */
    UNSUPPORTED_RELATION_CONSTRAINT(ErrorKind.USAGE),
    /** The aggregate function name is not known; kind USAGE, keys {@code model}. */
    UNKNOWN_AGGREGATE_FUNCTION(ErrorKind.USAGE, "model"),
    /** The aggregate column is not a String or Expression; kind USAGE, no context keys. */
    INVALID_AGGREGATE_COLUMN(ErrorKind.USAGE),
    /**
     * A whereMorphedTo target is not a model, class, alias or collection of models; kind USAGE, no context
     * keys.
     */
    INVALID_MORPH_TARGET(ErrorKind.USAGE),
    /** A collection of models given to a filter is empty; kind USAGE, no context keys. */
    EMPTY_MODEL_COLLECTION(ErrorKind.USAGE),
    /** A morph query got a relation path, not one name; kind USAGE, no context keys. */
    INVALID_RELATION_NAME(ErrorKind.USAGE),
    /** A morph type is not a model class or alias; kind USAGE, no context keys. */
    INVALID_MORPH_TYPE(ErrorKind.USAGE),
    /** A morph alias or name is null or empty; kind USAGE, no context keys. */
    INVALID_MORPH_ALIAS(ErrorKind.USAGE),
    /** An alias or class is already bound in the morph map; kind USAGE, no context keys. */
    MORPH_ALIAS_CONFLICT(ErrorKind.USAGE),
    /**
     * A model key is not an integer where one is required; kind USAGE, keys {@code model}, {@code
     * relation}.
     */
    INVALID_RELATION_KEY_TYPE(ErrorKind.USAGE, "model", "relation"),
    /** A pivot column name holds a dot; kind USAGE, no context keys. */
    INVALID_PIVOT_COLUMN(ErrorKind.USAGE),
    /** A pivot column value is null; kind USAGE, no context keys. */
    INVALID_PIVOT_VALUE(ErrorKind.USAGE),
    /**
     * A pivot row sets the morph-type column to another value than the relation's; kind USAGE, no context
     * keys.
     */
    PIVOT_MORPH_TYPE_CONFLICT(ErrorKind.USAGE),
    /** The pivot accessor name is empty; kind USAGE, no context keys. */
    INVALID_PIVOT_ACCESSOR(ErrorKind.USAGE),
    /** The pivot class does not extend MorphPivot; kind USAGE, keys {@code pivotClass}. */
    INVALID_PIVOT_CLASS(ErrorKind.USAGE, "pivotClass"),
    /**
     * Pivot attributes are not maps, differ between rows or do not match the record count; kind USAGE, no
     * context keys.
     */
    INVALID_PIVOT_ATTRIBUTES(ErrorKind.USAGE),
    /** A pivot id is null; kind USAGE, no context keys. */
    INVALID_PIVOT_ID(ErrorKind.USAGE),
    /** A pivot clause kind has no handler; kind INTERNAL, no context keys. */
    UNHANDLED_PIVOT_CLAUSE(ErrorKind.INTERNAL),
    /** morphTo has no single owner table for existence queries; kind USAGE, no context keys. */
    UNSUPPORTED_MORPH_TO_EXISTENCE(ErrorKind.USAGE),
    /** A through result has no recorded key; kind USAGE, no context keys. */
    THROUGH_KEY_NOT_RECORDED(ErrorKind.USAGE),
    /** Related and through table are the same; kind USAGE, keys {@code model}. */
    INVALID_THROUGH_MODEL(ErrorKind.USAGE, "model"),
    /** An eager constraint sets limit/offset, which cuts across parents; kind USAGE, keys {@code model}. */
    LIMIT_IN_EAGER_CONSTRAINT(ErrorKind.USAGE, "model"),
    /** cursorPaginate ordered by a column the cursor cannot read; kind USAGE, keys {@code model}. */
    UNSUPPORTED_CURSOR_ORDER(ErrorKind.USAGE, "model"),
    /** The relation name is already in the relation map; kind USAGE, keys {@code model}, {@code relation}. */
    DUPLICATE_RELATION(ErrorKind.USAGE, "model", "relation"),
    /** A cast spec, factory argument or enum is not valid; kind USAGE, no context keys. */
    INVALID_CAST_DEFINITION(ErrorKind.USAGE),
    /**
     * The model supplies no encrypter or hasher the cast needs; kind CONFIG, keys {@code key}, {@code
     * cast}.
     */
    CAST_HOOK_MISSING(ErrorKind.CONFIG, "key", "cast"),
    /** An unresolved cast spec was used before Casts.resolve; kind USAGE, no context keys. */
    CAST_NOT_RESOLVED(ErrorKind.USAGE),
    /**
     * A UUID or ULID given to the byte helper is null, malformed or the wrong size; kind USAGE, no context
     * keys.
     */
    INVALID_BINARY_ID(ErrorKind.USAGE),
    /** A raw value cannot be read as a number, boolean or moment; kind DATA, no context keys. */
    VALUE_NOT_CONVERTIBLE(ErrorKind.DATA),
    /** A CastColumns map is empty or has an empty column name; kind USAGE, no context keys. */
    INVALID_CAST_COLUMNS(ErrorKind.USAGE),
    /**
     * A row value does not fit the type it is read as, such as a number past the long range; kind DATA,
     * keys {@code column}, {@code expectedType}.
     */
    ROW_VALUE_OUT_OF_RANGE(ErrorKind.DATA, "column", "expectedType"),
    /** A config file, stream or resource could not be read; kind ENVIRONMENT, no context keys. */
    CONFIG_READ_FAILED(ErrorKind.ENVIRONMENT),
    /** A SQLite database file could not be created or deleted; kind ENVIRONMENT, no context keys. */
    DATABASE_FILE_FAILED(ErrorKind.ENVIRONMENT),
    /**
     * A value bound against a model date column cannot be put in the column's stored form for that
     * use: a value finer than the stored form compared with {@code =}, {@code <>}, {@code in} or
     * {@code not in}, a range on a date pattern that does not sort as text, or a number the column
     * does not store; kind USAGE, keys model, column.
     */
    DATE_VALUE_NOT_STORABLE(ErrorKind.USAGE, "model", "column");

    private static final String NAMESPACE = "diwan.database";

    private final ErrorKind kind;
    private final Set<String> contextKeys;

    DiwanDatabaseErrorCode(ErrorKind kind, String... keys) {
        this.kind = kind;
        this.contextKeys = Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(keys)));
    }

    @Override
    public String namespace() {
        return NAMESPACE;
    }

    /**
     * Returns the constant name of this code.
     *
     * @return the constant name; never null
     */
    @Override
    public String caseName() {
        return name();
    }

    @Override
    public ErrorKind kind() {
        return kind;
    }

    @Override
    public Set<String> contextKeys() {
        return contextKeys;
    }
}
