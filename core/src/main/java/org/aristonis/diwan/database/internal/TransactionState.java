// --- about start ---
// desc: Holds what every connection of one transaction shares, such as the session and the
//   rollback-only flag.
// outline: combine
// --- about end ---
package org.aristonis.diwan.database.internal;

import org.aristonis.diwan.database.event.TransactionPhase;
import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.event.ConnectionEvents;
import org.aristonis.diwan.database.event.TransactionEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.driver.DriverSession;
import org.aristonis.diwan.database.exception.DriverException;

/**
 * Holds what every connection of one transaction shares: the session, the current depth, the
 * rollback-only flag, the first concurrency failure raised on the session, the guard of its open
 * cursor and the after-commit and after-rollback callbacks registered on it. The callbacks belong to
 * one attempt: a retry opens a new state with new callbacks. Confined to one thread at a time; the
 * mutable fields are volatile so a scope handed to another thread (for example to be closed there)
 * sees the latest values.
 */
@Internal
public final class TransactionState {

    static final String ROLLBACK_ONLY_MESSAGE = "The transaction is rollback-only: a concurrency failure or a failed"
            + " rollback to a savepoint means the database may have dropped it; let the failure reach the outermost"
            + " transaction so it rolls back";

    static final String ABORTED_MESSAGE = "The transaction was aborted by a failed statement; roll back (or roll back"
            + " to the savepoint) first";

    private static final String SAVEPOINT_PREFIX = "diwan_";

    private final DriverSession session;
    private final boolean external;
    private final boolean canReleaseSavepoints;
    private volatile int depth = 1;
    private volatile boolean rollbackOnly;
    private volatile Throwable concurrencyFailure;
    private volatile Abort abort = Abort.NONE;
    private volatile boolean commitAttempted;
    private volatile boolean commitOutcomeUnknown;
    private volatile boolean rolledBack;
    private final TransactionCallbacks callbacks = new TransactionCallbacks();
    private final Map<Integer, Integer> savepointsByLevel = new HashMap<>();
    private final CursorGuard cursorGuard;
    private volatile LockWaitBegin.Handle lockWait;
    private volatile StickyScopes.Scope stickyMark;

    TransactionState(DriverSession session, boolean external, boolean canReleaseSavepoints) {
        this(session, external, canReleaseSavepoints, new CursorGuard());
    }

    /** Creates the state of a transaction on a session whose cursor guard already exists. */
    TransactionState(DriverSession session, boolean external, boolean canReleaseSavepoints,
            CursorGuard cursorGuard) {
        this.cursorGuard = cursorGuard;
        this.session = session;
        this.external = external;
        this.canReleaseSavepoints = canReleaseSavepoints;
        if (external) {
            // Level 1 already holds OUTERMOST_SAVEPOINT.
            savepointsByLevel.put(1, 1);
        }
    }

    /** Records the lock wait applied to this transaction, so its end can take it back. */
    final void setLockWait(LockWaitBegin.Handle handle) {
        this.lockWait = handle;
    }

    /** Records the sticky scope this transaction marks once a statement other than a plain select succeeds in it. */
    final void setStickyMark(StickyScopes.Scope mark) {
        this.stickyMark = mark;
    }

    /** Marks the recorded sticky scope when the statement that just ran is not a plain select. */
    final void noteRun(PendingStatement<?> statement) {
        StickyScopes.Scope mark = stickyMark;
        if (mark != null && !statement.isPlainSelect()) {
            mark.isMarked = true;
        }
    }

    /** Takes back the lock wait of this transaction once; returns a failure instead of throwing it. */
    final Throwable restoreLockWait() {
        LockWaitBegin.Handle handle = lockWait;
        return handle == null ? null : handle.restore();
    }

    /** Name of the savepoint that starts level 1 inside an external transaction. */
    static final String OUTERMOST_SAVEPOINT = SAVEPOINT_PREFIX + 1;

    /**
     * Returns a savepoint name unique within the session. A savepoint rolled back to stays alive,
     * so a later savepoint at the same level needs a new name: the first at a level is
     * {@code diwan_<level>}, later ones {@code diwan_<level>_<n>}.
     */
    synchronized String nextSavepointName(int level) {
        int used = savepointsByLevel.getOrDefault(level, 0);
        savepointsByLevel.put(level, used + 1);
        return used == 0 ? SAVEPOINT_PREFIX + level : SAVEPOINT_PREFIX + level + "_" + used;
    }

    /** Returns the guard of the session's one open cursor, shared with a session callback. */
    CursorGuard cursorGuard() {
        return cursorGuard;
    }

    DriverSession session() {
        return session;
    }

    boolean isExternal() {
        return external;
    }

    boolean canReleaseSavepoints() {
        return canReleaseSavepoints;
    }

    int depth() {
        return depth;
    }

    void setDepth(int depth) {
        this.depth = depth;
    }

    boolean isRollbackOnly() {
        return rollbackOnly;
    }

    void markRollbackOnly() {
        rollbackOnly = true;
    }

    /**
     * Records that a statement or savepoint command on this transaction's own session failed with a
     * concurrency failure, keeping only the first one, and marks the transaction rollback-only.
     */
    void recordConcurrencyFailure(Throwable failure) {
        if (concurrencyFailure == null) {
            concurrencyFailure = failure;
        }
        rollbackOnly = true;
    }

    /** Returns the first concurrency failure raised on this session, or {@code null} when none was. */
    Throwable concurrencyFailure() {
        return concurrencyFailure;
    }

    /** Tells whether a concurrency failure on this transaction's own session makes a retry worthwhile. */
    boolean hasOwnConcurrencyFailure() {
        return concurrencyFailure != null;
    }

    /** Returns the lowest level a failed statement aborted, or {@code 0} when none did. */
    int abortedLevel() {
        return abort.level;
    }

    /** Returns the first failure that aborted the transaction, or {@code null} when none did. */
    Throwable abortFailure() {
        return abort.failure;
    }

    /** Records an abort at {@code level}, keeping the lowest level and the first failure. */
    synchronized void markAborted(int level, Throwable failure) {
        Abort current = abort;
        abort = new Abort(current.level == 0 || level < current.level ? level : current.level,
                current.failure == null ? failure : current.failure);
    }

    /** Clears the abort when it was recorded at {@code level} or deeper, as a rollback to that level undoes it. */
    synchronized void clearAbortedFrom(int level) {
        if (abort.level >= level) {
            abort = Abort.NONE;
        }
    }

    /** The abort level and its first failure, replaced as one unit so a reader sees a consistent pair. */
    private static final class Abort {

        static final Abort NONE = new Abort(0, null);

        final int level;
        final Throwable failure;

        Abort(int level, Throwable failure) {
            this.level = level;
            this.failure = failure;
        }
    }

    /** Records that the commit was sent: from here on the outcome may be unknown, so no retry. */
    void markCommitAttempted() {
        commitAttempted = true;
    }

    /**
     * Records that the commit failed with a serialization failure (SQLSTATE 40001). The server has
     * already rolled the transaction back, so it counts as never committed and as failed by a
     * concurrency conflict, which lets the attempts loop run it again.
     */
    void markCommitRefused(Throwable error) {
        commitAttempted = false;
        recordConcurrencyFailure(error);
    }

    /** Records whether a failed commit may still have landed. */
    void noteCommitFailure(DriverException failure) {
        commitOutcomeUnknown = failure.kinds().contains(DriverFailureKind.COMMIT_OUTCOME_UNKNOWN)
                || failure.sqlState().filter("08007"::equals).isPresent();
    }

    boolean isCommitAttempted() {
        return commitAttempted;
    }

    /** Returns the callbacks registered for after the commit or the rollback of this transaction. */
    TransactionCallbacks callbacks() {
        return callbacks;
    }

    /** Records that the rollback command of the outermost level succeeded. */
    void markRolledBack() {
        rolledBack = true;
    }

    boolean isRolledBack() {
        return rolledBack;
    }

    /** Tells the listeners of {@code settings} that a transaction phase happened at {@code level}. */
    static void fire(ConnectionSettings settings, TransactionPhase phase, int level, boolean isSavepoint) {
        ConnectionEvents events = settings.events();
        if (events.isActive()) {
            events.transaction(phase, new TransactionEvent(settings.name(), level, isSavepoint));
        }
    }

    /** Keeps {@code earlier} as the failure and attaches {@code later} to it; either may be {@code null}. */
    @Internal
    public static Throwable combine(Throwable earlier, Throwable later) {
        if (earlier == null) {
            return later;
        }
        if (later != null) {
            Sessions.suppress(earlier, later);
        }
        return earlier;
    }

    /** Runs every runner in order and returns the first failure with the later ones attached, or {@code null}. */
    static Throwable runAll(List<Runnable> runners) {
        Throwable failure = null;
        for (Runnable runner : runners) {
            try {
                runner.run();
            } catch (Throwable runnerFailure) {
                failure = combine(failure, runnerFailure);
            }
        }
        return failure;
    }

    /**
     * Runs the work deferred to the end of a transaction call, then throws {@code failure} with a
     * failure of that work attached, or else the failure of the work itself.
     */
    static void runDeferred(List<Runnable> deferred, Throwable failure) {
        Throwable thrown = combine(failure, runAll(deferred));
        if (thrown != null) {
            Sessions.throwUnchanged(thrown);
        }
    }

    // The work that runs once the call is over: the attempt's callbacks, and its end event unless
    // it already fired; the first failure is rethrown.
    static Runnable afterEnd(TransactionalConnection connection, boolean isCommitted,
            boolean isFiring) {
        return () -> {
            Throwable failure = finishOutermost(connection, isCommitted, isFiring);
            if (failure != null) {
                Sessions.throwUnchanged(failure);
            }
        };
    }

    /**
     * Runs once the outermost level of {@code connection} ended and its session was given back: tells
     * the listeners (a rollback only when its command worked) and runs the after-commit or
     * after-rollback callbacks. Returns the first failure, or {@code null}.
     */
    static Throwable finishOutermost(TransactionalConnection connection, boolean isCommitted) {
        return finishOutermost(connection, isCommitted, true);
    }

    // A retried attempt reports its rollback at once, so events keep the order the database saw;
    // its callbacks still wait until the whole transaction call is over.
    static Throwable finishOutermost(TransactionalConnection connection, boolean isCommitted,
            boolean isFiring) {
        Throwable failure = isFiring ? fireOutermostEnd(connection, isCommitted) : null;
        TransactionCallbacks callbacks = connection.state().callbacks();
        List<Runnable> runners = new ArrayList<>();
        // Taken before the rollback drops them: after an unknown outcome the rows may have
        // changed, and an extra invalidation is harmless where a missed one leaves stale data.
        if (isCommitted || connection.state().commitOutcomeUnknown) {
            runners.add(callbacks.drainTables(connection.settings()));
        }
        if (isCommitted) {
            runners.add(callbacks.drainCommitted());
        } else {
            callbacks.rollbackLevel(1);
        }
        runners.add(callbacks.drainRolledBack());
        // Callbacks run after the transaction, so a switch around the commit does not cover them.
        ConnectionEvents events = connection.settings().events();
        return combine(failure, events.withRowChangesOn(() -> runAll(runners)));
    }

    /**
     * Runs the restore steps when the outermost level did not commit, then tells the listeners how
     * it ended. A listener of the ROLLED_BACK phase on the root path runs before the thread leaves
     * the transaction, so SQL it sends on the root connection is refused in strict mode.
     *
     * @return the first failure of a step or a listener with the later ones attached, or
     *     {@code null}
     */
    static Throwable fireOutermostEnd(TransactionalConnection connection, boolean isCommitted) {
        // Not only after a rollback that worked: without a commit the rows must count as not written.
        Throwable failure = isCommitted ? null : connection.state().callbacks().undoLevel(1);
        try {
            if (isCommitted) {
                connection.settings().events().withRowChangesOn(() -> {
                    connection.fire(TransactionPhase.COMMITTED, 1);
                    return null;
                });
            } else if (connection.state().isRolledBack()) {
                connection.fire(TransactionPhase.ROLLED_BACK, 1);
            }
        } catch (Throwable listenerFailure) {
            failure = combine(failure, listenerFailure);
        }
        return failure;
    }

    /**
     * Undoes a transaction or savepoint that was just opened when a listener refused it, attaching a
     * failure of the undo to {@code failure}.
     *
     * @return {@code true} if the undo failed, which leaves the session in an unknown state
     */
    static boolean undoBegin(DriverSession session, boolean isExternal, Throwable failure) {
        try {
            if (isExternal) {
                session.rollbackToSavepoint(OUTERMOST_SAVEPOINT);
            } else {
                session.rollback();
            }
            return false;
        } catch (Throwable undoFailure) {
            Sessions.suppress(failure, undoFailure);
            return true;
        }
    }
}
