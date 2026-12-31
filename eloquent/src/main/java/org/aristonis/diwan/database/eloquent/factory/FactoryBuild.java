// --- about start ---
// desc: Runs one factory call by making models, creating their children and inserting their
//   rows.
// --- about end ---
package org.aristonis.diwan.database.eloquent.factory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import org.aristonis.diwan.database.eloquent.Model;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;

/**
 * Builds models for one run: makes them, creates them with their children, and inserts their rows.
 */
final class FactoryBuild {

    private FactoryBuild() {
    }

    /**
     * Makes one unsaved model and runs the after-making hooks on it.
     *
     * @param spec the settings of the factory, never {@code null}
     * @param run the frame of the run, never {@code null}
     * @param index the position of the model, from zero
     * @param <M> the model type
     * @return the model, never {@code null}
     */
    static <M extends Model> M makeOne(FactorySpec<M> spec, FactoryRun run, int index) {
        M model = spec.effectiveQuery().newModel();
        // A model that is going to be created is filled and hooked on the connection it is saved on.
        run.through(model, () -> {
            model.forceFill(FactoryRows.row(spec, index, run));
            for (BiConsumer<M, Model> hook : spec.afterMaking()) {
                hook.accept(model, run.parent());
            }
            return true;
        });
        return model;
    }

    /**
     * Checks that a model has a single key column, which a factory needs to bind a key.
     *
     * @param model the model to check, never {@code null}
     * @throws DiwanDatabaseException if the model has a composite key
     */
    static void requireSingleKey(Model model) {
        if (model.isCompositeKey()) {
            // The call throws the composite-key refusal; the factory package cannot reach keyColumns().
            model.getKeyName();
        }
    }

    /**
     * Makes one model, saves it, creates its children, then runs the after-creating hooks on it.
     *
     * @param spec the settings of the factory, never {@code null}
     * @param run the frame of the run, never {@code null}
     * @param index the position of the model, from zero
     * @param <M> the model type
     * @return the saved model, never {@code null}
     * @throws DiwanDatabaseException if a model event hook stopped the save or no row was stored
     */
    static <M extends Model> M createOne(FactorySpec<M> spec, FactoryRun run, int index) {
        M model = makeOne(spec, run, index);
        if (!run.through(model, model::save) || !model.exists()) {
            throw FactoryErrors.factorySaveFailed("Saving [" + model.getClass().getName()
                    + "] was stopped by a model event hook or stored no row", model.getClass().getName());
        }
        FactoryChildren.createFor(model, spec, run);
        for (BiConsumer<M, Model> hook : spec.afterCreating()) {
            hook.accept(model, run.parent());
        }
        return model;
    }

    /**
     * Makes a number of unsaved models.
     *
     * @param spec the settings of the factory, never {@code null}
     * @param run the frame of the run, never {@code null}
     * @param count the number of models, below 1 for none
     * @param <M> the model type
     * @return a new mutable list the caller owns, empty when {@code count} is below 1
     */
    static <M extends Model> List<M> makeList(FactorySpec<M> spec, FactoryRun run, int count) {
        List<M> out = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            out.add(makeOne(spec, run, i));
        }
        return out;
    }

    /**
     * Creates a number of models.
     *
     * @param spec the settings of the factory, never {@code null}
     * @param run the frame of the run, never {@code null}
     * @param count the number of models, below 1 for none
     * @param <M> the model type
     * @return a new mutable list the caller owns, empty when {@code count} is below 1
     * @throws DiwanDatabaseException if a model event hook stopped a save or no row was stored
     */
    static <M extends Model> List<M> createList(FactorySpec<M> spec, FactoryRun run, int count) {
        List<M> out = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            out.add(createOne(spec, run, i));
        }
        return out;
    }

    /**
     * Inserts a number of rows in one statement, with no model, hook or child.
     *
     * @param spec the settings of the factory, never {@code null}
     * @param run the frame of the run, never {@code null}
     * @param count the number of rows, below 1 for none
     * @param <M> the model type
     * @throws DiwanDatabaseException if the rows do not have the same keys
     */
    static <M extends Model> void insert(FactorySpec<M> spec, FactoryRun run, int count) {
        List<Map<String, Object>> rows = FactoryRows.rows(spec, run, count);
        if (rows.isEmpty()) {
            return;
        }
        spec.effectiveQuery().query().fillAndInsert(rows);
    }
}
