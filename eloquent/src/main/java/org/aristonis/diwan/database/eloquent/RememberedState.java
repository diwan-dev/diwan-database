// --- about start ---
// desc: Remembers what a write changes on a model, so a rolled back write can put it back.
// outline: snapshot, applyTo, of
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import java.util.function.Consumer;
import org.aristonis.diwan.database.eloquent.internal.FactoryLoan;

/**
 * What a write changes on a model, at one moment: whether it exists and was recently created, its
 * attributes, originals and changes, and the connection it is bound to or stays on. It holds no
 * reference to the model, so it can be kept without keeping the model alive.
 */
final class RememberedState {

    private final boolean existed;
    private final boolean wasCreated;
    private final ModelAttributes.Snapshot attributes;
    private final Consumer<KeptConnection> connection;

    private RememberedState(Model model, ModelAttributes.Snapshot taken) {
        existed = model.exists;
        wasCreated = model.wasRecentlyCreated;
        attributes = taken;
        connection = model.kept.rememberBinding();
    }

    /**
     * Reads a model's state now, running no cast, so it never fails on a value the write itself
     * may repair or never encode. It leaves out the loan the model may carry: a loan put back later
     * would hold the model on a transaction that has ended.
     *
     * @param model the model, never {@code null}
     * @return the state, never {@code null}
     */
    static RememberedState snapshot(Model model) {
        return new RememberedState(model, model.storedSnapshot());
    }

    /**
     * Puts a model back to this state and leaves its loan as it is.
     *
     * @param model the model the state was read from, never {@code null}
     */
    void applyTo(Model model) {
        model.exists = existed;
        model.wasRecentlyCreated = wasCreated;
        model.restoreAttributes(attributes);
        connection.accept(model.kept);
    }

    /**
     * Remembers a model's state and its loan, for a write that is undone as soon as it fails.
     * Cast objects are written back first.
     *
     * @param model the model, never {@code null}
     * @return the step that puts the model back, never {@code null}
     */
    static Runnable of(Model model) {
        RememberedState state = new RememberedState(model, model.snapshotAttributes());
        FactoryLoan loan = model.kept.loan();
        return () -> {
            state.applyTo(model);
            model.kept.borrow(loan);
        };
    }
}
