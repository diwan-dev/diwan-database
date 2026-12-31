// --- about start ---
// desc: Provides a read-only list of models with helpers to find, load and aggregate relations.
// outline: find, contains, indexOf, subList, sameness, newList, fresh, load, loadAggregate,
//   perConnection
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.RandomAccess;
import java.util.function.Consumer;
import java.util.function.Predicate;
import org.aristonis.diwan.collection.EnumerableList;
import org.aristonis.diwan.collection.list.AbstractEnumerableList;
import org.aristonis.diwan.database.eloquent.internal.Access;
import org.aristonis.diwan.database.eloquent.internal.ModelClasses;
import org.aristonis.diwan.database.eloquent.relations.Relation;

/**
 * A read-only list of models, with collection helpers for models.
 *
 * <p>Every {@code List} method that changes the list throws
 * {@link UnsupportedOperationException}. Unlike a plain list, {@link #contains(Object)},
 * {@link #indexOf(Object)} and {@link #lastIndexOf(Object)} match a model as
 * {@link Model#is(Model)} does and any other value as a primary key. The list is also an
 * {@link org.aristonis.diwan.collection.Enumerable}, so {@code toList}, {@code toSet},
 * {@code toMap}, {@code groupBy}, {@code findFirst()} and {@code stream} work on it. Not safe to
 * share across threads while its models change. It is not an {@code Arrayable}, because a list is
 * already plain data; each model gives its own map form through {@code toMap()}.
 *
 * <p>{@code unique()}, {@code duplicates()}, {@code diff}, {@code intersection} and {@code mode()}
 * compare models by row: connection, table and key, as {@link Model#is(Model)} does. A model
 * without a key is a row of its own. The argument of {@code diff} and {@code intersection} is read
 * as models, so a primary key in it matches nothing.
 *
 * <p>The results of {@code filter}, {@code reject}, {@code sortedBy}, {@code take}, the
 * {@code where} methods, {@code concat}, {@code partition}, {@code chunk}, the groups of
 * {@code groupBy} and the like are model collections, as is {@link #subList(int, int)}. A result
 * that holds {@code null} is a plain list. {@code equals}, {@code hashCode}, {@code toSet()},
 * {@code stream().distinct()} and the lists that {@code map} and {@code flatMap} return compare
 * objects, not rows.
 *
 * <p>{@link #fresh()} and the {@code load} methods run once for each connection the models are on,
 * in order of first appearance, so each model gets the rows of its own database. Connections are
 * told apart by the resolver a model is bound to, the connection of its bound factory and the
 * connection's name, so equal names of two databases run apart. Manager-backed resolvers of one
 * manager count as one. A constraint callback therefore runs once for each.
 *
 * <p>{@code toJson()} writes each model's map with the built-in writer, not with the model's JSON
 * codec; {@code toJson(encoder)} uses the encoder for the whole list. In
 * {@code toPrettyJson()} each model stays on one compact line.
 *
 * @param <T> the model class
 */
public final class ModelCollection<T extends Model> extends AbstractEnumerableList<T>
        implements RandomAccess {

    private static final String ANY_COLUMN = "*";
    private static final String COUNT = "count";
    private static final String EXISTS = "exists";

    private final List<T> models;
    private final ModelQuery<T> source;

    /**
     * Creates a collection over a list the caller hands over.
     *
     * <p>The list is wrapped, not copied, so each model is held once. The caller must never
     * change it again: a later change would show through this read-only collection. It must own
     * the list alone; a view is allowed only when its parent never changes, as in
     * {@link #subList(int, int)}. Parents that share a matched group share its list.
     *
     * @param models the models, never {@code null}, changed by nobody
     * @param source the query the collection reloads and loads relations through
     */
    ModelCollection(List<T> models, ModelQuery<T> source) {
        this.models = Collections.unmodifiableList(models);
        this.source = source;
    }

    /**
     * Returns the model at a position.
     *
     * @param index the position, from 0
     * @return the model, never {@code null}
     * @throws IndexOutOfBoundsException if the position is outside the list
     */
    @Override
    public T get(int index) {
        return models.get(index);
    }

    /**
     * Returns the number of models.
     *
     * @return the size
     */
    @Override
    public int size() {
        return models.size();
    }

    /**
     * Returns the first model whose primary key matches, compared loosely:
     * {@code 1}, {@code 1L} and {@code "1"} all match the key 1.
     *
     * @param key the key, a model whose key to use, or a {@link CompositeKey} on a composite key
     *     model
     * @return the model, or empty
     */
    public Optional<T> find(Object key) {
        Object wanted = key instanceof Model ? ((Model) key).getKey() : key;
        return findFirst(model -> AttributeValues.looseKey(model.getKey(), wanted));
    }

    /**
     * Returns whether the list holds the same row as a model, or a model with a primary key.
     *
     * @param value a model, compared with {@link Model#is(Model)}, or a key, compared as
     *     {@link #find(Object)} does
     * @return whether it is held; {@code false} for {@code null}
     */
    @Override
    public boolean contains(Object value) {
        return indexOf(value) >= 0;
    }

    /**
     * Returns the position of the first model that matches as {@link #contains(Object)} does.
     *
     * @param value a model or a key
     * @return the position, or -1 when nothing matches
     */
    @Override
    public int indexOf(Object value) {
        for (int i = 0; i < models.size(); i++) {
            if (matches(models.get(i), value)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Returns the position of the last model that matches as {@link #contains(Object)} does.
     *
     * @param value a model or a key
     * @return the position, or -1 when nothing matches
     */
    @Override
    public int lastIndexOf(Object value) {
        for (int i = models.size() - 1; i >= 0; i--) {
            if (matches(models.get(i), value)) {
                return i;
            }
        }
        return -1;
    }

    private static boolean matches(Model model, Object value) {
        if (value instanceof Model other) {
            return model.is(other);
        }
        return value != null && AttributeValues.looseKey(model.getKey(), value);
    }

    /**
     * Returns a model collection over a range of this list, without copying it.
     *
     * @param fromIndex the start of the range, inclusive
     * @param toIndex the end of the range, exclusive
     * @return the read-only range
     * @throws IndexOutOfBoundsException if an index is out of range
     * @throws IllegalArgumentException if {@code fromIndex} is greater than {@code toIndex}
     */
    @Override
    public List<T> subList(int fromIndex, int toIndex) {
        return new ModelCollection<>(models.subList(fromIndex, toIndex), source);
    }

    /**
     * Returns the row of a model, so set operations compare rows.
     *
     * @param element an element of this list or of the other iterable, possibly {@code null}
     * @return the row; {@code null}, which makes the element its own key, for a model without a
     *     key; any other element itself
     */
    @Override
    protected Object sameness(Object element) {
        return element instanceof Model model ? RowIdentity.of(model) : element;
    }

    /**
     * Wraps the result of a list operation as a model collection with the same source.
     *
     * @param elements the elements of the result, handed over without a copy
     * @return a new model collection, or a plain list when an element is {@code null}
     */
    @Override
    protected EnumerableList<T> newList(List<T> elements) {
        // A model collection's methods rely on every element being a model.
        return elements.contains(null)
                ? super.newList(elements)
                : new ModelCollection<>(elements, source);
    }

    /**
     * Returns the primary keys of the models, in list order.
     *
     * <p>An unsaved model has a {@code null} key, which is kept, so {@code findFirst()} on the result
     * is empty both for no models and for a first model with a {@code null} key; use {@code get(0)}
     * to tell them apart.
     *
     * @return the keys, unmodifiable, never {@code null}
     */
    public EnumerableList<Object> modelKeys() {
        return pluck(Model::getKey);
    }

    /**
     * Reloads the models with one query per resolver and connection of the stored models, keeping
     * this list's order and leaving out unsaved models and models whose row is gone. When the first
     * stored model of a connection was made or read in a {@code saveOrFail()} hook, the reloaded
     * models follow its parent's transaction as it does.
     *
     * @return a new collection of new instances, never {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code {@code NO_CONNECTION_FOR_MODEL} if the models have no connection
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code
     *     {@code MODEL_CLASS_MISMATCH} if the models are not all of one class; no query has run
     */
    public ModelCollection<T> fresh() {
        if (models.isEmpty()) {
            return this;
        }
        // One query reads one table, so another class's key would match the wrong row.
        ModelClasses.requireOne(models, "Cannot reload models of different classes", "model");
        Map<KeptConnection.Key, Map<Object, T>> byConnection = new HashMap<>();
        Map<Object, T> shared = null;
        // Only a stored model has a row to read, so no other model may start a query of its own.
        Map<KeptConnection.Key, List<T>> groups = connectionGroups(Model::exists);
        if (groups.size() > 1) {
            groups.forEach((on, group) -> byConnection.put(on, rowsByKey(group)));
        } else {
            shared = rowsByKey(models);
        }
        List<T> ordered = new ArrayList<>(models.size());
        for (T model : models) {
            Object key = model.exists() ? model.getKey() : null;
            if (key == null) {
                continue;
            }
            Map<Object, T> rows = shared != null
                    ? shared : byConnection.get(KeptConnection.keyOf(model));
            T match = rows.get(AttributeValues.looseForm(key));
            if (match != null) {
                ordered.add(match);
            }
        }
        return new ModelCollection<>(ordered, source);
    }

    private Map<Object, T> rowsByKey(List<T> group) {
        Map<Object, T> byKey = new HashMap<>();
        for (T row : freshQuery(group).withoutGlobalScopes().findMany(freshKeys(group))) {
            byKey.putIfAbsent(AttributeValues.looseForm(row.getKey()), row);
        }
        return byKey;
    }

    // The source's entry, so its clock stays, on the connection and resolver of the group's first
    // stored model.
    private EloquentBuilder<T> freshQuery(List<T> group) {
        for (T model : group) {
            if (model.exists()) {
                boolean isPlaced = model.kept.current() != null || model.kept.loan() != null;
                ModelQuery<T> entry = isPlaced
                        ? source.following(model) : source.resolvingIn(model.kept.resolver);
                T template = entry.newModel();
                KeptConnection.passOn(model, template);
                return new EloquentBuilder<>(entry, template);
            }
        }
        return source.query();
    }

    // An unsaved composite key model has a null key, which findMany refuses; leave those out.
    private List<Object> freshKeys(List<T> group) {
        boolean isComposite = group.get(0).isCompositeKey();
        List<Object> keys = new ArrayList<>(group.size());
        for (T model : group) {
            Object key = model.getKey();
            if (key != null || !isComposite) {
                keys.add(key);
            }
        }
        return keys;
    }

    // Relation loads read through one model, so models of another connection need their own run.
    private void perConnection(Consumer<List<T>> work, String mismatch, String nullName) {
        Predicate<T> isPlaced = model -> model.exists() || model.isBound();
        Map<KeptConnection.Key, List<T>> groups = connectionGroups(isPlaced);
        if (groups.size() <= 1) {
            work.accept(placedFirst(isPlaced));
            return;
        }
        // Checked on the whole list, or each group could pass alone and run its queries.
        ModelClasses.requireOne(models, mismatch, nullName);
        for (T model : models) {
            // A new, unbound model may have no connection at all, so it starts no run of its own.
            if (!isPlaced.test(model)) {
                groupFor(groups, model).add(model);
            }
        }
        groups.values().forEach(work);
    }

    // A load reads through its first model, so a new unbound one must not lead. The sort is on a
    // copy and stable: the list keeps its order.
    private List<T> placedFirst(Predicate<? super T> isPlaced) {
        if (models.isEmpty() || isPlaced.test(models.get(0))) {
            return models;
        }
        List<T> ordered = new ArrayList<>(models);
        ordered.sort(Comparator.comparing(model -> !isPlaced.test(model)));
        return ordered;
    }

    // The group of the model's own connection, else one of the same name, else the first.
    private List<T> groupFor(Map<KeptConnection.Key, List<T>> groups, T model) {
        KeptConnection.Key own = KeptConnection.keyOf(model);
        List<T> group = groups.get(own);
        if (group != null) {
            return group;
        }
        return groups.entrySet().stream()
                .filter(entry -> Objects.equals(entry.getKey().name(), own.name()))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElseGet(() -> groups.values().iterator().next());
    }

    private Map<KeptConnection.Key, List<T>> connectionGroups(Predicate<? super T> isCounted) {
        Map<KeptConnection.Key, List<T>> groups = new LinkedHashMap<>();
        for (T model : models) {
            if (isCounted.test(model)) {
                groups.computeIfAbsent(KeptConnection.keyOf(model), key -> new ArrayList<>())
                        .add(model);
            }
        }
        return groups;
    }

    /**
     * Groups the models of this collection for automatic eager loading, whatever the process-wide
     * switch says. The first read of a relation that is not loaded on any model loads it for every
     * model of that class and connection here, and the related models it loads are grouped the
     * same way. A one-model collection still batches the nested reads of its related models. A
     * relation whose method puts an attribute of its parent into a condition reads {@code null}
     * for it when grouped, as with an explicit {@code with()}; see
     * {@link ModelQuery#automaticallyEagerLoadRelationships(boolean)}.
     *
     * <p>Relations already loaded on the models keep no group, so reads on their related models
     * batch only from the next load. One model held by the caller keeps the whole group alive. The
     * group is not thread safe.
     *
     * @return this collection
     */
    public ModelCollection<T> withRelationshipAutoloading() {
        AutoloadGroup.bind(models);
        return this;
    }

    /**
     * Eager loads relations onto every model, one query per relation per level and connection,
     * replacing any loaded value. Paths are as {@link EloquentBuilder#with(String...)}.
     *
     * @param relations the relation paths, none {@code null}
     * @return this collection
     * @throws NullPointerException if a path is {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException if the models are of more than one class, or a
     *     {@code name:columns} path lists an empty column
     * @throws org.aristonis.diwan.database.eloquent.exception.RelationNotFoundException if a path
     *     names no relation; checked before any query
     */
    public ModelCollection<T> load(String... relations) {
        return eagerLoad(WithParser.parse(relations), false);
    }

    /**
     * Eager loads one relation onto every model, letting a callback constrain its query, as
     * {@link EloquentBuilder#with(String, Consumer)}.
     *
     * @param relation the relation path, never {@code null}
     * @param constraint the constraint on the relation's query, never {@code null}
     * @return this collection
     * @throws NullPointerException if an argument is {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code {@code MODEL_CLASS_MISMATCH} if the models are of more than one class
     * @throws org.aristonis.diwan.database.eloquent.exception.RelationNotFoundException if the path
     *     names no relation
     */
    public ModelCollection<T> load(String relation, Consumer<EloquentBuilder<?>> constraint) {
        return load(Collections.singletonMap(Objects.requireNonNull(relation, "relation"),
                Objects.requireNonNull(constraint, "constraint")));
    }

    /**
     * Eager loads relations onto every model, each with a callback constraining its query.
     * An empty collection or map runs nothing.
     *
     * @param relations the constraints by relation path, no key or value {@code null}
     * @return this collection
     * @throws NullPointerException if the map, a path or a constraint is {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code {@code MODEL_CLASS_MISMATCH} if the models are of more than one class
     * @throws org.aristonis.diwan.database.eloquent.exception.RelationNotFoundException if a path
     *     names no relation
     */
    public ModelCollection<T> load(Map<String, Consumer<EloquentBuilder<?>>> relations) {
        return eagerLoad(WithParser.parse(relations), false);
    }

    /**
     * Eager loads the relations not loaded yet, level by level: for {@code "posts.comments"},
     * posts on the models without them, then comments on every loaded post without them. A loaded
     * {@code null} or empty value counts as loaded and is not read again.
     *
     * @param relations the relation paths, none {@code null}
     * @return this collection
     * @throws NullPointerException if a path is {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code {@code MODEL_CLASS_MISMATCH} if the models are of more than one class
     * @throws org.aristonis.diwan.database.eloquent.exception.RelationNotFoundException if a path
     *     names no relation
     */
    public ModelCollection<T> loadMissing(String... relations) {
        return eagerLoad(WithParser.parse(relations), true);
    }

    private ModelCollection<T> eagerLoad(Map<String, Consumer<EloquentBuilder<?>>> parsed,
            boolean isMissingOnly) {
        // No paths load nothing, so there is no class to check either.
        if (!parsed.isEmpty()) {
            perConnection(
                    group -> EloquentRelationQueries.eagerLoad(group, parsed, isMissingOnly),
                    "Cannot eager load onto models of different classes", "parent");
        }
        return this;
    }

    /**
     * Eager loads relations onto the owners the models' morph-to relation has loaded, choosing the
     * relations by owner class. The relation is first loaded on the
     * models missing it, in one query per owner class and connection; {@code null} owners are
     * skipped, and the models themselves are not read again.
     *
     * @param relation the morph-to relation's name, never {@code null}
     * @param relations the relation paths to load, by owner class, never {@code null}
     * @return this collection
     * @throws NullPointerException if an argument, a class key or a path is {@code null}
     * @throws org.aristonis.diwan.database.eloquent.exception.RelationNotFoundException if a path
     *     names no relation of its owner class
     */
    public ModelCollection<T> loadMorph(String relation, Map<Class<? extends Model>, List<String>> relations) {
        Relation.ensureInitialised();
        perConnection(
                group -> Access.relations().loadMorph(group, relation, relations, false),
                "Cannot eager load onto models of different classes", "parent");
        return this;
    }

    /**
     * Loads the number of related rows of each relation onto the owners the models' morph-to
     * relation has loaded, choosing the relations by owner class. The relation is first loaded on the models
     * missing it; {@code null} owners are skipped.
     *
     * @param relation the morph-to relation's name, never {@code null}
     * @param relations the relation names to count, by owner class, never {@code null}
     * @return this collection
     * @throws NullPointerException if an argument, a class key or a name is {@code null}
     * @throws org.aristonis.diwan.database.eloquent.exception.RelationNotFoundException if a name
     *     is not a relation of its owner class
     */
    public ModelCollection<T> loadMorphCount(String relation, Map<Class<? extends Model>, List<String>> relations) {
        Relation.ensureInitialised();
        perConnection(
                group -> Access.relations().loadMorph(group, relation, relations, true),
                "Cannot eager load onto models of different classes", "parent");
        return this;
    }

    // ---- relation aggregates

    /**
     * Loads a {@code count(*)} per relation onto every model, named {@code relation_count}, in one
     * key-only query per connection. A model whose row is gone or whose key is {@code null} is
     * skipped; the values become original attributes, so they are not dirty.
     *
     * @param relations the relation names, each optionally {@code "name as alias"}, none
     *     {@code null}; none, or an empty collection, runs nothing
     * @return this collection
     * @throws NullPointerException if a name is {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code {@code MODEL_CLASS_MISMATCH} if the models are of more than one class
     * @throws org.aristonis.diwan.database.eloquent.exception.RelationNotFoundException if a name is
     *     not a relation of the model or is a dotted path; checked before any query
     */
    public ModelCollection<T> loadCount(String... relations) {
        return aggregate(WithParser.parseAggregates(relations), ANY_COLUMN, COUNT);
    }

    /**
     * Loads a {@code count(*)} per relation onto every model, each constrained by its callback.
     *
     * @param relations the constraints by relation name, each name optionally
     *     {@code "name as alias"}, no key or value {@code null}; an empty map runs nothing
     * @return this collection
     * @throws NullPointerException if the map, a name or a constraint is {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code {@code MODEL_CLASS_MISMATCH} if the models are of more than one class
     * @throws org.aristonis.diwan.database.eloquent.exception.RelationNotFoundException if a name is
     *     not a relation of the model or is a dotted path; checked before any query
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code {@code UNSUPPORTED_RELATION_CONSTRAINT} if a constraint uses a clause other than where, limit, offset
     *     or groupBy
     */
    public ModelCollection<T> loadCount(Map<String, Consumer<EloquentBuilder<?>>> relations) {
        return aggregate(WithParser.parseAggregates(relations), ANY_COLUMN, COUNT);
    }

    /**
     * Loads a {@code max} of a related column onto every model, named
     * {@code relation_max_column}, as {@link EloquentBuilder#withMax(String, String)}.
     *
     * @param relation the relation name, optionally {@code "name as alias"}, never {@code null}
     * @param column the related column, qualified with the related table unless it has a dot,
     *     never {@code null}
     * @return this collection
     * @throws NullPointerException if an argument is {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code {@code MODEL_CLASS_MISMATCH} if the models are of more than one class
     * @throws org.aristonis.diwan.database.eloquent.exception.RelationNotFoundException if a name is
     *     not a relation of the model or is a dotted path; checked before any query
     */
    public ModelCollection<T> loadMax(String relation, String column) {
        return single(relation, column, "max");
    }

    /**
     * Loads a {@code max} of a related column per relation onto every model, each constrained
     * by its callback.
     *
     * @param relations the constraints by relation name, no key or value {@code null}
     * @param column the related column, never {@code null}
     * @return this collection
     * @throws NullPointerException if an argument, a name or a constraint is {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code {@code MODEL_CLASS_MISMATCH} if the models are of more than one class
     * @throws org.aristonis.diwan.database.eloquent.exception.RelationNotFoundException if a name is
     *     not a relation of the model or is a dotted path; checked before any query
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code {@code UNSUPPORTED_RELATION_CONSTRAINT} if a constraint uses a clause other than where, limit, offset
     *     or groupBy
     */
    public ModelCollection<T> loadMax(Map<String, Consumer<EloquentBuilder<?>>> relations, String column) {
        return many(relations, column, "max");
    }

    /**
     * Loads a {@code min} of a related column onto every model, named
     * {@code relation_min_column}, as {@link EloquentBuilder#withMin(String, String)}.
     *
     * @param relation the relation name, optionally {@code "name as alias"}, never {@code null}
     * @param column the related column, qualified with the related table unless it has a dot,
     *     never {@code null}
     * @return this collection
     * @throws NullPointerException if an argument is {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code {@code MODEL_CLASS_MISMATCH} if the models are of more than one class
     * @throws org.aristonis.diwan.database.eloquent.exception.RelationNotFoundException if a name is
     *     not a relation of the model or is a dotted path; checked before any query
     */
    public ModelCollection<T> loadMin(String relation, String column) {
        return single(relation, column, "min");
    }

    /**
     * Loads a {@code min} of a related column per relation onto every model, each constrained
     * by its callback.
     *
     * @param relations the constraints by relation name, no key or value {@code null}
     * @param column the related column, never {@code null}
     * @return this collection
     * @throws NullPointerException if an argument, a name or a constraint is {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code {@code MODEL_CLASS_MISMATCH} if the models are of more than one class
     * @throws org.aristonis.diwan.database.eloquent.exception.RelationNotFoundException if a name is
     *     not a relation of the model or is a dotted path; checked before any query
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code {@code UNSUPPORTED_RELATION_CONSTRAINT} if a constraint uses a clause other than where, limit, offset
     *     or groupBy
     */
    public ModelCollection<T> loadMin(Map<String, Consumer<EloquentBuilder<?>>> relations, String column) {
        return many(relations, column, "min");
    }

    /**
     * Loads a {@code sum} of a related column onto every model, named
     * {@code relation_sum_column}, as {@link EloquentBuilder#withSum(String, String)}.
     *
     * @param relation the relation name, optionally {@code "name as alias"}, never {@code null}
     * @param column the related column, qualified with the related table unless it has a dot,
     *     never {@code null}
     * @return this collection
     * @throws NullPointerException if an argument is {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code {@code MODEL_CLASS_MISMATCH} if the models are of more than one class
     * @throws org.aristonis.diwan.database.eloquent.exception.RelationNotFoundException if a name is
     *     not a relation of the model or is a dotted path; checked before any query
     */
    public ModelCollection<T> loadSum(String relation, String column) {
        return single(relation, column, "sum");
    }

    /**
     * Loads a {@code sum} of a related column per relation onto every model, each constrained
     * by its callback.
     *
     * @param relations the constraints by relation name, no key or value {@code null}
     * @param column the related column, never {@code null}
     * @return this collection
     * @throws NullPointerException if an argument, a name or a constraint is {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code {@code MODEL_CLASS_MISMATCH} if the models are of more than one class
     * @throws org.aristonis.diwan.database.eloquent.exception.RelationNotFoundException if a name is
     *     not a relation of the model or is a dotted path; checked before any query
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code {@code UNSUPPORTED_RELATION_CONSTRAINT} if a constraint uses a clause other than where, limit, offset
     *     or groupBy
     */
    public ModelCollection<T> loadSum(Map<String, Consumer<EloquentBuilder<?>>> relations, String column) {
        return many(relations, column, "sum");
    }

    /**
     * Loads a {@code avg} of a related column onto every model, named
     * {@code relation_avg_column}, as {@link EloquentBuilder#withAvg(String, String)}.
     *
     * @param relation the relation name, optionally {@code "name as alias"}, never {@code null}
     * @param column the related column, qualified with the related table unless it has a dot,
     *     never {@code null}
     * @return this collection
     * @throws NullPointerException if an argument is {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code {@code MODEL_CLASS_MISMATCH} if the models are of more than one class
     * @throws org.aristonis.diwan.database.eloquent.exception.RelationNotFoundException if a name is
     *     not a relation of the model or is a dotted path; checked before any query
     */
    public ModelCollection<T> loadAvg(String relation, String column) {
        return single(relation, column, "avg");
    }

    /**
     * Loads a {@code avg} of a related column per relation onto every model, each constrained
     * by its callback.
     *
     * @param relations the constraints by relation name, no key or value {@code null}
     * @param column the related column, never {@code null}
     * @return this collection
     * @throws NullPointerException if an argument, a name or a constraint is {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code {@code MODEL_CLASS_MISMATCH} if the models are of more than one class
     * @throws org.aristonis.diwan.database.eloquent.exception.RelationNotFoundException if a name is
     *     not a relation of the model or is a dotted path; checked before any query
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code {@code UNSUPPORTED_RELATION_CONSTRAINT} if a constraint uses a clause other than where, limit, offset
     *     or groupBy
     */
    public ModelCollection<T> loadAvg(Map<String, Consumer<EloquentBuilder<?>>> relations, String column) {
        return many(relations, column, "avg");
    }

    /**
     * Loads an {@code exists(...)} value per relation onto every model, named
     * {@code relation_exists} and read as a {@link Boolean}.
     *
     * @param relations the relation names, each optionally {@code "name as alias"}, none
     *     {@code null}; none, or an empty collection, runs nothing
     * @return this collection
     * @throws NullPointerException if a name is {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code {@code MODEL_CLASS_MISMATCH} if the models are of more than one class
     * @throws org.aristonis.diwan.database.eloquent.exception.RelationNotFoundException if a name is
     *     not a relation of the model or is a dotted path; checked before any query
     */
    public ModelCollection<T> loadExists(String... relations) {
        return aggregate(WithParser.parseAggregates(relations), ANY_COLUMN, EXISTS);
    }

    /**
     * Loads an {@code exists(...)} value per relation onto every model, each constrained by its
     * callback, read as a {@link Boolean}.
     *
     * @param relations the constraints by relation name, each name optionally
     *     {@code "name as alias"}, no key or value {@code null}; an empty map runs nothing
     * @return this collection
     * @throws NullPointerException if the map, a name or a constraint is {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code {@code MODEL_CLASS_MISMATCH} if the models are of more than one class
     * @throws org.aristonis.diwan.database.eloquent.exception.RelationNotFoundException if a name is
     *     not a relation of the model or is a dotted path; checked before any query
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code {@code UNSUPPORTED_RELATION_CONSTRAINT} if a constraint uses a clause other than where, limit, offset
     *     or groupBy
     */
    public ModelCollection<T> loadExists(Map<String, Consumer<EloquentBuilder<?>>> relations) {
        return aggregate(WithParser.parseAggregates(relations), ANY_COLUMN, EXISTS);
    }

    /**
     * Loads an aggregate of a related column onto every model, as
     * {@link EloquentBuilder#withAggregate(String, String, String)}.
     *
     * @param relation the relation name, optionally {@code "name as alias"}, never {@code null}
     * @param column the related column, never {@code null}
     * @param function the function: {@code count}, {@code max}, {@code min}, {@code sum},
     *     {@code avg} or {@code exists}, in any case, or {@code null} for the column of one
     *     related row
     * @return this collection
     * @throws NullPointerException if {@code relation} or {@code column} is {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException if {@code function} is not one of those, or the models are
     *     of more than one class
     * @throws org.aristonis.diwan.database.eloquent.exception.RelationNotFoundException if a name is
     *     not a relation of the model or is a dotted path; checked before any query
     */
    public ModelCollection<T> loadAggregate(String relation, String column, String function) {
        return single(relation, column, function);
    }

    /**
     * Loads an aggregate of a related column per relation onto every model, each constrained by
     * its callback.
     *
     * @param relations the constraints by relation name, no key or value {@code null}
     * @param column the related column, never {@code null}
     * @param function the function as {@link #loadAggregate(String, String, String)} takes, or
     *     {@code null} for the column of one related row
     * @return this collection
     * @throws NullPointerException if the map, the column, a name or a constraint is {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException if {@code function} is not a supported function, or the
     *     models are of more than one class
     * @throws org.aristonis.diwan.database.eloquent.exception.RelationNotFoundException if a name is
     *     not a relation of the model or is a dotted path; checked before any query
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code {@code UNSUPPORTED_RELATION_CONSTRAINT} if a constraint uses a clause other than where, limit, offset
     *     or groupBy
     */
    public ModelCollection<T> loadAggregate(Map<String, Consumer<EloquentBuilder<?>>> relations,
            String column, String function) {
        return many(relations, column, function);
    }

    /**
     * Loads the column of one related row onto every model, named {@code relation_column}, as
     * {@link EloquentBuilder#withAggregate(String, String)}.
     *
     * @param relation the relation name, optionally {@code "name as alias"}, never {@code null}
     * @param column the related column, never {@code null}
     * @return this collection
     * @throws NullPointerException if an argument is {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code {@code MODEL_CLASS_MISMATCH} if the models are of more than one class
     * @throws org.aristonis.diwan.database.eloquent.exception.RelationNotFoundException if a name is
     *     not a relation of the model or is a dotted path; checked before any query
     */
    public ModelCollection<T> loadAggregate(String relation, String column) {
        return single(relation, column, null);
    }

    private ModelCollection<T> single(String relation, String column, String function) {
        Objects.requireNonNull(relation, "relation");
        Objects.requireNonNull(column, "column");
        return aggregate(WithParser.parseAggregates(relation), column, function);
    }

    private ModelCollection<T> many(Map<String, Consumer<EloquentBuilder<?>>> relations, String column,
            String function) {
        Objects.requireNonNull(relations, "relations");
        Objects.requireNonNull(column, "column");
        return aggregate(WithParser.parseAggregates(relations), column, function);
    }

    private ModelCollection<T> aggregate(Map<String, Consumer<EloquentBuilder<?>>> parsed, String column,
            String function) {
        // A class literal does not initialise Relation, and its initialiser registers the bridge.
        Relation.ensureInitialised();
        perConnection(
                group -> Access.relations().loadAggregate(group, parsed, column, function),
                "Cannot load aggregates onto models of different classes", "model");
        return this;
    }
}
