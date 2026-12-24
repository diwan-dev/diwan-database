// --- about start ---
// desc: Remembers what a save changes on a model, so a rolled back write can put it back.
// outline: of
// --- about end ---
package org.aristonis.diwan.database.eloquent;

/** What a save changes on a model, held so that a rolled back write can put it back. */
final class RememberedState {

    private RememberedState() {
    }

    /**
     * Remembers whether a model exists and was recently created, its attributes, originals and
     * changes, and the connection it is bound to or stays on.
     *
     * @param model the model, never {@code null}
     * @return the step that puts the model back, never {@code null}
     */
    static Runnable of(Model model) {
        boolean existed = model.exists;
        boolean wasCreated = model.wasRecentlyCreated;
        ModelAttributes.Snapshot attributes = model.snapshotAttributes();
        Runnable connection = model.kept.remember();
        return () -> {
            model.exists = existed;
            model.wasRecentlyCreated = wasCreated;
            model.restoreAttributes(attributes);
            connection.run();
        };
    }
}
