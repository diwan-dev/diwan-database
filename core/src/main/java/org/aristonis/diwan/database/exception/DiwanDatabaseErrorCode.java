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
 * <p>A shipped code (its name, kind and context keys) changes or goes away only on purpose, as a
 * breaking change, and a removed code is never reused. New codes are added at the end. These are
 * the package codes, thrown as {@link DiwanDatabaseException}; the codes of driver failures are in
 * {@link DiwanDatabaseDriverErrorCode}.
 *
 * <p>This enum holds the codes any database or module can raise. A code that only one module can
 * raise lives in that module's enum ({@code EloquentErrorCode}, {@code TestingErrorCode},
 * {@code AndroidErrorCode}, {@code SqliteErrorCode} or {@code PostgresErrorCode}), in the same
 * {@code diwan.database} namespace.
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
     * A foreign key check found rows that break a constraint; kind DATA, keys {@code table},
     * {@code referencedTable} and {@code rowCount}.
     */
    FOREIGN_KEY_CHECK_FAILED(ErrorKind.DATA, "table", "referencedTable", "rowCount"),
    /** A table rebuild needs foreign keys switched off; kind USAGE, key {@code table}. */
    FOREIGN_KEYS_OFF_REQUIRED(ErrorKind.USAGE, "table"),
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
    /** The session is inside a transaction Diwan does not own; kind USAGE, no context keys. */
    EXTERNAL_TRANSACTION_ACTIVE(ErrorKind.USAGE),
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
    /**
     * An insert with RETURNING gave no row or no key column (also when the connection only pretends); kind
     * INTERNAL, no context keys.
     */
    INSERT_RETURNING_MISSING(ErrorKind.INTERNAL),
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
    /** A timeout is negative; kind USAGE, no context keys. */
    INVALID_TIMEOUT(ErrorKind.USAGE),
    /**
     * A row value does not fit the type it is read as, such as a number past the long range; kind DATA,
     * keys {@code column}, {@code expectedType}.
     */
    ROW_VALUE_OUT_OF_RANGE(ErrorKind.DATA, "column", "expectedType"),
    /** A SQLite database file could not be created or deleted; kind ENVIRONMENT, no context keys. */
    DATABASE_FILE_FAILED(ErrorKind.ENVIRONMENT),
    /**
     * The JDBC product is one Diwan supports but no dialect for it is on the class path; kind
     * CONFIG, keys database, artifact.
     */
    DIALECT_MODULE_MISSING(ErrorKind.CONFIG, "database", "artifact"),
    /**
     * A dialect provider listed for service loading failed to load; kind CONFIG, key provider.
     */
    DIALECT_PROVIDER_FAILED(ErrorKind.CONFIG, "provider"),
    /**
     * A dialect was set on a connection that uses a non-JDBC driver, so it cannot apply; kind
     * USAGE, no context keys.
     */
    DIALECT_WITHOUT_JDBC_DRIVER(ErrorKind.USAGE),
    /** A watched table has no primary key and no usable unique index; kind USAGE, keys {@code table}. */
    ROW_KEY_MISSING(ErrorKind.USAGE, "table"),
    /** A write sets a key column of a watched table; kind USAGE, keys {@code table}, {@code column}. */
    ROW_KEY_CHANGED(ErrorKind.USAGE, "table", "column"),
    /** This write or connection cannot report its rows to the row hooks; kind USAGE, no context keys. */
    ROW_CHANGE_UNSUPPORTED(ErrorKind.USAGE),
    /** A transaction was begun while one is open; kind USAGE, no context keys. */
    TRANSACTION_ALREADY_ACTIVE(ErrorKind.USAGE),
    /** A delete or update carries a clause it cannot write; kind USAGE, keys {@code clause}. */
    UNSUPPORTED_WRITE_CLAUSE(ErrorKind.USAGE, "clause"),
    /**
     * {@code afterCommit} or {@code afterRollback} was called on a session connection while its own
     * transaction runs; kind USAGE, keys {@code connection}.
     */
    CALLBACK_ON_WRONG_CONNECTION(ErrorKind.USAGE, "connection"),
    /** Two columns of a result share a label; kind USAGE, keys {@code column}. */
    DUPLICATE_COLUMN_LABEL(ErrorKind.USAGE, "column"),
    /**
     * A statement got more or fewer values than it has placeholders; kind USAGE, keys
     * {@code expected}, {@code actual}.
     */
    BINDING_COUNT_MISMATCH(ErrorKind.USAGE, "expected", "actual");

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
