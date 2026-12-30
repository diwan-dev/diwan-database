// --- about start ---
// desc: Holds the per-call context of one terminal factory call, shared across nested creation
//   levels, and puts each new model on the connection of the models it is created for.
// --- about end ---
package org.aristonis.diwan.database.eloquent.factory;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import org.aristonis.diwan.database.eloquent.Model;
import org.aristonis.diwan.database.eloquent.internal.Access;
import org.aristonis.diwan.database.eloquent.exception.internal.ModelErrors;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;

/**
 * The context of one terminal call: one frame per level of nested creation, all sharing one recycle
 * pool, one position per model class and one random generator.
 *
 * <p>A run is built for each terminal call and dropped at its end, so nothing is stored in a
 * factory. A frame is used by one thread.
 */
final class FactoryRun {

    /**
     * The deepest level of nested creation, where the top factory is level zero.
     */
    static final int MAX_DEPTH = 32;

    private final Shared shared;
    private final int depth;
    private final Model parent;
    // The models a new one takes its connection from, nearest first.
    private final List<Model> origins;
    private final Map<ForLink, Model> owners = new IdentityHashMap<>();

    private FactoryRun(Shared shared, int depth, Model parent, List<Model> origins) {
        this.shared = shared;
        this.depth = depth;
        this.parent = parent;
        this.origins = origins;
    }

    /**
     * Starts the top frame of a terminal call at depth zero, with no parent.
     *
     * @param top the relation settings of the factory the call was made on, never {@code null}
     * @param databaseFree whether the call must not touch the database
     * @return the frame, never {@code null}
     * @throws NullPointerException if {@code top} is {@code null}
     */
    static FactoryRun start(FactoryRelations top, boolean databaseFree) {
        return new FactoryRun(new Shared(Objects.requireNonNull(top, "relations"), databaseFree), 0, null,
                Collections.emptyList());
    }

    /**
     * Returns a frame one level deeper, with its own owner cache. A parent replaces the origins,
     * as it was saved on the connection it took from them.
     *
     * @param newParent the model the nested models are created under, or {@code null} for none
     * @param modelClassName the class name of the models about to be created, for the error message
     * @return the frame, never {@code null}
     * @throws DiwanDatabaseException if the new depth is above {@link #MAX_DEPTH}
     */
    FactoryRun nested(Model newParent, String modelClassName) {
        if (depth + 1 > MAX_DEPTH) {
            throw FactoryErrors.factoryRecursionLimit("Creating [" + modelClassName + "] is nested more than " + MAX_DEPTH
                    + " levels deep; the factories create each other", MAX_DEPTH);
        }
        return new FactoryRun(shared, depth + 1, newParent,
                newParent == null ? origins : Collections.singletonList(newParent));
    }

    /**
     * Returns a frame at the same level whose models take their connection from a model first,
     * then from the origins of this frame. It is for the parents a model needs before it exists.
     *
     * @param origin an unsaved model of the factory that needs the parent, never {@code null}
     * @return the frame, never {@code null}
     */
    FactoryRun under(Model origin) {
        List<Model> nearestFirst = new ArrayList<>();
        nearestFirst.add(origin);
        nearestFirst.addAll(origins);
        return new FactoryRun(shared, depth, parent, nearestFirst);
    }

    /**
     * Runs work on a new model while it is on the connection of the nearest origin that has one,
     * as a save through a relation puts it. A model the work leaves unsaved is then unbound again.
     *
     * @param model the model, never {@code null}
     * @param work the work, such as a save, never {@code null}
     * @return what the work returned
     */
    boolean through(Model model, BooleanSupplier work) {
        BooleanSupplier wrapped = work;
        // Wrapped farthest first, so the nearest origin is applied first and wins.
        for (int i = origins.size() - 1; i >= 0; i--) {
            Model origin = origins.get(i);
            BooleanSupplier inner = wrapped;
            wrapped = () -> Access.eloquent().saveThrough(origin, model, inner);
        }
        return wrapped.getAsBoolean();
    }

    /**
     * Returns the model the models of this frame are created under.
     *
     * @return the model, or {@code null} at the top and for a nested attribute value
     */
    Model parent() {
        return parent;
    }

    /**
     * Returns whether the call must not touch the database.
     *
     * @return {@code true} for {@code raw} and {@code rawMany}
     */
    boolean isDatabaseFree() {
        return shared.databaseFree;
    }

    /**
     * Picks a pool model of the exact class and moves the position or draws from the generator.
     *
     * @param modelClass the exact class wanted, never {@code null}
     * @return the model, or {@code null} when the pool has none of that class
     * @throws DiwanDatabaseException if the picked model is not saved
     */
    Model recycled(Class<?> modelClass) {
        List<Model> list = shared.pool.get(modelClass);
        if (list == null || list.isEmpty()) {
            return null;
        }
        Model picked = shared.pick(modelClass, list);
        if (!picked.exists()) {
            throw ModelErrors.modelNotPersisted(
                    "A recycled model [" + modelClass.getName() + "] is not saved", modelClass.getName());
        }
        return picked;
    }

    /**
     * Returns the owner of a for link, computing it once in this frame.
     *
     * @param link the link, matched by identity, never {@code null}
     * @param resolver computes the owner the first time, never {@code null}
     * @return the owner, never {@code null}
     */
    Model owner(ForLink link, Supplier<Model> resolver) {
        Model cached = owners.get(link);
        if (cached != null) {
            return cached;
        }
        Model resolved = resolver.get();
        owners.put(link, resolved);
        return resolved;
    }

    /**
     * What the frames of one terminal call share.
     */
    private static final class Shared {

        private final Map<Class<?>, List<Model>> pool = new LinkedHashMap<>();
        private final RecycleMode mode;
        private final Map<Class<?>, Integer> cursor = new HashMap<>();
        private final Random random;
        private final boolean databaseFree;

        private Shared(FactoryRelations top, boolean databaseFree) {
            for (Model model : top.pool()) {
                pool.computeIfAbsent(model.getClass(), key -> new ArrayList<>()).add(model);
            }
            this.mode = top.mode();
            Long seed = top.seed();
            if (mode == RecycleMode.RANDOM) {
                this.random = seed == null ? new Random() : new Random(seed);
            } else {
                this.random = null;
            }
            this.databaseFree = databaseFree;
        }

        private Model pick(Class<?> modelClass, List<Model> list) {
            switch (mode) {
                case FIRST:
                    return list.get(0);
                case RANDOM:
                    return list.get(random.nextInt(list.size()));
                default:
                    int next = cursor.getOrDefault(modelClass, 0);
                    cursor.put(modelClass, next + 1);
                    return list.get(next % list.size());
            }
        }
    }
}
