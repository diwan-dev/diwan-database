// --- about start ---
// desc: Reports a failure raised by a driver, with the database's SQL state, vendor code and
//   kind.
// outline: withCause, withoutDatabaseMessage, withDataReason, withHint, hint, dataReason,
//   sqlState, vendorCode, kinds, isUniqueViolation, isForeignKeyViolation
// --- about end ---
package org.aristonis.diwan.database.exception;

import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.driver.DataReason;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Reports a failure raised by a driver, with the database's SQL state, vendor code and kind.
 *
 * <p>The code is the driver code of {@link #error()}, such as {@code diwan.database.UNIQUE_VIOLATION}
 * (kind DATA), or {@code diwan.core.UNKNOWN} when the failure has no code of its own; the context
 * is then {@code causeType}, the class name of the cause. {@link #getMessage()} starts with the code.
 *
 * <p>The message names the SQL state and vendor code, then the recognised kinds and, on SQLite, the
 * result code name, such as {@code SQLITE_BUSY}. It never holds bound values or the database's own
 * error text.
 *
 * <p>Instances are immutable after construction and safe to share between threads.
 *
 * @implSpec A driver must build the message from a fixed description of the failure plus the SQL
 *     state and vendor code, never from bound values and never from the database's raw error text,
 *     which often echoes the offending values. The core keeps binding values out of every message it
 *     builds and shows them only when the application opts in; a message that carries them would
 *     defeat that. The raw text goes in {@link #databaseMessage()} instead, which the core shows
 *     under the same opt-in. The database's own exception may be passed as the cause.
 *     {@code ConnectionBuilder.sanitizeDriverCause(true)} replaces that cause with a copy that has no text.
 */
public final class DriverException extends DiwanDatabaseDriverException {

    private static final long serialVersionUID = 2L;

    private static final String DEFAULT_MESSAGE = "Database failure";

    /** The SQL state the driver reported, or {@code null} when it reported none. */
    private final String sqlState;
    /** The database vendor's own error code. */
    private final int vendorCode;
    /**
     * The kinds the driver assigned to this failure, possibly empty, never {@code null}.
     *
     * <p>Declared as {@link EnumSet} because that type is serializable, so the kinds survive the
     * serial form. The set is a private copy that is never modified after construction; callers see
     * it only through the unmodifiable view {@link #kinds()} returns.
     */
    private final EnumSet<DriverFailureKind> kinds;
    /**
     * The database's own error text, or {@code null}. It may echo values, so it is shown only on
     * opt-in and this field is left out of the serialized form; the cause, when a driver passes the
     * database's own exception, still carries the same text.
     */
    private final transient String databaseMessage;
    /** The description without the code prefix, never {@code null}. */
    private final String detail;
    /**
     * Whether the driver raised this failure on the client side, before or without a server
     * answer. Stored inverted so that a stream written before it existed reads as from the server.
     */
    private final boolean isClientSide;
    /** Why the database refused a value, or {@code null} when this is not a data exception. */
    private final DataReason dataReason;
    /** A short sentence the database adds to the failure's message, or {@code null} for none. */
    private final String hint;

    /**
     * Creates a driver failure.
     *
     * @param message the detail message, may be {@code null}
     * @param sqlState the SQL state the database reported, or {@code null} when it gave none
     * @param vendorCode the vendor-specific error code, {@code 0} when there is none
     * @param cause the underlying failure, or {@code null} when there is none
     * @param kinds the kinds the driver assigns to this failure, never {@code null}, may be empty;
     *     the set is copied and later changes to it have no effect
     * @throws NullPointerException if {@code kinds} or any element of it is {@code null}
     */
    public DriverException(
            String message, String sqlState, int vendorCode, Throwable cause, Set<DriverFailureKind> kinds) {
        this(message, sqlState, vendorCode, null, cause, kinds);
    }

    /**
     * Creates a driver failure that keeps the database's own error text.
     *
     * @param message the detail message, may be {@code null}; must not contain the database text
     * @param sqlState the SQL state the database reported, or {@code null} when it gave none
     * @param vendorCode the vendor-specific error code, {@code 0} when there is none
     * @param databaseMessage the database's own error text, or {@code null} when there is none
     * @param cause the underlying failure, or {@code null} when there is none
     * @param kinds the kinds the driver assigns to this failure, never {@code null}, may be empty;
     *     the set is copied and later changes to it have no effect
     * @throws NullPointerException if {@code kinds} or any element of it is {@code null}
     */
    public DriverException(String message, String sqlState, int vendorCode, String databaseMessage,
            Throwable cause, Set<DriverFailureKind> kinds) {
        this(message, sqlState, vendorCode, databaseMessage, cause, kinds, null, Collections.<String>emptyList());
    }

    /**
     * Creates a driver failure with the constraint name and columns the database reported.
     *
     * @param message the detail message, may be {@code null}; must not contain the database text
     * @param sqlState the SQL state the database reported, or {@code null} when it gave none
     * @param vendorCode the vendor-specific error code, {@code 0} when there is none
     * @param databaseMessage the database's own error text, or {@code null} when there is none
     * @param cause the underlying failure, or {@code null} when there is none
     * @param kinds the kinds the driver assigns to this failure, never {@code null}, may be empty;
     *     the set is copied and later changes to it have no effect
     * @param key the constraint or index name, or {@code null} when there is none
     * @param columns the column names, never {@code null}, may be empty; the list is copied
     * @throws NullPointerException if {@code kinds}, {@code columns} or any element of them is {@code null}
     */
    public DriverException(String message, String sqlState, int vendorCode, String databaseMessage,
            Throwable cause, Set<DriverFailureKind> kinds, String key, List<String> columns) {
        this(message, sqlState, vendorCode, databaseMessage, cause, kinds, key, null, columns);
    }

    /**
     * Creates a driver failure with the constraint name, table and columns the database reported.
     *
     * @param message the detail message, may be {@code null}; must not contain the database text
     * @param sqlState the SQL state the database reported, or {@code null} when it gave none
     * @param vendorCode the vendor-specific error code, {@code 0} when there is none
     * @param databaseMessage the database's own error text, or {@code null} when there is none
     * @param cause the underlying failure, or {@code null} when there is none
     * @param kinds the kinds the driver assigns to this failure, never {@code null}, may be empty;
     *     the set is copied and later changes to it have no effect
     * @param key the constraint or index name, or {@code null} when there is none
     * @param table the table name, or {@code null} when there is none
     * @param columns the column names, never {@code null}, may be empty; the list is copied
     * @throws NullPointerException if {@code kinds}, {@code columns} or any element of them is {@code null}
     */
    public DriverException(String message, String sqlState, int vendorCode, String databaseMessage,
            Throwable cause, Set<DriverFailureKind> kinds, String key, String table, List<String> columns) {
        this(message, sqlState, vendorCode, databaseMessage, cause, kinds, key, table, columns, true);
    }

    /**
     * Creates a driver failure and tells whether the database server raised it.
     *
     * @param message the detail message, may be {@code null}; must not contain the database text
     * @param sqlState the SQL state the database reported, or {@code null} when it gave none
     * @param vendorCode the vendor-specific error code, {@code 0} when there is none
     * @param databaseMessage the database's own error text, or {@code null} when there is none
     * @param cause the underlying failure, or {@code null} when there is none
     * @param kinds the kinds the driver assigns to this failure, never {@code null}, may be empty;
     *     the set is copied and later changes to it have no effect
     * @param key the constraint or index name, or {@code null} when there is none
     * @param table the table name, or {@code null} when there is none
     * @param columns the column names, never {@code null}, may be empty; the list is copied
     * @param isFromServer {@code false} when the driver raised the failure itself without a server
     *     answer, so the server transaction is not aborted by it
     * @throws NullPointerException if {@code kinds}, {@code columns} or any element of them is {@code null}
     */
    @Internal
    public DriverException(String message, String sqlState, int vendorCode, String databaseMessage,
            Throwable cause, Set<DriverFailureKind> kinds, String key, String table, List<String> columns,
            boolean isFromServer) {
        super(errorOf(kinds, key, table, columns), detailOf(message), cause, causeTypeOf(cause));
        this.detail = detailOf(message);
        EnumSet<DriverFailureKind> copy = copyOf(kinds);
        this.sqlState = sqlState;
        this.vendorCode = vendorCode;
        this.databaseMessage = databaseMessage;
        this.kinds = copy;
        this.isClientSide = !isFromServer;
        this.dataReason = null;
        this.hint = null;
    }

    private DriverException(DriverException origin, Throwable cause, String databaseMessage,
            DataReason dataReason, String hint) {
        super(origin.error(), origin.detail, cause, causeTypeOf(origin));
        this.detail = origin.detail;
        this.sqlState = origin.sqlState;
        this.vendorCode = origin.vendorCode;
        this.databaseMessage = databaseMessage;
        this.kinds = origin.kinds.clone();
        this.isClientSide = origin.isClientSide;
        this.dataReason = dataReason;
        this.hint = hint;
    }

    /**
     * Returns a copy of this failure with another cause, keeping the code, detail and context.
     *
     * @param cause the cause of the copy, or {@code null} for none
     * @return the copy, whose {@code causeType} context is the one of this failure
     */
    @Internal
    public DriverException withCause(Throwable cause) {
        return new DriverException(this, cause, databaseMessage, dataReason, hint);
    }

    /**
     * Returns a copy of this failure that no longer holds the database's own error text.
     *
     * @return the copy, with the same cause, code, detail, context, data reason and hint as this
     *     failure; the cause may still carry the text
     */
    @Internal
    public DriverException withoutDatabaseMessage() {
        return new DriverException(this, getCause(), null, dataReason, hint);
    }

    /**
     * Returns a copy of this failure that carries the reason of a data exception.
     *
     * @param reason the reason, or {@code null} for none
     * @return the copy, with the same cause, code, detail and context as this failure
     */
    @Internal
    public DriverException withDataReason(DataReason reason) {
        return new DriverException(this, getCause(), databaseMessage, reason, hint);
    }

    /**
     * Returns a copy of this failure that carries a hint for the message.
     *
     * @param hint the hint, or {@code null} for none
     * @return the copy, with the same cause, code, detail, context and data reason as this failure
     */
    @Internal
    public DriverException withHint(String hint) {
        return new DriverException(this, getCause(), databaseMessage, dataReason, hint);
    }

    private static String causeTypeOf(DriverException origin) {
        Object causeType = origin.context().get("causeType");
        return causeType != null ? causeType.toString() : null;
    }

    private static String detailOf(String message) {
        return message != null ? message : DEFAULT_MESSAGE;
    }

    private static String causeTypeOf(Throwable cause) {
        return cause != null ? cause.getClass().getName() : DriverException.class.getName();
    }

    private static EnumSet<DriverFailureKind> copyOf(Set<DriverFailureKind> kinds) {
        Objects.requireNonNull(kinds, "kinds");
        // EnumSet.copyOf(Collection) throws on an empty set that is not an EnumSet.
        EnumSet<DriverFailureKind> copy = EnumSet.noneOf(DriverFailureKind.class);
        for (DriverFailureKind kind : kinds) {
            copy.add(Objects.requireNonNull(kind, "kind"));
        }
        return copy;
    }

    private static DiwanError errorOf(
            Set<DriverFailureKind> kinds, String key, String table, List<String> columns) {
        return DiwanError.of(copyOf(kinds), key, table, columns);
    }

    /**
     * Creates a driver failure that carries no SQL state and no vendor code.
     *
     * <p>Meant for failures the driver detects itself, such as a duplicate column label, where the
     * database reported nothing. {@link #sqlState()} is empty and {@link #vendorCode()} is {@code 0}.
     *
     * @param message the detail message, may be {@code null}
     * @param kinds the kinds the driver assigns to this failure, never {@code null}, may be empty;
     *     the set is copied and later changes to it have no effect
     * @param cause the underlying failure, or {@code null} when there is none
     * @throws NullPointerException if {@code kinds} or any element of it is {@code null}
     */
    public DriverException(String message, Set<DriverFailureKind> kinds, Throwable cause) {
        this(message, null, 0, cause, kinds);
    }

    /**
     * Returns the database's own error text, such as {@code no such table: users}.
     *
     * <p>The text can echo the values that caused the failure, so it is not part of
     * {@link #getMessage()} and this field is not serialized. The {@linkplain #getCause() cause}
     * may still hold the same text: logging or serializing the whole exception chain shows it,
     * whatever the connection's settings.
     *
     * @return the text, or empty when the database gave none or the exception was deserialized
     */
    public Optional<String> databaseMessage() {
        return Optional.ofNullable(databaseMessage);
    }

    /**
     * Tells whether the database server raised this failure, as opposed to the driver on the client side.
     *
     * @return {@code false} only when the driver marked the failure as raised without a server answer
     */
    @Internal
    public boolean isFromServer() {
        return !isClientSide;
    }

    /**
     * Returns the description without the code prefix that {@link #getMessage()} adds.
     *
     * @return the description, {@code Database failure} when the driver gave none; never {@code null}
     */
    @Internal
    public String detail() {
        return detail;
    }

    /**
     * Returns why the database refused a value.
     *
     * <p>Only a failure that the driver classified as a data exception can have a reason, and only
     * when the database's SQL state or result code names one; SQLite has no code for overflow or
     * division by zero, so it reports none for them.
     *
     * @return the reason, or an empty optional when this is not a data exception or the driver
     *     found no reason
     */
    public Optional<DataReason> dataReason() {
        return Optional.ofNullable(dataReason);
    }

    /**
     * Returns the hint the database adds to the message of this failure, such as how to avoid it.
     *
     * @return the hint, a short sentence that starts with a space; empty when the database gave none
     */
    public Optional<String> hint() {
        return Optional.ofNullable(hint);
    }

    /**
     * Returns the SQL state the database reported.
     *
     * @return the SQL state, or an empty optional when the database gave none
     */
    public Optional<String> sqlState() {
        return Optional.ofNullable(sqlState);
    }

    /**
     * Returns the vendor-specific error code.
     *
     * @return the vendor code, {@code 0} when there is none
     */
    public int vendorCode() {
        return vendorCode;
    }

    /**
     * Returns the kinds the driver assigned to this failure.
     *
     * @apiNote Constants may be added to {@link DriverFailureKind} in later versions; callers must
     *     tolerate kinds they do not know.
     * @return an unmodifiable set in declaration order, never {@code null}, possibly empty
     */
    public Set<DriverFailureKind> kinds() {
        return Collections.unmodifiableSet(kinds);
    }

    /**
     * Tells whether the driver classified this failure as a unique constraint violation.
     *
     * @return {@code true} if the kinds include {@link DriverFailureKind#UNIQUE_VIOLATION}
     */
    public boolean isUniqueViolation() {
        return kinds.contains(DriverFailureKind.UNIQUE_VIOLATION);
    }

    /**
     * Tells whether the driver classified this failure as a foreign key constraint violation.
     *
     * @return {@code true} if the kinds include {@link DriverFailureKind#FOREIGN_KEY_VIOLATION}
     */
    public boolean isForeignKeyViolation() {
        return kinds.contains(DriverFailureKind.FOREIGN_KEY_VIOLATION);
    }

    /**
     * Tells whether the driver classified this failure as a concurrency failure.
     *
     * @return {@code true} if the kinds include {@link DriverFailureKind#CONCURRENCY}
     */
    public boolean isConcurrencyFailure() {
        return kinds.contains(DriverFailureKind.CONCURRENCY);
    }
}
