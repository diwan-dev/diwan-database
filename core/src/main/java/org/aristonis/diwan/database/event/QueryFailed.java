// --- about start ---
// desc: Describes a statement that failed, with the failure about to reach the caller.
// outline: sql, bindings, exception, redacted
// --- about end ---
package org.aristonis.diwan.database.event;

import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.exception.internal.ConnectionErrors;
import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.QueryKind;
import org.aristonis.diwan.database.exception.QueryException;
import org.aristonis.diwan.database.internal.Bindings;
import org.aristonis.diwan.database.internal.FailureRedaction;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Describes a statement that failed.
 *
 * <p>Instances are immutable and safe to share between threads, provided the binding values
 * themselves are not changed.
 */
public final class QueryFailed {

    private final String connectionName;
    private final QueryKind kind;
    private final String sql;
    private final List<Object> bindings;
    private final Duration time;
    private final int transactionLevel;
    private final QueryException exception;

    /**
     * Creates an event; the binding list and every {@code byte[]} in it are copied.
     *
     * @param connectionName the connection's name, never {@code null}
     * @param kind the kind of statement, never {@code null}
     * @param sql the SQL, never {@code null}
     * @param bindings the binding values, never {@code null}
     * @param time how long the statement took, never {@code null}
     * @param transactionLevel the transaction depth, 0 outside a transaction
     * @param exception the failure, never {@code null}
     * @throws DiwanDatabaseException with code {@code INVALID_DURATION} if {@code time} is negative, or
     *     {@code INVALID_TRANSACTION_LEVEL} if {@code transactionLevel} is negative
     */
    @Internal
    public QueryFailed(String connectionName, QueryKind kind, String sql, List<?> bindings, Duration time,
            int transactionLevel, QueryException exception) {
        this.connectionName = Objects.requireNonNull(connectionName, "connectionName");
        this.kind = Objects.requireNonNull(kind, "kind");
        this.sql = Objects.requireNonNull(sql, "sql");
        this.bindings = Collections.unmodifiableList(Bindings.copyArrays(Objects.requireNonNull(bindings, "bindings")));
        this.time = Objects.requireNonNull(time, "time");
        if (time.isNegative()) {
            throw ConnectionErrors.invalidDuration("time must not be negative");
        }
        if (transactionLevel < 0) {
            throw ConnectionErrors.invalidTransactionLevel("transactionLevel must not be negative");
        }
        this.transactionLevel = transactionLevel;
        this.exception = Objects.requireNonNull(exception, "exception");
    }

    /**
     * Returns the name of the connection that ran the statement.
     *
     * @return the name, never {@code null}
     */
    public String connectionName() {
        return connectionName;
    }

    /**
     * Returns which kind of call ran the statement.
     *
     * @return the kind, never {@code null}
     */
    public QueryKind kind() {
        return kind;
    }

    /**
     * Returns the statement.
     *
     * @return the SQL, never {@code null}
     */
    public String sql() {
        return sql;
    }

    /**
     * Returns the binding values.
     *
     * @return an unmodifiable list in positional order, never {@code null}, elements may be
     *     {@code null}; {@code byte[]} values are copies
     */
    public List<Object> bindings() {
        return Collections.unmodifiableList(Bindings.copyArrays(bindings));
    }

    /**
     * Returns how long the statement ran before it failed.
     *
     * @return the time, never {@code null} and never negative
     */
    public Duration time() {
        return time;
    }

    /**
     * Returns the transaction nesting level the statement ran at.
     *
     * @return the level, where 0 means outside any transaction
     */
    public int transactionLevel() {
        return transactionLevel;
    }

    /**
     * Returns the failure that is about to reach the caller.
     *
     * @apiNote A listener that throws while handling this event has its exception added to this
     *     one as a suppressed exception. On an event from {@link #redacted()} this is the masked
     *     copy described there.
     * @return the exception, never {@code null}
     */
    public QueryException exception() {
        return exception;
    }

    /**
     * Returns a copy that gives no bound value away, neither through its bindings nor through its
     * exception. This event and its exception stay as they are.
     *
     * <p>The copy's exception has the same type, code, context, SQL, connection name, SQL state,
     * vendor code, data reason, hint and stack trace, with one {@code "?"} per binding and a message
     * without values or the database's own error text. Its driver failure holds no database text.
     * Every exception below that failure, and every suppressed one, is replaced by a copy that keeps
     * only the class name (as its message), the SQL state, the vendor code and the stack trace. A very
     * long or branching failure is cut off rather than copied in full.
     *
     * <p>The SQL text is not masked, so a value written into the statement itself stays. The message
     * of the driver failure is kept: a third-party driver that puts values in it keeps them. The
     * constraint, table and column names the database reports are kept too, so a trigger that puts a
     * value into one of those names shows it. A listener failure that is added to the original
     * exception later is on the original only.
     *
     * @return a new event with a masked exception and one {@code "?"} per binding, never
     *     {@code null}
     */
    public QueryFailed redacted() {
        List<Object> masked = new ArrayList<Object>(Collections.nCopies(bindings.size(), "?"));
        return new QueryFailed(connectionName, kind, sql, masked, time, transactionLevel,
                FailureRedaction.redact(exception));
    }

    /**
     * Describes the event without the binding values, which can hold personal data.
     *
     * @return a short text with the kind, connection name, SQL and binding count, never {@code null}
     */
    @Override
    public String toString() {
        return "QueryFailed[" + kind + " on " + connectionName + ": " + sql + " [" + bindings.size()
                + " bindings], " + time.toMillis() + " ms]";
    }
}
