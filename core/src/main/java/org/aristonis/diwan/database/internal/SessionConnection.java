// --- about start ---
// desc: A connection held to one driver session for the life of a session callback.
// outline: afterCommit, afterRollback, canDeferUntilCommit, recordTableChanges, transaction,
//   beginTransaction, pretend, exactDecimalDigits, transactionLevel
// --- about end ---
package org.aristonis.diwan.database.internal;

import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.LoggedQuery;
import org.aristonis.diwan.database.PretendCallback;
import org.aristonis.diwan.database.TransactionCallback;
import org.aristonis.diwan.database.TransactionOptions;
import org.aristonis.diwan.database.TransactionScope;
import org.aristonis.diwan.database.event.TableChangeKind;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Supplier;
import org.aristonis.diwan.database.exception.internal.ConnectionErrors;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.exception.DriverException;
import org.aristonis.diwan.database.driver.DriverSession;
import org.aristonis.diwan.database.driver.RowCursor;

/**
 * A connection held to one driver session for the life of a {@link Connection#session} callback.
 *
 * <p>The session is owned by the root connection that opened it; this class never closes it.
 *
 * <p>The caller keeps the session after a transaction on it ends. If the lock wait of that
 * transaction cannot be restored, the failure is reported but the session stays open with the
 * shorter timeout until the callback ends; a failure that leaves the callback drops the session.
 *
 * <p>While a transaction of this connection runs, its commit and rollback belong to the connection
 * the transaction callback receives, so commit and rollback callbacks are refused here.
 */
final class SessionConnection extends AbstractConnection {

    private static final String ENDED_MESSAGE = "This session already ended; the connection passed to a"
            + " session callback may only be used inside that callback";
    private static final String RUNNING_MESSAGE = "A transaction is already running on this"
            + " session connection; use the connection the transaction callback receives";

    private final DriverSession session;
    private final boolean canReleaseSavepoints;
    private final CursorGuard cursorGuard = new CursorGuard();
    private final StickyScopes.Scope mark;
    private volatile boolean ended;
    private volatile boolean isStateUnknown;
    // Counts a transaction of this session as its thread's transaction on the root; the step it
    // returns takes that back.
    private final Supplier<Runnable> enterTransaction;
    // From just before an attempt begins until its commit or rollback is over, so that listeners
    // and callbacks running after it may start the next transaction.
    private volatile boolean isTransactionRunning;
    private Runnable leaveTransaction;
    // Set once the begin succeeded, so a table change reported here waits for that commit.
    private volatile TransactionalConnection running;

    SessionConnection(ConnectionSettings settings, DriverSession session, boolean canReleaseSavepoints,
            StickyScopes.Scope mark, Supplier<Runnable> enterTransaction) {
        super(settings);
        this.session = session;
        this.canReleaseSavepoints = canReleaseSavepoints;
        this.mark = mark;
        this.enterTransaction = enterTransaction;
    }

    /**
     * Tells whether a transaction begun here left the session in a state that cannot be trusted.
     *
     * @return {@code true} if a listener failure left an undo or restore step undone
     */
    boolean isStateUnknown() {
        return isStateUnknown;
    }

    /** Closes a cursor the callback left open, then refuses any further use. */
    void end() {
        try {
            cursorGuard.closeFrom(0);
        } finally {
            ended = true;
        }
    }

    /** Ends as {@link #end()} does after the callback failed, attaching a close failure to it. */
    void endAfterFailure(Throwable failure) {
        Throwable cursorFailure = cursorGuard.closeQuietlyFrom(0);
        if (cursorFailure != null) {
            Sessions.suppress(failure, cursorFailure);
        }
        ended = true;
    }

    private void ensureOpen() {
        if (ended) {
            throw ConnectionErrors.callbackConnectionEnded(ENDED_MESSAGE);
        }
    }

    @Override
    <T> T run(PendingStatement<T> statement) {
        ensureOpen();
        cursorGuard.check();
        try {
            T result = statement.runOn(session);
            if (mark != null && !statement.isPlainSelect()) {
                mark.isMarked = true;
            }
            return result;
        } catch (DriverException failure) {
            throw queryFailure(statement.sql(), statement.bindings(), failure);
        }
    }

    @Override
    RowCursor openCursor(String sql, List<Object> bindings) {
        ensureOpen();
        cursorGuard.check();
        RowCursor driverCursor;
        try {
            driverCursor = session.cursor(sql, bindings);
        } catch (DriverException failure) {
            throw queryFailure(sql, bindings, failure);
        }
        TranslatingCursor cursor = new TranslatingCursor(getName(), driverCursor,
                failure -> queryFailure(sql, bindings, failure), failure -> cursorGuard.release());
        cursorGuard.register(cursor, 0);
        return cursor;
    }

    @Override
    public <T> T transaction(TransactionCallback<T> callback) {
        return transaction(callback, 1);
    }

    // Retries reuse the held session: giving it up would lose the settings the session exists for.
    @Override
    public <T> T transaction(TransactionCallback<T> callback, TransactionOptions options) {
        Objects.requireNonNull(callback, "callback");
        Objects.requireNonNull(options, "options");
        ensureOpen();
        // A second begin would not nest: on some drivers its commit would commit the outer writes.
        if (isTransactionRunning) {
            throw ConnectionErrors.transactionAlreadyActive(RUNNING_MESSAGE);
        }
        // After-rollback work of a failed attempt waits until the whole call is over, as on the root.
        List<Runnable> deferred = new ArrayList<>();
        T result = null;
        Throwable failure = null;
        try {
            result = attempts(callback, options, deferred);
        } catch (Throwable attemptFailure) {
            failure = attemptFailure;
        }
        TransactionState.runDeferred(deferred, failure);
        return result;
    }

    private <T> T attempts(TransactionCallback<T> callback, TransactionOptions options,
            List<Runnable> deferred) {
        return TransactionRetries.run(options.attempts(), settings().retryPolicy(), () -> begin(options),
                state -> attempt(state, callback, deferred));
    }

    private <T> T attempt(TransactionState state, TransactionCallback<T> callback, List<Runnable> deferred) {
        TransactionalConnection connection = new TransactionalConnection(settings(), state);
        running = connection;
        T result;
        try {
            result = runAttempt(connection, callback);
        } catch (Throwable failure) {
            // The event keeps its place in the order; the callbacks wait for the end of the call.
            Throwable eventFailure = TransactionState.fireOutermostEnd(connection, false);
            if (eventFailure != null) {
                Sessions.suppress(failure, eventFailure);
            }
            deferred.add(TransactionState.afterEnd(connection, false, false));
            throw failure;
        }
        deferred.add(TransactionState.afterEnd(connection, true, true));
        // Committed already, so a wait that cannot be taken back is thrown, not rolled back.
        Throwable restoreFailure = state.restoreLockWait();
        if (restoreFailure != null) {
            Sessions.rethrow(restoreFailure);
        }
        return result;
    }

    private TransactionState begin(TransactionOptions options) {
        cursorGuard.check();
        TransactionBegin begin = new TransactionBegin(session);
        leaveTransaction = enterTransaction.get();
        isTransactionRunning = true;
        try {
            // The caller owns this session. A failed undo or restore is attached to the failure, and
            // the session is dropped when that failure ends the session callback.
            return begin.run(options, canReleaseSavepoints, cursorGuard, mark, settings());
        } catch (DriverException failure) {
            finishTransaction();
            if (begin.isListenerFailed() && begin.isUnclean()) {
                isStateUnknown = true;
            }
            throw queryFailure("begin", Collections.<Object>emptyList(), failure);
        } catch (Throwable failure) {
            finishTransaction();
            if (begin.isListenerFailed() && begin.isUnclean()) {
                isStateUnknown = true;
            }
            throw failure;
        }
    }

    private <T> T runAttempt(TransactionalConnection connection, TransactionCallback<T> callback) {
        try {
            T result = callback.run(connection);
            connection.closeOpenChild();
            connection.commitOutermost();
            return result;
        } catch (Throwable failure) {
            try {
                connection.rollbackOutermost();
            } catch (Throwable rollbackFailure) {
                Sessions.suppress(failure, rollbackFailure);
            }
            Throwable restoreFailure = connection.state().restoreLockWait();
            if (restoreFailure != null) {
                Sessions.suppress(failure, restoreFailure);
            }
            throw failure;
        } finally {
            finishTransaction();
            connection.end();
        }
    }

    // Runs before the end events and callbacks, so they may use the root connection again.
    private void finishTransaction() {
        running = null;
        isTransactionRunning = false;
        leaveTransaction.run();
    }

    @Override
    public void afterCommit(Runnable callback) {
        refuseCallbackWhileRunning("afterCommit", callback);
        super.afterCommit(callback);
    }

    @Override
    public void afterRollback(Runnable callback) {
        refuseCallbackWhileRunning("afterRollback", callback);
        super.afterRollback(callback);
    }

    private void refuseCallbackWhileRunning(String method, Runnable callback) {
        Objects.requireNonNull(callback, "callback");
        if (isTransactionRunning) {
            throw ConnectionErrors.callbackOnWrongConnection(method + " was called on a session connection"
                    + " while its own transaction runs; register the callback on the connection the"
                    + " transaction callback receives", getName());
        }
    }

    @Override
    public boolean canDeferUntilCommit() {
        return !isTransactionRunning;
    }

    // A savepoint of the running transaction, so the reported change waits for that commit.
    @Override
    void transactionForReport(TransactionCallback<Void> work) {
        TransactionalConnection transaction = running;
        if (transaction != null) {
            transaction.transaction(work);
        } else {
            super.transactionForReport(work);
        }
    }

    @Override
    void recordTableChanges(Map<String, Set<TableChangeKind>> changes) {
        TransactionalConnection transaction = running;
        if (transaction != null) {
            transaction.recordTableChanges(changes);
        } else {
            super.recordTableChanges(changes);
        }
    }

    /**
     * {@inheritDoc}
     *
     * @throws DiwanDatabaseException always, with code {@code TRANSACTION_API_NOT_AVAILABLE_IN_SESSION}: a scope may
     *     outlive the session callback; use
     *     {@link #transaction(TransactionCallback)} inside a session
     */
    @Override
    public TransactionScope beginTransaction() {
        throw ConnectionErrors.transactionApiNotAvailableInSession(
                "beginTransaction is not available inside a session; use transaction(callback)");
    }

    @Override
    public List<LoggedQuery> pretend(PretendCallback callback) {
        ensureOpen();
        return PretendConnection.record(settings(), callback);
    }

    @Override
    public OptionalInt exactDecimalDigits() {
        ensureOpen();
        return session.exactDecimalDigits();
    }

    @Override
    public int transactionLevel() {
        return 0;
    }
}
