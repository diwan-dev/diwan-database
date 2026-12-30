// --- about start ---
// desc: Declares the calls the relation package makes into the model package's package-private
//   members.
// outline: newCollection, copy, aliases, touches, fireSaved, compositeKeyOf,
//   autoload, newRelated, rememberState, saveThrough, writeThrough, runLent, liveLoan, lend
// --- about end ---
package org.aristonis.diwan.database.eloquent.internal;

import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.eloquent.exception.UnregisteredModelException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.aristonis.diwan.database.eloquent.CompositeKey;
import org.aristonis.diwan.database.eloquent.EloquentBuilder;
import org.aristonis.diwan.database.eloquent.Model;
import org.aristonis.diwan.database.eloquent.ModelCollection;
import org.aristonis.diwan.database.eloquent.casts.Cast;
import org.aristonis.diwan.database.eloquent.relations.RelationMap;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;

/**
 * What the relation package needs from the model package's package-private members.
 *
 * <p>Implemented once, in the model package, and registered by {@code ModelQuery}'s static
 * initialiser through {@link Access#setEloquent(EloquentAccess)}.
 *
 * <p>Internal: not API.
 *
 * @implSpec An implementation keeps no state of its own and is safe to call from any thread; the
 *     builders and models it is given are not shared, so it needs no lock.
 */
@Internal
public interface EloquentAccess {

    /**
     * Wraps models in a collection that knows the model type of a builder.
     *
     * @param <T> the model type
     * @param source the builder whose model type the collection takes, never {@code null}
     * @param models the models, never {@code null}, not copied and never changed afterwards
     * @return a new collection, never {@code null}
     * @throws NullPointerException if an argument is {@code null}
     */
    <T extends Model> ModelCollection<T> newCollection(EloquentBuilder<T> source, List<T> models);

    /**
     * Copies a builder with its wheres, eager loads and an independent alias counter.
     *
     * @param <T> the model type
     * @param builder the builder, never {@code null}
     * @return a new builder, never {@code null}
     * @throws NullPointerException if {@code builder} is {@code null}
     */
    <T extends Model> EloquentBuilder<T> copy(EloquentBuilder<T> builder);

    /**
     * Adds conditions that limit every condition already on the builder, an {@code or} included.
     *
     * @param builder the builder to change, never {@code null}
     * @param conditions adds the conditions, never {@code null}
     * @param <T> the model class
     * @return {@code builder}
     */
    <T extends Model> EloquentBuilder<T> limiting(EloquentBuilder<T> builder,
            Consumer<EloquentBuilder<T>> conditions);

    /**
     * Copies a builder without its eager loads.
     *
     * @param <T> the model type
     * @param builder the builder, never {@code null}
     * @return a new builder with no eager loads, never {@code null}
     * @throws NullPointerException if {@code builder} is {@code null}
     */
    <T extends Model> EloquentBuilder<T> withoutEagerLoads(EloquentBuilder<T> builder);

    /**
     * Makes a subquery number its self-relation aliases with the counter of its outer builder.
     *
     * @param from the outer builder, never {@code null}
     * @param to the subquery builder, never {@code null}
     * @throws NullPointerException if an argument is {@code null}
     */
    void shareAliases(EloquentBuilder<?> from, EloquentBuilder<?> to);

    /**
     * Returns a builder's alias counter, creating it on first use.
     *
     * @param builder the builder, never {@code null}
     * @return the counter, never {@code null}
     * @throws NullPointerException if {@code builder} is {@code null}
     */
    AliasCounter aliases(EloquentBuilder<?> builder);

    /**
     * Makes a model report a table alias as its table, so its qualified columns use the alias.
     *
     * @param model the model, never {@code null}
     * @param alias the alias, never {@code null}
     * @throws NullPointerException if an argument is {@code null}
     */
    void useTableAlias(Model model, String alias);

    /**
     * Parses eager load paths such as {@code "comments.author"} and {@code "author:id,name"}.
     *
     * @param relations the paths, none {@code null}
     * @return the constraints by path, parents before children, in call order, modifiable
     * @throws NullPointerException if a path is {@code null}
     * @throws DiwanDatabaseException with code {@code INVALID_EAGER_LOAD_PATH} if a {@code name:} path lists
     *     no column
     */
    Map<String, Consumer<EloquentBuilder<?>>> parseWith(String... relations);

    /**
     * Creates a bare model of the same class and connection as a model, with no attributes.
     *
     * @param model the model to copy the class and connection of, never {@code null}
     * @return a new model of the same class, never {@code null}
     * @throws NullPointerException if {@code model} is {@code null}
     */
    Model newInstanceLike(Model model);

    /**
     * Returns the relation registry slot of a model's class: the {@code ModelQuery} entry's
     * reference, read through {@code ModelQuery.registered(model.getClass())}, written once.
     *
     * @apiNote The slot is typed {@code Object} because the registry type is package-private in
     *     the relation package; only that package reads or writes it.
     * @param model a model of the class, never {@code null}
     * @return the slot, never {@code null}; holds {@code null} until the first check
     * @throws NullPointerException if {@code model} is {@code null}
     * @throws UnregisteredModelException if the model's class has no {@code ModelQuery} entry
     */
    AtomicReference<Object> relationRegistrySlot(Model model);

    /**
     * Returns the map a model declares in its protected {@code relations()} method.
     *
     * @param model the model, never {@code null}
     * @return the map, never {@code null}
     * @throws NullPointerException if {@code model} or the map it returns is {@code null}
     */
    RelationMap<?> relationMap(Model model);

    /**
     * Starts a query on the entry of a model's class, on the model's connection when the model
     * is bound to one, else on the resolver name the model keeps, as a relation's related query
     * does.
     *
     * @param <T> the model type
     * @param model the model whose class and connection the query takes, never {@code null}
     * @return a new builder, never {@code null}
     * @throws NullPointerException if {@code model} is {@code null}
     * @throws UnregisteredModelException if the model's class has no {@code ModelQuery} entry
     */
    <T extends Model> EloquentBuilder<T> newQueryOn(T model);

    /**
     * Returns the relation names a model declares in its protected {@code touches()} method.
     *
     * @param model the model, never {@code null}
     * @return the names, never {@code null}
     * @throws NullPointerException if {@code model} or the set it returns is {@code null}
     */
    Set<String> touches(Model model);

    /**
     * Returns the {@code touches()} cache slot of a model's class: the {@code ModelQuery} entry's
     * second reference, read through {@code ModelQuery.registered(model.getClass())}, written once.
     *
     * @apiNote The slot is typed {@code Object} because the configuration type is package-private
     *     in the relation package; only that package reads or writes it.
     * @param model a model of the class, never {@code null}
     * @return the slot, never {@code null}; holds {@code null} until the first check
     * @throws NullPointerException if {@code model} is {@code null}
     * @throws UnregisteredModelException if the model's class has no {@code ModelQuery} entry
     */
    AtomicReference<Object> touchesSlot(Model model);

    /**
     * Sets a per-row hook on a builder, replacing any hook it already has. The hook runs on every
     * model the builder hydrates, and a copy of the builder keeps it. Passing {@code null} clears it.
     *
     * @param <T> the model class
     * @param builder the builder, never {@code null}
     * @param hook the hook to run on each hydrated model, or {@code null} to clear it
     * @throws NullPointerException if {@code builder} is {@code null}
     */
    <T extends Model> void useRowHook(EloquentBuilder<T> builder, Consumer<? super T> hook);

    /**
     * Removes every attribute whose key starts with the prefix from the model's attributes, leaving
     * its original values untouched, and returns them in their original order with the prefix
     * stripped from each key.
     *
     * @param model the model, never {@code null}
     * @param prefix the prefix to match, never {@code null}
     * @return the removed attributes, in order, with the prefix stripped, never {@code null}
     * @throws NullPointerException if an argument is {@code null}
     */
    Map<String, Object> takeAttributes(Model model, String prefix);

    /**
     * Marks a model as existing, without running its {@code retrieved()} hook.
     *
     * @param model the model, never {@code null}
     * @throws NullPointerException if {@code model} is {@code null}
     */
    void markExisting(Model model);

    /**
     * Creates a new model from the registry entry of a class, loading the class first when its entry
     * is missing. The new model is bound to {@code connectionOf}'s connection when it has no
     * connection of its own and {@code connectionOf} is bound; one whose class names a connection
     * takes only {@code connectionOf}'s resolver, when it has one. An unbound {@code connectionOf}
     * passes on the resolver name it keeps.
     *
     * @param <M> the model class
     * @param type the model class, never {@code null}
     * @param connectionOf a model whose connection the new model takes when it has none of its own,
     *     or {@code null} for an unbound model
     * @return a new, unsaved model of the given class, never {@code null}
     * @throws NullPointerException if {@code type} is {@code null}
     * @throws UnregisteredModelException if the class has no registry entry and cannot be loaded
     *     into one
     */
    <M extends Model> M newRegistered(Class<M> type, Model connectionOf);

    /**
     * Returns a new, unsaved instance of a relation's related model that keeps only the resolver
     * name the parent keeps, so without one it follows the default of the moment it is saved.
     *
     * @param <M> the related model class
     * @param template the relation's related model, never {@code null}
     * @param parent the model the new instance is for, never {@code null}
     * @return the new instance, never {@code null}
     * @throws NullPointerException if {@code template} or {@code parent} is {@code null}
     */
    <M extends Model> M newRelated(M template, Model parent);

    /**
     * Drops the resolver name a model that is not in the database was created with.
     *
     * @param model the model, never {@code null}
     * @throws NullPointerException if {@code model} is {@code null}
     */
    void forgetName(Model model);

    /**
     * Remembers what a save changes on a model: whether it exists and was recently created, its
     * attributes with their unsaved changes, and the connection it is bound to or stays on. The
     * state is read now, so call this before anything changes the model.
     *
     * @param model the model, never {@code null}
     * @return the step that puts the model back, never {@code null}
     * @throws NullPointerException if {@code model} is {@code null}
     */
    Runnable rememberState(Model model);

    /**
     * Saves a child written through a relation. An unsaved child whose class names no connection
     * first takes the parent's kept name and, when bound to nothing, the parent's factory or
     * resolver; a child that is not inserted gets its earlier state back.
     *
     * @param parent the model the relation belongs to, never {@code null}
     * @param child the related model, never {@code null}
     * @param save the save of the child, never {@code null}
     * @return the result of {@code save}
     * @throws NullPointerException if {@code parent} or {@code child} is {@code null}
     */
    boolean saveThrough(Model parent, Model child, BooleanSupplier save);

    /**
     * Runs work that writes a child through a relation as one write of the child, so a rolled
     * back transaction puts the child back as it was before the work changed anything. Work that
     * changes the child before {@link #saveThrough} runs it here.
     *
     * @param <T> the type of the result
     * @param parent the model the relation belongs to, never {@code null}
     * @param child the related model, never {@code null}
     * @param work the work, never {@code null}
     * @return the result of the work
     * @throws NullPointerException if an argument is {@code null}
     */
    <T> T writeThrough(Model parent, Model child, Supplier<T> work);

    /**
     * Runs a model's protected {@code saved()} hook.
     *
     * @param model the model, never {@code null}
     * @throws NullPointerException if {@code model} is {@code null}
     */
    void fireSaved(Model model);

    /**
     * Runs work with a model on a loan, then puts back its earlier one. The loan is not settled.
     *
     * @param <R> the type of the result
     * @param model the model, never {@code null}
     * @param loan the loan, or {@code null} to run the work as things stand
     * @param work the work, never {@code null}
     * @return the result of the work
     * @throws NullPointerException if {@code model} or {@code work} is {@code null}
     */
    <R> R runLent(Model model, FactoryLoan loan, Supplier<R> work);

    /**
     * Returns the innermost open loan a model is on.
     *
     * @param model the model, never {@code null}
     * @return the loan, or {@code null} when none is open
     * @throws NullPointerException if {@code model} is {@code null}
     */
    FactoryLoan liveLoan(Model model);

    /**
     * Puts a model on a loan for the rest of its life.
     *
     * @param model the model, never {@code null}
     * @param loan the loan, never {@code null}
     * @throws NullPointerException if {@code model} or {@code loan} is {@code null}
     */
    void lend(Model model, FactoryLoan loan);

    /**
     * Returns the casts a builder's {@code withCasts} registered.
     *
     * @param builder the builder, never {@code null}
     * @return the casts by column, unmodifiable, empty when none, never {@code null}
     * @throws NullPointerException if {@code builder} is {@code null}
     */
    Map<String, Cast<?>> castsToMerge(EloquentBuilder<?> builder);

    /**
     * Splits composite keys into lists that each fit one query of a builder, leaving room for the
     * bindings the builder already holds.
     *
     * @param <T> the model type
     * @param builder the builder of a composite-key model, never {@code null}
     * @param keys the keys to split, never {@code null}
     * @return the key lists in order, never {@code null}
     * @throws NullPointerException if an argument is {@code null}
     * @throws DiwanDatabaseException with code {@code QUERY_BINDING_LIMIT_EXCEEDED} if the query leaves no
     *     room for one key, or with code {@code LIMIT_SPANS_QUERIES} if it has a limit or offset and
     *     the keys need more than one query
     */
    <T extends Model> List<List<CompositeKey>> compositeKeyChunks(EloquentBuilder<T> builder,
            List<CompositeKey> keys);

    /**
     * Reads the composite key of a model from a fetched row.
     *
     * @param row the column values, never {@code null}
     * @param model the composite-key model, never {@code null}
     * @return the key, or {@code null} when any key column is missing from the row or {@code null}
     * @throws NullPointerException if an argument is {@code null}
     */
    CompositeKey compositeKeyOf(Map<String, Object> row, Model model);

    /**
     * Reads an attribute as the model stores it, with no cast or accessor applied.
     *
     * @param model the model, never {@code null}
     * @param key the attribute name
     * @return the stored value, or {@code null} when absent or {@code null}
     * @throws NullPointerException if {@code model} is {@code null}
     */
    Object rawAttribute(Model model, String key);

    /**
     * Tells whether any of the models is in an automatic eager loading group.
     *
     * @param models the models, never {@code null}
     * @return {@code true} if at least one model is in a group
     * @throws NullPointerException if {@code models} is {@code null}
     */
    boolean isAutoloading(List<? extends Model> models);

    /**
     * Puts the models in one new automatic eager loading group, replacing any group they had.
     *
     * @param models the models of one result, never {@code null}; empty does nothing
     * @throws NullPointerException if {@code models} is {@code null}
     */
    void autoload(List<? extends Model> models);
}
