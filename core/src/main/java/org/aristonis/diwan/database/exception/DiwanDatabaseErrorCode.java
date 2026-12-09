// --- about start ---
// desc: The error codes of diwan-database, in the diwan.database namespace.
// outline: namespace, caseName, kind, contextKeys, driverCode
// --- about end ---
package org.aristonis.diwan.database.exception;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.aristonis.diwan.contracts.error.DiwanCoreErrorCode;
import org.aristonis.diwan.contracts.error.ErrorCode;
import org.aristonis.diwan.contracts.error.ErrorKind;

/**
 * The error codes of diwan-database, in the {@code diwan.database} namespace.
 *
 * <p>A code that has shipped never changes or goes away, and new codes are added at the end. The
 * eight driver codes ({@code UNIQUE_VIOLATION} to {@code QUERY_CANCELLED}) each stand for one
 * {@code DWN-} code of {@link DiwanError} and return it from {@link #driverCode()}; a driver failure
 * that has no such code reports {@code diwan.core.UNKNOWN} instead.
 *
 * <p>The list grows with each release, so a {@code switch} over it needs a default branch.
 */
public enum DiwanDatabaseErrorCode implements ErrorCode {

    /** The configuration is not valid; kind CONFIG, no context keys. */
    INVALID_CONFIG(ErrorKind.CONFIG, null),
    /** A query that must select one column selected several; kind USAGE, no context keys. */
    MULTIPLE_COLUMNS_SELECTED(ErrorKind.USAGE, null),
    /** A listener threw while an event was dispatched; kind USAGE, key {@code causeType}. */
    LISTENER_FAILED(ErrorKind.USAGE, null, "causeType"),
    /**
     * A migration failed to run; kind ENVIRONMENT (the cause holds the failure, often a database
     * one), keys {@code migration}, {@code direction} and
     * {@code phase}.
     */
    MIGRATION_FAILED(ErrorKind.ENVIRONMENT, null, "migration", "direction", "phase"),
    /**
     * A foreign key check found rows that break a constraint; kind DATA, keys {@code table},
     * {@code referencedTable} and {@code rowCount}.
     */
    FOREIGN_KEY_CHECK_FAILED(ErrorKind.DATA, null, "table", "referencedTable", "rowCount"),
    /** A table rebuild needs foreign keys switched off; kind USAGE, key {@code table}. */
    FOREIGN_KEYS_OFF_REQUIRED(ErrorKind.USAGE, null, "table"),
    /** Applied migrations differ from the migration files; kind USAGE, key {@code count}. */
    MIGRATION_CHECKSUM_MISMATCH(ErrorKind.USAGE, null, "count"),
    /** Applied migrations have no matching file; kind CONFIG, key {@code count}. */
    MIGRATIONS_MISSING(ErrorKind.CONFIG, null, "count"),
    /** A model was not found; kind DATA, keys {@code model} and {@code count}. */
    MODEL_NOT_FOUND(ErrorKind.DATA, null, "model", "count"),
    /** A query that expects one record found several; kind DATA, key {@code count}. */
    MULTIPLE_RECORDS_FOUND(ErrorKind.DATA, null, "count"),
    /** A relation name is not defined on the model; kind USAGE, keys {@code model} and {@code relation}. */
    RELATION_NOT_FOUND(ErrorKind.USAGE, null, "model", "relation"),
    /** A relation is defined in a way that cannot work; kind USAGE, key {@code model}. */
    INVALID_RELATION(ErrorKind.USAGE, null, "model"),
    /** A model class is not registered; kind USAGE, key {@code model}. */
    MODEL_NOT_REGISTERED(ErrorKind.USAGE, null, "model"),
    /** A relation was loaded lazily where that is forbidden; kind USAGE, keys {@code model} and {@code relation}. */
    LAZY_LOADING_VIOLATION(ErrorKind.USAGE, null, "model", "relation"),
    /**
     * Attributes were mass assigned that the model does not allow; kind USAGE, keys {@code model}
     * and {@code attributes}.
     */
    MASS_ASSIGNMENT(ErrorKind.USAGE, null, "model", "attributes"),
    /** A polymorphic relation names a model class that has no morph mapping; kind CONFIG, key {@code model}. */
    MORPH_NOT_MAPPED(ErrorKind.CONFIG, null, "model"),
    /** A value could not be written as JSON; kind USAGE, no context keys. */
    JSON_ENCODE_FAILED(ErrorKind.USAGE, null),
    /** A JSON text could not be read; kind DATA, no context keys. */
    JSON_DECODE_FAILED(ErrorKind.DATA, null),
    /** A cast could not be applied because of the caller's input; kind USAGE, keys {@code key} and {@code cast}. */
    CAST_FAILED(ErrorKind.USAGE, null, "key", "cast"),
    /** Stored data could not be read by its cast; kind DATA, keys {@code key} and {@code cast}. */
    CAST_DATA_UNREADABLE(ErrorKind.DATA, null, "key", "cast"),
    /** A unique constraint was violated; kind DATA, no context keys, driver code {@code DWN-CST-0001}. */
    UNIQUE_VIOLATION(ErrorKind.DATA, "DWN-CST-0001"),
    /** A foreign key constraint was violated; kind DATA, no context keys, driver code {@code DWN-CST-0002}. */
    FOREIGN_KEY_VIOLATION(ErrorKind.DATA, "DWN-CST-0002"),
    /** A check constraint was violated; kind DATA, no context keys, driver code {@code DWN-CST-0003}. */
    CHECK_VIOLATION(ErrorKind.DATA, "DWN-CST-0003"),
    /** A not-null constraint was violated; kind DATA, no context keys, driver code {@code DWN-CST-0004}. */
    NOT_NULL_VIOLATION(ErrorKind.DATA, "DWN-CST-0004"),
    /**
     * A deadlock or serialization failure; kind TRANSIENT, no context keys, driver code
     * {@code DWN-TXN-0001}.
     */
    CONCURRENCY_FAILURE(ErrorKind.TRANSIENT, "DWN-TXN-0001"),
    /**
     * A commit was sent and its outcome is unknown; kind ENVIRONMENT, no context keys, driver code
     * {@code DWN-TXN-0003}.
     */
    COMMIT_OUTCOME_UNKNOWN(ErrorKind.ENVIRONMENT, "DWN-TXN-0003"),
    /** The connection to the database was lost; kind TRANSIENT, no context keys, driver code {@code DWN-CNX-0001}. */
    CONNECTION_LOST(ErrorKind.TRANSIENT, "DWN-CNX-0001"),
    /**
     * The database cancelled a query, after a timeout or a cancel request; kind USAGE (not retried
     * on its own), no context keys, driver code {@code DWN-QRY-0001}.
     */
    QUERY_CANCELLED(ErrorKind.USAGE, "DWN-QRY-0001"),
    /**
     * The driver returned a result Diwan cannot use (wrong shape or type); kind INTERNAL, no context keys.
     */
    UNEXPECTED_DRIVER_RESULT(ErrorKind.INTERNAL, null),
    /** A column list is empty, has a blank or null name, or repeats a name; kind USAGE, no context keys. */
    INVALID_COLUMN_LIST(ErrorKind.USAGE, null),
    /** A decimal scale is negative; kind USAGE, keys {@code scale}. */
    INVALID_DECIMAL_SCALE(ErrorKind.USAGE, null, "scale"),
    /** An operator is not valid for the value, row-value or existence form; kind USAGE, no context keys. */
    INVALID_WHERE_OPERATOR(ErrorKind.USAGE, null),
    /** A list or subquery was given where one value is needed; kind USAGE, no context keys. */
    WHERE_VALUE_NOT_SCALAR(ErrorKind.USAGE, null),
    /** A day or month value is not a whole number; kind USAGE, no context keys. */
    INVALID_DATE_PART(ErrorKind.USAGE, null),
    /** A between clause did not get exactly two values; kind USAGE, keys {@code count}. */
    INVALID_BETWEEN_VALUES(ErrorKind.USAGE, null, "count"),
    /** A chunk size is below 1; kind USAGE, no context keys. */
    INVALID_CHUNK_SIZE(ErrorKind.USAGE, null),
    /** The operation needs an order by; kind USAGE, no context keys. */
    ORDER_BY_REQUIRED(ErrorKind.USAGE, null),
    /** The key column is missing in a chunk or keyset page result; kind USAGE, keys {@code column}. */
    KEY_COLUMN_MISSING(ErrorKind.USAGE, null, "column"),
    /** A cursor cannot hold a value of this type; kind USAGE, keys {@code type}. */
    UNSUPPORTED_CURSOR_VALUE(ErrorKind.USAGE, null, "type"),
    /** A cursor token text cannot be decoded; kind DATA, no context keys. */
    INVALID_CURSOR_TOKEN(ErrorKind.DATA, null),
    /** The JVM lacks UTF-8; kind ENVIRONMENT, no context keys. */
    UTF8_UNAVAILABLE(ErrorKind.ENVIRONMENT, null),
    /** A union or union part carries a row lock; kind USAGE, no context keys. */
    ROW_LOCK_IN_UNION(ErrorKind.USAGE, null),
    /** The where-group index is outside the where list; kind USAGE, keys {@code count}. */
    INVALID_WHERE_GROUP_INDEX(ErrorKind.USAGE, null, "count"),
    /** A write was started on a query with no table name; kind USAGE, no context keys. */
    WRITE_TABLE_REQUIRED(ErrorKind.USAGE, null),
    /** A column is neither a String nor an Expression; kind USAGE, keys {@code type}. */
    UNSUPPORTED_COLUMN_TYPE(ErrorKind.USAGE, null, "type"),
    /** Cursor pagination needs an order by a column; kind USAGE, no context keys. */
    CURSOR_ORDER_REQUIRED(ErrorKind.USAGE, null),
    /** The cursor was made for other order columns; kind USAGE, no context keys. */
    CURSOR_ORDER_MISMATCH(ErrorKind.USAGE, null),
    /** A cursor was built with no parameter; kind USAGE, no context keys. */
    EMPTY_CURSOR(ErrorKind.USAGE, null),
    /** The cursor has no parameter of that name; kind USAGE, keys {@code parameter}. */
    CURSOR_PARAMETER_NOT_FOUND(ErrorKind.USAGE, null, "parameter"),
    /** Grammar and connection use different table prefixes; kind CONFIG, no context keys. */
    TABLE_PREFIX_MISMATCH(ErrorKind.CONFIG, null),
    /** A table name is null or blank; kind USAGE, no context keys. */
    INVALID_TABLE_NAME(ErrorKind.USAGE, null),
    /**
     * The connection's database differs from the one the grammar/schema writes SQL for; kind CONFIG, keys
     * {@code expected}, {@code actual}.
     */
    DRIVER_MISMATCH(ErrorKind.CONFIG, null, "expected", "actual"),
    /** The grammar compiled no aggregate for an aggregate query; kind INTERNAL, no context keys. */
    AGGREGATE_NOT_COMPILED(ErrorKind.INTERNAL, null),
    /** A one-row insert did not compile; kind INTERNAL, no context keys. */
    INSERT_NOT_COMPILED(ErrorKind.INTERNAL, null),
    /** The grammar met a having, order or where type it has no case for; kind INTERNAL, keys {@code type}. */
    UNKNOWN_CLAUSE_TYPE(ErrorKind.INTERNAL, null, "type"),
    /** Insert rows are inconsistent (empty row mixed in, different columns); kind USAGE, no context keys. */
    INVALID_INSERT_ROWS(ErrorKind.USAGE, null),
    /** An update has no column; kind USAGE, no context keys. */
    EMPTY_UPDATE(ErrorKind.USAGE, null),
    /** Text with a NUL cannot be written as a SQL literal; kind USAGE, no context keys. */
    NUL_IN_STRING(ErrorKind.USAGE, null),
    /** A raw expression or raw subquery has no SQL; kind USAGE, no context keys. */
    EMPTY_RAW_SQL(ErrorKind.USAGE, null),
    /** The page or rows per page is below 1; kind USAGE, no context keys. */
    INVALID_PAGE(ErrorKind.USAGE, null),
    /** Order direction is not asc or desc; kind USAGE, no context keys. */
    INVALID_ORDER_DIRECTION(ErrorKind.USAGE, null),
    /** An alias is not of the form "name as alias"; kind USAGE, no context keys. */
    INVALID_ALIAS(ErrorKind.USAGE, null),
    /** An increment amount is not a finite standard number; kind USAGE, no context keys. */
    INVALID_INCREMENT_AMOUNT(ErrorKind.USAGE, null),
    /** A where value must be an integer and is not; kind USAGE, no context keys. */
    NOT_AN_INTEGER(ErrorKind.USAGE, null),
    /** Row-value columns and values differ in count; kind USAGE, no context keys. */
    ROW_VALUE_COUNT_MISMATCH(ErrorKind.USAGE, null),
    /** An upsert has no unique column or a row with no column; kind USAGE, no context keys. */
    INVALID_UPSERT(ErrorKind.USAGE, null),
    /** The search value is null; kind USAGE, no context keys. */
    SEARCH_VALUE_REQUIRED(ErrorKind.USAGE, null),
    /**
     * A table, column, index, collation, check or database name is blank or has illegal characters; kind
     * USAGE, no context keys.
     */
    INVALID_SCHEMA_NAME(ErrorKind.USAGE, null),
    /** A column has a bad type argument or an invalid modifier mix; kind USAGE, no context keys. */
    INVALID_COLUMN_DEFINITION(ErrorKind.USAGE, null),
    /** An index has a bad name, columns, expression or condition; kind USAGE, no context keys. */
    INVALID_INDEX_DEFINITION(ErrorKind.USAGE, null),
    /** A foreign key is declared incompletely or inconsistently; kind USAGE, no context keys. */
    INVALID_FOREIGN_KEY_DEFINITION(ErrorKind.USAGE, null),
    /** A check constraint has a bad rule or values; kind USAGE, no context keys. */
    INVALID_CHECK_DEFINITION(ErrorKind.USAGE, null),
    /**
     * A blueprint is invalid as a whole (no column, duplicate column, create-only or alter-only call
     * misused); kind USAGE, no context keys.
     */
    INVALID_BLUEPRINT(ErrorKind.USAGE, null),
    /**
     * A column, index, foreign key or blueprint was changed after it was used; kind USAGE, no context
     * keys.
     */
    DEFINITION_FROZEN(ErrorKind.USAGE, null),
    /**
     * A column cannot be dropped or changed because a key, index or foreign key uses it; kind USAGE, keys
     * {@code column}.
     */
    COLUMN_IN_USE(ErrorKind.USAGE, null, "column"),
    /** Foreign key enforcement was switched off inside a transaction; kind USAGE, no context keys. */
    FOREIGN_KEYS_TOGGLE_IN_TRANSACTION(ErrorKind.USAGE, null),
    /** A schema command reached the grammar malformed; kind INTERNAL, no context keys. */
    INTERNAL_SCHEMA_COMMAND(ErrorKind.INTERNAL, null),
    /** The runtime has no SHA-256; kind ENVIRONMENT, no context keys. */
    MISSING_DIGEST_ALGORITHM(ErrorKind.ENVIRONMENT, null),
    /** The repository keeps no checksums; kind USAGE, no context keys. */
    CHECKSUMS_UNSUPPORTED(ErrorKind.USAGE, null),
    /** A lock wait is out of range; kind USAGE, no context keys. */
    INVALID_LOCK_WAIT(ErrorKind.USAGE, null),
    /** This lock object is already held; kind USAGE, no context keys. */
    MIGRATION_LOCK_ALREADY_HELD(ErrorKind.USAGE, null),
    /** The lock file could not be taken; kind ENVIRONMENT, no context keys. */
    MIGRATION_LOCK_FAILED(ErrorKind.ENVIRONMENT, null),
    /** The wait for the lock was interrupted (interrupt flag stays set); kind ENVIRONMENT, no context keys. */
    MIGRATION_LOCK_INTERRUPTED(ErrorKind.ENVIRONMENT, null),
    /** The lock file could not be released; kind ENVIRONMENT, no context keys. */
    MIGRATION_LOCK_RELEASE_FAILED(ErrorKind.ENVIRONMENT, null),
    /** Another process held the lock past the wait; kind TRANSIENT, keys {@code waitMillis}. */
    MIGRATION_LOCK_TIMEOUT(ErrorKind.TRANSIENT, null, "waitMillis"),
    /**
     * The session no longer held the advisory lock at release (session ended or pool recycled it); kind
     * ENVIRONMENT, no context keys.
     */
    MIGRATION_LOCK_LOST(ErrorKind.ENVIRONMENT, null),
    /** Hint attached as suppressed: a pool may drop the lock session; kind CONFIG, no context keys. */
    MIGRATION_LOCK_POOL_HINT(ErrorKind.CONFIG, null),
    /** fresh() was called on a grouped migrator; kind USAGE, no context keys. */
    FRESH_REFUSED_WITH_GROUP(ErrorKind.USAGE, null),
    /** Rollback steps are below 1; kind USAGE, no context keys. */
    INVALID_STEPS(ErrorKind.USAGE, null),
    /** Migrations were started inside an open transaction; kind USAGE, no context keys. */
    MIGRATION_IN_TRANSACTION(ErrorKind.USAGE, null),
    /** A connection was added twice to the migrator; kind USAGE, keys {@code connection}. */
    DUPLICATE_CONNECTION_NAME(ErrorKind.USAGE, null, "connection"),
    /** Two migrations share a name; kind USAGE, keys {@code migration}. */
    DUPLICATE_MIGRATION_NAME(ErrorKind.USAGE, null, "migration"),
    /**
     * A migration names a connection the migrator lacks; kind USAGE, keys {@code migration}, {@code
     * connection}.
     */
    UNKNOWN_MIGRATION_CONNECTION(ErrorKind.USAGE, null, "migration", "connection"),
    /** A batch number is below 1; kind USAGE, no context keys. */
    INVALID_BATCH(ErrorKind.USAGE, null),
    /** The name is already recorded in another group; kind DATA, keys {@code migration}. */
    MIGRATION_ALREADY_RECORDED(ErrorKind.DATA, null, "migration"),
    /** The migrations table lacks a needed column; kind CONFIG, keys {@code table}, {@code column}. */
    MIGRATIONS_TABLE_OUTDATED(ErrorKind.CONFIG, null, "table", "column"),
    /** The migrations table holds an empty migration name; kind DATA, keys {@code table}. */
    MIGRATIONS_TABLE_UNREADABLE(ErrorKind.DATA, null, "table"),
    /** A migration name is blank, too long or has control characters; kind USAGE, no context keys. */
    INVALID_MIGRATION_NAME(ErrorKind.USAGE, null),
    /** The migrations table name breaks the pattern; kind USAGE, no context keys. */
    INVALID_MIGRATIONS_TABLE_NAME(ErrorKind.USAGE, null),
    /** The group name breaks the pattern; kind USAGE, no context keys. */
    INVALID_MIGRATION_GROUP_NAME(ErrorKind.USAGE, null),
    /** A migration declared a bad checksum; kind USAGE, keys {@code migration}. */
    INVALID_MIGRATION_CHECKSUM(ErrorKind.USAGE, null, "migration"),
    /**
     * The driver, grammar or connection cannot do the requested operation (cursor, lock wait,
     * isolation/read-only, JSON path, upsert, truncate cascade, change(), ...); kind USAGE, no context
     * keys.
     */
    UNSUPPORTED_BY_DRIVER(ErrorKind.USAGE, null),
    /**
     * The server version is too old (or unreadable) for the requested feature; kind USAGE, no context
     * keys.
     */
    UNSUPPORTED_SERVER_VERSION(ErrorKind.USAGE, null),
    /** Joined transactions exist only on the root connection; kind USAGE, no context keys. */
    JOINED_TRANSACTION_UNSUPPORTED(ErrorKind.USAGE, null),
    /** A cursor was asked for in pretend mode; kind USAGE, no context keys. */
    UNSUPPORTED_IN_PRETEND_MODE(ErrorKind.USAGE, null),
    /** beginTransaction was called on a session connection; kind USAGE, no context keys. */
    TRANSACTION_API_NOT_AVAILABLE_IN_SESSION(ErrorKind.USAGE, null),
    /**
     * The call needs an open transaction (row lock, lock wait, savepoint, end); kind USAGE, no context
     * keys.
     */
    TRANSACTION_REQUIRED(ErrorKind.USAGE, null),
    /** A one-pass cursor was iterated twice; kind USAGE, no context keys. */
    CURSOR_ALREADY_ITERATED(ErrorKind.USAGE, null),
    /** A cursor was used after close; kind USAGE, no context keys. */
    CURSOR_CLOSED(ErrorKind.USAGE, null),
    /** A second statement ran while a cursor is open; kind USAGE, no context keys. */
    CURSOR_ALREADY_OPEN(ErrorKind.USAGE, null),
    /** An Android cursor was used off its owner thread; kind USAGE, no context keys. */
    CURSOR_WRONG_THREAD(ErrorKind.USAGE, null),
    /**
     * A connection, scope, session or recorder was used after its callback ended; kind USAGE, no context
     * keys.
     */
    CALLBACK_CONNECTION_ENDED(ErrorKind.USAGE, null),
    /** The bindings list or array is null; kind USAGE, no context keys. */
    NULL_BINDINGS(ErrorKind.USAGE, null),
    /** A binding value has a type the driver cannot bind; kind USAGE, keys {@code bindingType}. */
    UNSUPPORTED_BINDING_TYPE(ErrorKind.USAGE, null, "bindingType"),
    /** Lock wait, isolation or read-only was set on a nested transaction; kind USAGE, no context keys. */
    TRANSACTION_SETTINGS_NOT_OUTERMOST(ErrorKind.USAGE, null),
    /** Settings changed in a transaction Diwan did not begin; kind USAGE, no context keys. */
    EXTERNAL_TRANSACTION_SETTINGS(ErrorKind.USAGE, null),
    /** The asked column is absent from the row; kind USAGE, keys {@code column}. */
    COLUMN_NOT_IN_ROW(ErrorKind.USAGE, null, "column"),
    /**
     * A row value is not the asked type; kind USAGE, keys {@code column}, {@code actualType}, {@code
     * expectedType}.
     */
    ROW_VALUE_TYPE_MISMATCH(ErrorKind.USAGE, null, "column", "actualType", "expectedType"),
    /** A concurrency failure had no driver cause; kind INTERNAL, no context keys. */
    CONCURRENCY_CAUSE_MISSING(ErrorKind.INTERNAL, null),
    /** A statement ran after a failed statement aborted the transaction; kind USAGE, no context keys. */
    TRANSACTION_ABORTED(ErrorKind.USAGE, null),
    /** The transaction can only roll back; kind USAGE, no context keys. */
    TRANSACTION_ROLLBACK_ONLY(ErrorKind.USAGE, null),
    /** afterCommit was used in an externally owned transaction; kind USAGE, no context keys. */
    AFTER_COMMIT_IN_EXTERNAL_TRANSACTION(ErrorKind.USAGE, null),
    /** A scope was begun while an inner one is open; kind USAGE, no context keys. */
    INNER_SCOPE_STILL_OPEN(ErrorKind.USAGE, null),
    /** The root connection was used inside its own transaction; kind USAGE, keys {@code connection}. */
    ROOT_CONNECTION_IN_TRANSACTION(ErrorKind.USAGE, null, "connection"),
    /** The thread already has a bound transaction; kind USAGE, keys {@code connection}. */
    TRANSACTION_ALREADY_BOUND(ErrorKind.USAGE, null, "connection"),
    /** A transaction was begun while one is open; kind USAGE, no context keys. */
    TRANSACTION_ALREADY_ACTIVE(ErrorKind.USAGE, null),
    /** The session is inside a transaction Diwan does not own; kind USAGE, no context keys. */
    EXTERNAL_TRANSACTION_ACTIVE(ErrorKind.USAGE, null),
    /** Raw SQL left a transaction that would not end within the bound; kind USAGE, keys {@code attempts}. */
    EXTERNAL_TRANSACTION_NOT_ENDED(ErrorKind.USAGE, null, "attempts"),
    /** A transaction was ended off its owner thread; kind USAGE, no context keys. */
    TRANSACTION_WRONG_THREAD(ErrorKind.USAGE, null),
    /** A session was used after close; kind USAGE, no context keys. */
    SESSION_CLOSED(ErrorKind.USAGE, null),
    /** A savepoint name fails the format; kind USAGE, no context keys. */
    INVALID_SAVEPOINT_NAME(ErrorKind.USAGE, null),
    /** A savepoint name is already used; kind USAGE, keys {@code savepoint}. */
    SAVEPOINT_ALREADY_EXISTS(ErrorKind.USAGE, null, "savepoint"),
    /** No savepoint of that name; kind USAGE, keys {@code savepoint}. */
    SAVEPOINT_NOT_FOUND(ErrorKind.USAGE, null, "savepoint"),
    /** An isolation level has no mapping; kind INTERNAL, no context keys. */
    UNHANDLED_ISOLATION_LEVEL(ErrorKind.INTERNAL, null),
    /** A checked throwable reached the end of a transaction; kind INTERNAL, no context keys. */
    UNEXPECTED_CHECKED_FAILURE(ErrorKind.INTERNAL, null),
    /** The connection name is not configured or registered; kind USAGE, keys {@code connection}. */
    UNKNOWN_CONNECTION(ErrorKind.USAGE, null, "connection"),
    /** A connection name is blank; kind USAGE, no context keys. */
    INVALID_CONNECTION_NAME(ErrorKind.USAGE, null),
    /** An event transaction level is out of range; kind USAGE, no context keys. */
    INVALID_TRANSACTION_LEVEL(ErrorKind.USAGE, null),
    /** An event duration is negative; kind USAGE, no context keys. */
    INVALID_DURATION(ErrorKind.USAGE, null),
    /** The query log limit is below 1; kind USAGE, no context keys. */
    INVALID_QUERY_LOG_LIMIT(ErrorKind.USAGE, null),
    /** A switch met an unknown transaction phase; kind INTERNAL, no context keys. */
    UNHANDLED_TRANSACTION_PHASE(ErrorKind.INTERNAL, null),
    /** The builder's driver source was set twice; kind USAGE, no context keys. */
    DRIVER_SOURCE_ALREADY_SET(ErrorKind.USAGE, null),
    /** The table prefix has illegal characters; kind USAGE, no context keys. */
    INVALID_TABLE_PREFIX(ErrorKind.USAGE, null),
    /** The builder has no name; kind USAGE, no context keys. */
    CONNECTION_NAME_REQUIRED(ErrorKind.USAGE, null),
    /** The builder has no driver source; kind USAGE, no context keys. */
    DRIVER_SOURCE_REQUIRED(ErrorKind.USAGE, null),
    /** An attempt count is out of range; kind USAGE, no context keys. */
    INVALID_ATTEMPTS(ErrorKind.USAGE, null),
    /** Seeders call each other in a cycle; kind USAGE, keys {@code seeder}. */
    SEEDER_CYCLE(ErrorKind.USAGE, null, "seeder"),
    /** A required config key is absent; kind CONFIG, keys {@code key}. */
    MISSING_CONFIG_KEY(ErrorKind.CONFIG, null, "key"),
    /** An instant cannot be stored at microsecond precision; kind USAGE, no context keys. */
    INSTANT_NOT_REPRESENTABLE(ErrorKind.USAGE, null),
    /** A stored value is not an instant; kind DATA, no context keys. */
    INSTANT_DATA_UNREADABLE(ErrorKind.DATA, null),
    /** NaN or infinity was bound; kind USAGE, no context keys. */
    NON_FINITE_BINDING(ErrorKind.USAGE, null),
    /** A date is outside years 0000-9999; kind USAGE, no context keys. */
    DATE_NOT_REPRESENTABLE(ErrorKind.USAGE, null),
    /** No connector is registered for the connection's driver; kind CONFIG, keys {@code connection}. */
    NO_CONNECTOR_REGISTERED(ErrorKind.CONFIG, null, "connection"),
    /** The manager was used after close; kind USAGE, no context keys. */
    MANAGER_CLOSED(ErrorKind.USAGE, null),
    /** A driver was registered twice; kind USAGE, keys {@code driver}. */
    DRIVER_ALREADY_REGISTERED(ErrorKind.USAGE, null, "driver"),
    /** A data source was registered twice; kind USAGE, keys {@code connection}. */
    DATA_SOURCE_ALREADY_REGISTERED(ErrorKind.USAGE, null, "connection"),
    /** A listener asked for the connection while it was being built; kind USAGE, keys {@code connection}. */
    CONNECTION_REQUESTED_WHILE_BUILDING(ErrorKind.USAGE, null, "connection"),
    /** The data source supplier returned null; kind CONFIG, keys {@code connection}. */
    DATA_SOURCE_SUPPLIER_RETURNED_NULL(ErrorKind.CONFIG, null, "connection"),
    /** Closing the data source failed; kind ENVIRONMENT, keys {@code connection}. */
    DATA_SOURCE_CLOSE_FAILED(ErrorKind.ENVIRONMENT, null, "connection"),
    /** search_path names no existing schema; kind CONFIG, no context keys. */
    SEARCH_PATH_EMPTY(ErrorKind.CONFIG, null),
    /**
     * An insert with RETURNING gave no row or no key column (also when the connection only pretends); kind
     * INTERNAL, no context keys.
     */
    INSERT_RETURNING_MISSING(ErrorKind.INTERNAL, null),
    /** A file operation was asked for an in-memory database; kind USAGE, no context keys. */
    IN_MEMORY_DATABASE_HAS_NO_FILE(ErrorKind.USAGE, null),
    /** The template database file does not exist; kind USAGE, no context keys. */
    TEMPLATE_FILE_NOT_FOUND(ErrorKind.USAGE, null),
    /** The text is not a valid file path; kind USAGE, no context keys. */
    INVALID_FILE_PATH(ErrorKind.USAGE, null),
    /**
     * Foreign key enforcement could not be switched back on; the connection was discarded; kind
     * ENVIRONMENT, no context keys.
     */
    FOREIGN_KEYS_RESTORE_FAILED(ErrorKind.ENVIRONMENT, null),
    /** An auto-increment column is already the primary key; kind USAGE, keys {@code table}. */
    AUTO_INCREMENT_PRIMARY_KEY_CONFLICT(ErrorKind.USAGE, null, "table"),
    /** A RAW column has no SQL; kind INTERNAL, no context keys. */
    RAW_COLUMN_WITHOUT_DEFINITION(ErrorKind.INTERNAL, null),
    /**
     * A SQLite table rebuild cannot carry or rewrite this part of the table (temporary table, raw column,
     * expression index, unnamed FK drop, column named in check/index/FK); kind USAGE, keys {@code table}.
     */
    UNSUPPORTED_SCHEMA_CHANGE(ErrorKind.USAGE, null, "table"),
    /** The table to change does not exist (often a pretend run); kind USAGE, keys {@code table}. */
    TABLE_NOT_FOUND(ErrorKind.USAGE, null, "table"),
    /** The column name is taken; kind USAGE, keys {@code table}, {@code column}. */
    COLUMN_ALREADY_EXISTS(ErrorKind.USAGE, null, "table", "column"),
    /** The column does not exist; kind USAGE, keys {@code table}, {@code column}. */
    COLUMN_NOT_FOUND(ErrorKind.USAGE, null, "table", "column"),
    /** An auto-increment column cannot be changed; kind USAGE, keys {@code table}, {@code column}. */
    AUTO_INCREMENT_COLUMN_LOCKED(ErrorKind.USAGE, null, "table", "column"),
    /** The check name is used; kind USAGE, keys {@code table}. */
    CHECK_ALREADY_EXISTS(ErrorKind.USAGE, null, "table"),
    /** No such check; kind USAGE, keys {@code table}. */
    CHECK_NOT_FOUND(ErrorKind.USAGE, null, "table"),
    /** The table already has a primary key; kind USAGE, keys {@code table}. */
    PRIMARY_KEY_ALREADY_EXISTS(ErrorKind.USAGE, null, "table"),
    /** The table has no primary key; kind USAGE, keys {@code table}. */
    PRIMARY_KEY_NOT_FOUND(ErrorKind.USAGE, null, "table"),
    /** No foreign key on those columns; kind USAGE, keys {@code table}. */
    FOREIGN_KEY_NOT_FOUND(ErrorKind.USAGE, null, "table"),
    /** No such index; kind USAGE, keys {@code table}. */
    INDEX_NOT_FOUND(ErrorKind.USAGE, null, "table"),
    /** Stored table SQL has a shape the parser cannot read; kind INTERNAL, no context keys. */
    MALFORMED_TABLE_DEFINITION(ErrorKind.INTERNAL, null),
    /** A timeout is negative; kind USAGE, no context keys. */
    INVALID_TIMEOUT(ErrorKind.USAGE, null),
    /** A test option does not fit the chosen refresh mode or driver; kind USAGE, no context keys. */
    OPTION_NOT_APPLICABLE(ErrorKind.USAGE, null),
    /** The mode or option cannot run tests in parallel; kind USAGE, no context keys. */
    PARALLEL_RUN_UNSUPPORTED(ErrorKind.USAGE, null),
    /** A connection was migrated with a different migration list; kind USAGE, keys {@code connection}. */
    MIGRATION_LIST_CONFLICT(ErrorKind.USAGE, null, "connection"),
    /** A template was set up with other options; kind USAGE, keys {@code template}. */
    TEMPLATE_OPTIONS_CONFLICT(ErrorKind.USAGE, null, "template"),
    /** Template mode on in-memory SQLite needs a directory; kind USAGE, no context keys. */
    TEMPLATE_DIRECTORY_REQUIRED(ErrorKind.USAGE, null),
    /** Template mode does not support this driver; kind USAGE, keys {@code driver}. */
    TEMPLATE_DRIVER_UNSUPPORTED(ErrorKind.USAGE, null, "driver"),
    /** A copy number is negative; kind USAGE, no context keys. */
    INVALID_COPY_NUMBER(ErrorKind.USAGE, null),
    /** A run id has the wrong shape; kind USAGE, no context keys. */
    INVALID_RUN_ID(ErrorKind.USAGE, null),
    /** A generated database name failed the safety check; kind INTERNAL, no context keys. */
    UNSAFE_DATABASE_NAME(ErrorKind.INTERNAL, null),
    /** perDatabase returned null; kind USAGE, keys {@code database}. */
    PER_DATABASE_RETURNED_NULL(ErrorKind.USAGE, null, "database"),
    /** perDatabase did not open the given path; kind USAGE, no context keys. */
    PER_DATABASE_WRONG_PATH(ErrorKind.USAGE, null),
    /** A copy is not in the template directory; kind USAGE, no context keys. */
    COPY_OUTSIDE_TEMPLATE_DIRECTORY(ErrorKind.USAGE, null),
    /** A template file or directory step failed on disk; kind ENVIRONMENT, no context keys. */
    TEMPLATE_FILE_FAILED(ErrorKind.ENVIRONMENT, null),
    /** The run lock file could not be held or released; kind ENVIRONMENT, no context keys. */
    TEMPLATE_LOCK_FAILED(ErrorKind.ENVIRONMENT, null),
    /** The PostgreSQL role lacks CREATEDB; kind CONFIG, no context keys. */
    ROLE_CANNOT_CREATE_DATABASE(ErrorKind.CONFIG, null),
    /** A session is open on the template database; kind USAGE, no context keys. */
    TEMPLATE_IN_USE(ErrorKind.USAGE, null),
    /**
     * The thread was interrupted while waiting for a database (flag restored); kind ENVIRONMENT, no context
     * keys.
     */
    WAIT_INTERRUPTED(ErrorKind.ENVIRONMENT, null),
    /** An assertion got no values to compare; kind USAGE, no context keys. */
    EMPTY_COMPARISON_VALUES(ErrorKind.USAGE, null),
    /** No manager was opened on the copy; kind USAGE, no context keys. */
    TEST_MANAGER_NOT_OPENED(ErrorKind.USAGE, null),
    /** A CompositeKey has no value or a null value; kind USAGE, no context keys. */
    INVALID_COMPOSITE_KEY(ErrorKind.USAGE, null),
    /** A single-key API was used on a composite-key model; kind USAGE, keys {@code model}. */
    MODEL_HAS_COMPOSITE_KEY(ErrorKind.USAGE, null, "model"),
    /**
     * A feature needing one key column was used on a multi-column relation; kind USAGE, keys {@code
     * model}, {@code relation}.
     */
    RELATION_USES_COMPOSITE_KEY(ErrorKind.USAGE, null, "model", "relation"),
    /** A key column has no value on insert or key read; kind USAGE, keys {@code model}. */
    COMPOSITE_KEY_VALUE_MISSING(ErrorKind.USAGE, null, "model"),
    /** The key passed has the wrong shape for the model; kind USAGE, keys {@code model}. */
    KEY_SHAPE_MISMATCH(ErrorKind.USAGE, null, "model"),
    /** The model's key columns are declared wrongly; kind USAGE, keys {@code model}. */
    INVALID_KEY_DECLARATION(ErrorKind.USAGE, null, "model"),
    /** A key or constraint query would exceed the per-query binding limit; kind DATA, no context keys. */
    QUERY_BINDING_LIMIT_EXCEEDED(ErrorKind.DATA, null),
    /** A limit/offset cannot apply because the keys need several queries; kind USAGE, keys {@code count}. */
    LIMIT_SPANS_QUERIES(ErrorKind.USAGE, null, "count"),
    /** find or findSole got more than one key; kind USAGE, no context keys. */
    SINGLE_KEY_REQUIRED(ErrorKind.USAGE, null),
    /**
     * The constructor given to ModelQuery.of returned null or a wrong type; kind USAGE, keys {@code
     * model}.
     */
    MODEL_FACTORY_MISMATCH(ErrorKind.USAGE, null, "model"),
    /**
     * A soft-delete operation was used on a model that does not soft-delete; kind USAGE, keys {@code
     * model}.
     */
    SOFT_DELETES_NOT_ENABLED(ErrorKind.USAGE, null, "model"),
    /** The deleted-at column is null or blank; kind USAGE, keys {@code model}. */
    INVALID_SOFT_DELETE_COLUMN(ErrorKind.USAGE, null, "model"),
    /**
     * A global scope has a blank or unstable name or changed more than clauses; kind USAGE, no context
     * keys.
     */
    INVALID_GLOBAL_SCOPE(ErrorKind.USAGE, null),
    /** An internal access or event state Diwan did not expect; kind INTERNAL, no context keys. */
    INVARIANT_BROKEN(ErrorKind.INTERNAL, null),
    /** A unique id was asked from a model that generates none; kind USAGE, no context keys. */
    UNIQUE_ID_NOT_ENABLED(ErrorKind.USAGE, null),
    /** An operation needs a primary key the model lacks; kind USAGE, keys {@code model}. */
    NO_PRIMARY_KEY(ErrorKind.USAGE, null, "model"),
    /** A model with no attributes and no key was inserted; kind USAGE, keys {@code model}. */
    EMPTY_INSERT(ErrorKind.USAGE, null, "model"),
    /** The operation needs a saved model; kind USAGE, keys {@code model}. */
    MODEL_NOT_PERSISTED(ErrorKind.USAGE, null, "model"),
    /** No connection is bound or installed for the model; kind CONFIG, keys {@code model}. */
    NO_CONNECTION_FOR_MODEL(ErrorKind.CONFIG, null, "model"),
    /** A write operation was called on a read-through resolver; kind USAGE, no context keys. */
    RESOLVER_READ_ONLY(ErrorKind.USAGE, null),
    /** A stored number is outside int range; kind DATA, no context keys. */
    ATTRIBUTE_OUT_OF_RANGE(ErrorKind.DATA, null),
    /**
     * After-commit listeners cannot run on an externally owned transaction; kind USAGE, keys {@code
     * model}.
     */
    AFTER_COMMIT_UNAVAILABLE(ErrorKind.USAGE, null, "model"),
    /** The event cannot wait for commit; kind USAGE, keys {@code event}. */
    AFTER_COMMIT_EVENT_UNSUPPORTED(ErrorKind.USAGE, null, "event"),
    /** A relation was read before it was loaded; kind USAGE, keys {@code model}, {@code relation}. */
    RELATION_NOT_LOADED(ErrorKind.USAGE, null, "model", "relation"),
    /** A relation value is not a model, a model collection or null; kind USAGE, no context keys. */
    INVALID_RELATION_VALUE(ErrorKind.USAGE, null),
    /** An appended attribute has no accessor; kind USAGE, keys {@code model}. */
    APPEND_ACCESSOR_MISSING(ErrorKind.USAGE, null, "model"),
    /** foreignIdFor got a key type it does not support; kind USAGE, keys {@code model}. */
    UNSUPPORTED_KEY_TYPE(ErrorKind.USAGE, null, "model"),
    /** Eager loading was combined with cursor(); kind USAGE, no context keys. */
    CURSOR_EAGER_LOAD_UNSUPPORTED(ErrorKind.USAGE, null),
    /** An eager-load path lists an empty column; kind USAGE, no context keys. */
    INVALID_EAGER_LOAD_PATH(ErrorKind.USAGE, null),
    /** A factory save was stopped by a hook or stored no row; kind DATA, keys {@code model}. */
    FACTORY_SAVE_FAILED(ErrorKind.DATA, null, "model"),
    /** A factory call used a relation of the wrong kind; kind USAGE, keys {@code model}, {@code relation}. */
    RELATION_TYPE_MISMATCH(ErrorKind.USAGE, null, "model", "relation"),
    /** raw() was used where a related model must be created; kind USAGE, no context keys. */
    RAW_CANNOT_CREATE_RELATED(ErrorKind.USAGE, null),
    /**
     * An attribute value function did not accept the attribute map; kind USAGE, keys {@code model}, {@code
     * attribute}.
     */
    INVALID_FACTORY_ATTRIBUTE(ErrorKind.USAGE, null, "model", "attribute"),
    /** Factories create each other beyond the depth limit; kind USAGE, keys {@code limit}. */
    FACTORY_RECURSION_LIMIT(ErrorKind.USAGE, null, "limit"),
    /** A factory helper got an empty list or sequence; kind USAGE, no context keys. */
    EMPTY_FACTORY_INPUT(ErrorKind.USAGE, null),
    /** A crossJoin result exceeds the largest sequence; kind USAGE, no context keys. */
    SEQUENCE_TOO_LARGE(ErrorKind.USAGE, null),
    /** A model needed as a key source has no key value; kind USAGE, keys {@code model}. */
    MODEL_KEY_MISSING(ErrorKind.USAGE, null, "model"),
    /**
     * Models of the wrong class were given to a relation or loader; kind USAGE, keys {@code
     * expectedModel}, {@code actualModel}.
     */
    MODEL_CLASS_MISMATCH(ErrorKind.USAGE, null, "expectedModel", "actualModel"),
    /** A relation option was set after its query was built; kind USAGE, keys {@code model}. */
    RELATION_QUERY_ALREADY_BUILT(ErrorKind.USAGE, null, "model"),
    /** The ofMany alias is blank; kind USAGE, no context keys. */
    INVALID_OFMANY_ALIAS(ErrorKind.USAGE, null),
    /** ofMany has no column or a non-plain column; kind USAGE, no context keys. */
    INVALID_OFMANY_COLUMNS(ErrorKind.USAGE, null),
    /** The ofMany aggregate is not MIN or MAX; kind USAGE, no context keys. */
    INVALID_OFMANY_AGGREGATE(ErrorKind.USAGE, null),
    /** A key-list relation has fewer than 2 pairs; kind USAGE, no context keys. */
    RELATION_KEY_LIST_TOO_SHORT(ErrorKind.USAGE, null),
    /** associate(Object) got a model instead of a key; kind USAGE, no context keys. */
    ASSOCIATE_KEY_EXPECTED(ErrorKind.USAGE, null),
    /** An existence constraint uses groupBy/having/distinct/union; kind USAGE, no context keys. */
    UNSUPPORTED_RELATION_CONSTRAINT(ErrorKind.USAGE, null),
    /** The aggregate function name is not known; kind USAGE, keys {@code model}. */
    UNKNOWN_AGGREGATE_FUNCTION(ErrorKind.USAGE, null, "model"),
    /** The aggregate column is not a String or Expression; kind USAGE, no context keys. */
    INVALID_AGGREGATE_COLUMN(ErrorKind.USAGE, null),
    /**
     * A whereMorphedTo target is not a model, class, alias or collection of models; kind USAGE, no context
     * keys.
     */
    INVALID_MORPH_TARGET(ErrorKind.USAGE, null),
    /** A collection of models given to a filter is empty; kind USAGE, no context keys. */
    EMPTY_MODEL_COLLECTION(ErrorKind.USAGE, null),
    /** A morph query got a relation path, not one name; kind USAGE, no context keys. */
    INVALID_RELATION_NAME(ErrorKind.USAGE, null),
    /** A morph type is not a model class or alias; kind USAGE, no context keys. */
    INVALID_MORPH_TYPE(ErrorKind.USAGE, null),
    /** A morph alias or name is null or empty; kind USAGE, no context keys. */
    INVALID_MORPH_ALIAS(ErrorKind.USAGE, null),
    /** An alias or class is already bound in the morph map; kind USAGE, no context keys. */
    MORPH_ALIAS_CONFLICT(ErrorKind.USAGE, null),
    /**
     * A model key is not an integer where one is required; kind USAGE, keys {@code model}, {@code
     * relation}.
     */
    INVALID_RELATION_KEY_TYPE(ErrorKind.USAGE, null, "model", "relation"),
    /** A pivot column name holds a dot; kind USAGE, no context keys. */
    INVALID_PIVOT_COLUMN(ErrorKind.USAGE, null),
    /** A pivot column value is null; kind USAGE, no context keys. */
    INVALID_PIVOT_VALUE(ErrorKind.USAGE, null),
    /**
     * A pivot row sets the morph-type column to another value than the relation's; kind USAGE, no context
     * keys.
     */
    PIVOT_MORPH_TYPE_CONFLICT(ErrorKind.USAGE, null),
    /** The pivot accessor name is empty; kind USAGE, no context keys. */
    INVALID_PIVOT_ACCESSOR(ErrorKind.USAGE, null),
    /** The pivot class does not extend MorphPivot; kind USAGE, keys {@code pivotClass}. */
    INVALID_PIVOT_CLASS(ErrorKind.USAGE, null, "pivotClass"),
    /**
     * Pivot attributes are not maps, differ between rows or do not match the record count; kind USAGE, no
     * context keys.
     */
    INVALID_PIVOT_ATTRIBUTES(ErrorKind.USAGE, null),
    /** A pivot id is null; kind USAGE, no context keys. */
    INVALID_PIVOT_ID(ErrorKind.USAGE, null),
    /** A pivot clause kind has no handler; kind INTERNAL, no context keys. */
    UNHANDLED_PIVOT_CLAUSE(ErrorKind.INTERNAL, null),
    /** morphTo has no single owner table for existence queries; kind USAGE, no context keys. */
    UNSUPPORTED_MORPH_TO_EXISTENCE(ErrorKind.USAGE, null),
    /** A through result has no recorded key; kind USAGE, no context keys. */
    THROUGH_KEY_NOT_RECORDED(ErrorKind.USAGE, null),
    /** Related and through table are the same; kind USAGE, keys {@code model}. */
    INVALID_THROUGH_MODEL(ErrorKind.USAGE, null, "model"),
    /** An eager constraint sets limit/offset, which cuts across parents; kind USAGE, keys {@code model}. */
    LIMIT_IN_EAGER_CONSTRAINT(ErrorKind.USAGE, null, "model"),
    /** cursorPaginate ordered by a column the cursor cannot read; kind USAGE, keys {@code model}. */
    UNSUPPORTED_CURSOR_ORDER(ErrorKind.USAGE, null, "model"),
    /** The relation name is already in the relation map; kind USAGE, keys {@code model}, {@code relation}. */
    DUPLICATE_RELATION(ErrorKind.USAGE, null, "model", "relation"),
    /** A cast spec, factory argument or enum is not valid; kind USAGE, no context keys. */
    INVALID_CAST_DEFINITION(ErrorKind.USAGE, null),
    /**
     * The model supplies no encrypter or hasher the cast needs; kind CONFIG, keys {@code key}, {@code
     * cast}.
     */
    CAST_HOOK_MISSING(ErrorKind.CONFIG, null, "key", "cast"),
    /** An unresolved cast spec was used before Casts.resolve; kind USAGE, no context keys. */
    CAST_NOT_RESOLVED(ErrorKind.USAGE, null),
    /**
     * A UUID or ULID given to the byte helper is null, malformed or the wrong size; kind USAGE, no context
     * keys.
     */
    INVALID_BINARY_ID(ErrorKind.USAGE, null),
    /** A raw value cannot be read as a number, boolean or moment; kind DATA, no context keys. */
    VALUE_NOT_CONVERTIBLE(ErrorKind.DATA, null),
    /** A CastColumns map is empty or has an empty column name; kind USAGE, no context keys. */
    INVALID_CAST_COLUMNS(ErrorKind.USAGE, null),
    /**
     * A row value does not fit the type it is read as, such as a number past the long range; kind DATA,
     * keys {@code column}, {@code expectedType}.
     */
    ROW_VALUE_OUT_OF_RANGE(ErrorKind.DATA, null, "column", "expectedType"),
    /** A config file, stream or resource could not be read; kind ENVIRONMENT, no context keys. */
    CONFIG_READ_FAILED(ErrorKind.ENVIRONMENT, null),
    /** A SQLite database file could not be created or deleted; kind ENVIRONMENT, no context keys. */
    DATABASE_FILE_FAILED(ErrorKind.ENVIRONMENT, null);

    private static final String NAMESPACE = "diwan.database";

    private final ErrorKind kind;
    private final String driverCode;
    private final Set<String> contextKeys;

    DiwanDatabaseErrorCode(ErrorKind kind, String dwnCode, String... keys) {
        this.kind = kind;
        this.driverCode = dwnCode;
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

    /**
     * Returns the {@link DiwanError} code this constant stands for.
     *
     * @return the code such as {@code DWN-CST-0001} for a driver code, or an empty optional for a
     *     package code
     */
    public Optional<String> driverCode() {
        return Optional.ofNullable(driverCode);
    }

    /**
     * Finds the constant for a {@code DWN-} code.
     *
     * @param dwnCode the code of a {@link DiwanError}
     * @return the constant, or an empty optional for {@code DWN-UNK-0000}, the reserved code or any
     *     other text
     */
    static Optional<DiwanDatabaseErrorCode> forDriverCode(String dwnCode) {
        for (DiwanDatabaseErrorCode candidate : values()) {
            if (candidate.driverCode != null && candidate.driverCode.equals(dwnCode)) {
                return Optional.of(candidate);
            }
        }
        return Optional.empty();
    }

    /**
     * Picks the error code of a driver failure.
     *
     * @param error the error of the failure
     * @return the matching driver constant, or {@link DiwanCoreErrorCode#UNKNOWN} when the failure has
     *     no code of its own
     * @throws NullPointerException if {@code error} is {@code null}
     */
    static ErrorCode driverCodeOf(DiwanError error) {
        Objects.requireNonNull(error, "error");
        return forDriverCode(error.code()).map(ErrorCode.class::cast).orElse(DiwanCoreErrorCode.UNKNOWN);
    }
}
