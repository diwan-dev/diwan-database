// --- about start ---
// desc: The loan of a transaction's query factory to a model, for as long as the work runs.
// outline: tiedTo, live, rolledBack, factory, covers, outer, name, settleAfter, rollBack
// --- about end ---
package org.aristonis.diwan.database.eloquent.internal;

import java.util.Objects;
import java.util.function.Supplier;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.query.QueryFactory;

/**
 * A transaction's query factory, lent to a model while one piece of work runs. A model made or
 * read from one on a loan carries the loan next to its own connection: it uses the transaction
 * while the loan is open and its own connection after the commit. After a rollback it keeps the
 * loan's ended factory, so a use of it fails. Loans chain to the one open before them.
 *
 * <p>Internal: not API.
 */
@Internal
public final class FactoryLoan {

    private enum State {
        OPEN, ENDED, ROLLED_BACK
    }

    // Both are dropped on release, so a kept model holds no finished transaction.
    private volatile QueryFactory factory;
    private volatile Connection openedOn;
    private final FactoryLoan outer;
    private final String name;
    private volatile State state = State.OPEN;

    /**
     * Opens a loan.
     *
     * @param factory the factory of the transaction, never {@code null}
     * @param openedOn the connection the transaction was opened on, never {@code null}
     * @param outer the loan open before this one, or {@code null}
     * @param name the connection name a model inserted by the work keeps, or {@code null}
     * @throws NullPointerException if {@code factory} or {@code openedOn} is {@code null}
     */
    public FactoryLoan(QueryFactory factory, Connection openedOn, FactoryLoan outer, String name) {
        this.factory = Objects.requireNonNull(factory, "factory");
        this.openedOn = Objects.requireNonNull(openedOn, "openedOn");
        this.outer = outer;
        this.name = name;
    }

    /**
     * Ties the loan to the transaction its work runs in, which may be rolled back after the work
     * has returned: a rollback marks the loan, a commit releases it. Call it before the work. A
     * connection that cannot report its commit leaves the loan unreleased.
     *
     * @param callback the transaction's callback connection, never {@code null}
     * @return this loan
     */
    public FactoryLoan tiedTo(Connection callback) {
        callback.afterRollback(this::rollBack);
        if (callback.canDeferUntilCommit()) {
            callback.afterCommit(this::release);
        }
        return this;
    }

    // A recorder of pretend() runs a commit callback at once, while the work still needs it.
    private void release() {
        if (state == State.ENDED) {
            factory = null;
            openedOn = null;
        }
    }

    /**
     * Returns this loan or the nearest outer one that is open.
     *
     * @return the loan, or {@code null} when none is open
     */
    public FactoryLoan live() {
        FactoryLoan loan = this;
        while (loan != null && loan.state != State.OPEN) {
            loan = loan.outer;
        }
        return loan;
    }

    /**
     * Returns this loan or the nearest outer one that was rolled back.
     *
     * @return the loan, or {@code null} when none was
     */
    public FactoryLoan rolledBack() {
        for (FactoryLoan loan = this; loan != null; loan = loan.outer) {
            if (loan.state == State.ROLLED_BACK) {
                return loan;
            }
        }
        return null;
    }

    /**
     * Returns the lent factory of a loan that is open, ended or rolled back.
     *
     * @return the factory, never {@code null}
     * @throws IllegalStateException if the commit has released the loan
     */
    public QueryFactory factory() {
        QueryFactory held = factory;
        if (held == null) {
            throw new IllegalStateException("The loan was released after its commit");
        }
        return held;
    }

    /**
     * Tells whether the transaction of this loan, or of one outside it, covers a connection: the
     * one it was opened on, or the lent one.
     *
     * @param connection the connection, never {@code null}
     * @return whether work on it belongs to the transaction
     */
    public boolean covers(Connection connection) {
        Objects.requireNonNull(connection, "connection");
        for (FactoryLoan loan = this; loan != null; loan = loan.outer) {
            QueryFactory held = loan.factory;
            if (connection == loan.openedOn
                    || held != null && connection == held.connection()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Returns the loan open before this one.
     *
     * @return the loan, or {@code null}
     */
    public FactoryLoan outer() {
        return outer;
    }

    /**
     * Returns the connection name a model inserted by the work keeps.
     *
     * @return the name, or {@code null}
     */
    public String name() {
        return name;
    }

    /**
     * Runs the work of this loan, then settles it: ended when the work returns, rolled back when
     * it throws.
     *
     * @param <R> the type of the result
     * @param work the work, never {@code null}
     * @return the result of the work
     */
    public <R> R settleAfter(Supplier<R> work) {
        boolean isReturned = false;
        try {
            R result = work.get();
            isReturned = true;
            return result;
        } finally {
            state = isReturned ? State.ENDED : State.ROLLED_BACK;
        }
    }

    /** Marks the loan rolled back, also after its work has returned and the commit failed. */
    public void rollBack() {
        state = State.ROLLED_BACK;
    }
}
