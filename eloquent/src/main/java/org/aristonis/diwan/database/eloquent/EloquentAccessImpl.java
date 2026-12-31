// --- about start ---
// desc: Gives the relation package access to the model package members that are not public.
// outline: newCollection, copy, touches, autoload, compositeKeyOf, markExisting, newQueryOn,
//   relationMap, runLent, liveLoan, lend, newRelated, rememberState, saveThrough, writeThrough
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.aristonis.diwan.database.eloquent.casts.Cast;
import org.aristonis.diwan.database.eloquent.exception.UnregisteredModelException;
import org.aristonis.diwan.database.eloquent.internal.AliasCounter;
import org.aristonis.diwan.database.eloquent.internal.EloquentAccess;
import org.aristonis.diwan.database.eloquent.internal.FactoryLoan;
import org.aristonis.diwan.database.eloquent.relations.RelationMap;

/**
 * Gives the relation package the model package's package-private members, without reflection.
 *
 * <p>Registered once by {@link ModelQuery}'s static initialiser. Keeps no state and is safe to
 * call from any thread.
 */
final class EloquentAccessImpl implements EloquentAccess {

    /**
     * Creates the bridge; only {@link ModelQuery} does.
     */
    EloquentAccessImpl() {
    }

    @Override
    public <T extends Model> ModelCollection<T> newCollection(EloquentBuilder<T> source, List<T> models) {
        Objects.requireNonNull(source, "source");
        return new ModelCollection<>(Objects.requireNonNull(models, "models"), source.source);
    }

    @Override
    public <T extends Model> EloquentBuilder<T> copy(EloquentBuilder<T> builder) {
        return Objects.requireNonNull(builder, "builder").copy();
    }

    @Override
    public <T extends Model> EloquentBuilder<T> limiting(EloquentBuilder<T> builder,
            Consumer<EloquentBuilder<T>> conditions) {
        return builder.limiting(conditions);
    }

    @Override
    public <T extends Model> EloquentBuilder<T> withoutEagerLoads(EloquentBuilder<T> builder) {
        EloquentBuilder<T> copied = Objects.requireNonNull(builder, "builder").copy();
        copied.clearEagerLoads();
        return copied;
    }

    @Override
    public void shareAliases(EloquentBuilder<?> from, EloquentBuilder<?> to) {
        AliasCounter counter = Objects.requireNonNull(from, "from").aliases();
        Objects.requireNonNull(to, "to").useAliases(counter);
    }

    @Override
    public AliasCounter aliases(EloquentBuilder<?> builder) {
        return Objects.requireNonNull(builder, "builder").aliases();
    }

    @Override
    public void useTableAlias(Model model, String alias) {
        Objects.requireNonNull(model, "model").useTableAlias(Objects.requireNonNull(alias, "alias"));
    }

    @Override
    public Map<String, Consumer<EloquentBuilder<?>>> parseWith(String... relations) {
        return WithParser.parse(relations);
    }

    @Override
    public Model newInstanceLike(Model model) {
        return Objects.requireNonNull(model, "model").newInstanceLike();
    }

    @Override
    public AtomicReference<Object> relationRegistrySlot(Model model) {
        return entryOf(model).relationRegistry();
    }

    @Override
    public RelationMap<?> relationMap(Model model) {
        return Objects.requireNonNull(Objects.requireNonNull(model, "model").relations(), "relations");
    }

    @Override
    public <T extends Model> EloquentBuilder<T> newQueryOn(T model) {
        // Safe: the registry keys each entry by its own model class.
        @SuppressWarnings("unchecked")
        ModelQuery<T> entry = (ModelQuery<T>) entryOf(model);
        if (model.isBound()) {
            entry = entry.following(model);
        }
        T template = entry.newModel();
        if (!model.isBound()) {
            KeptConnection.passOn(model, template);
        }
        return new EloquentBuilder<>(entry, template);
    }

    @Override
    public Set<String> touches(Model model) {
        return Objects.requireNonNull(Objects.requireNonNull(model, "model").touches(), "touches");
    }

    @Override
    public AtomicReference<Object> touchesSlot(Model model) {
        return entryOf(model).touchesSlot();
    }

    @Override
    public void fireSaved(Model model) {
        Objects.requireNonNull(model, "model").saved();
    }

    @Override
    public <R> R runLent(Model model, FactoryLoan loan, Supplier<R> work) {
        Objects.requireNonNull(work, "work");
        return Objects.requireNonNull(model, "model").kept.runLent(loan, work);
    }

    @Override
    public FactoryLoan liveLoan(Model model) {
        return Objects.requireNonNull(model, "model").kept.liveLoan();
    }

    @Override
    public void lend(Model model, FactoryLoan loan) {
        Objects.requireNonNull(model, "model").kept.borrow(Objects.requireNonNull(loan, "loan"));
    }

    @Override
    public <M extends Model> M newRelated(M template, Model parent) {
        M instance = Objects.requireNonNull(template, "template").newInstance();
        Model related = instance;
        // The template's name is the default of when the relation was built.
        related.kept.dropName();
        KeptConnection.passOn(Objects.requireNonNull(parent, "parent"), related);
        return instance;
    }

    @Override
    public void forgetName(Model model) {
        if (!Objects.requireNonNull(model, "model").exists()) {
            model.kept.dropName();
        }
    }

    @Override
    public Runnable rememberState(Model model) {
        return RememberedState.of(Objects.requireNonNull(model, "model"));
    }

    @Override
    public boolean saveThrough(Model parent, Model child, BooleanSupplier save) {
        return writeThrough(parent, child, () -> {
            Runnable putBack = child.kept.remember();
            KeptConnection.adopt(parent, child);
            try {
                return save.getAsBoolean();
            } finally {
                // Only an inserted model stays on a connection.
                if (!child.exists()) {
                    putBack.run();
                }
            }
        });
    }

    @Override
    public <T> T writeThrough(Model parent, Model child, Supplier<T> work) {
        Objects.requireNonNull(parent, "parent");
        Objects.requireNonNull(work, "work");
        // The level is that of the connection the child takes from the parent, while the state is
        // read before it takes it.
        Runnable putBack = Objects.requireNonNull(child, "child").kept.remember();
        KeptConnection.adopt(parent, child);
        int level = ModelUndo.levelOf(child);
        putBack.run();
        return child.asWrite(level, work);
    }

    @Override
    public Map<String, Cast<?>> castsToMerge(EloquentBuilder<?> builder) {
        return Objects.requireNonNull(builder, "builder").castsToMerge();
    }

    @Override
    public <T extends Model> void useRowHook(EloquentBuilder<T> builder, Consumer<? super T> hook) {
        Objects.requireNonNull(builder, "builder").useRowHook(hook);
    }

    @Override
    public Map<String, Object> takeAttributes(Model model, String prefix) {
        Objects.requireNonNull(prefix, "prefix");
        return Objects.requireNonNull(model, "model").takeAttributesWithPrefix(prefix);
    }

    @Override
    public void markExisting(Model model) {
        Objects.requireNonNull(model, "model").markExisting();
    }

    @Override
    public <M extends Model> M newRegistered(Class<M> type, Model connectionOf) {
        ModelQuery<?> entry = ModelQuery.registeredOrLoad(Objects.requireNonNull(type, "type"));
        Model model = entry.newModel();
        // A model with no connection of its own runs on the parent's; one that names a
        // connection is looked up in the parent's resolver. A registered entry is never bound,
        // so its connection name decides.
        if (!model.isBound() && connectionOf != null && connectionOf.isBound()) {
            if (model.getConnectionName() == null) {
                model = entry.following(connectionOf).newModel();
            } else if (connectionOf.kept.resolver != null) {
                model = entry.using(connectionOf.kept.resolver).newModel();
            }
        } else if (connectionOf != null && !connectionOf.isBound()) {
            KeptConnection.passOn(connectionOf, model);
        }
        return type.cast(model);
    }

    @Override
    public <T extends Model> List<List<CompositeKey>> compositeKeyChunks(EloquentBuilder<T> builder,
            List<CompositeKey> keys) {
        return CompositeKeyQueries.chunks(Objects.requireNonNull(builder, "builder"),
                Objects.requireNonNull(keys, "keys"));
    }

    @Override
    public CompositeKey compositeKeyOf(Map<String, Object> row, Model model) {
        return CompositeKeys.keyOf(Objects.requireNonNull(row, "row"), Objects.requireNonNull(model, "model"));
    }

    @Override
    public Object rawAttribute(Model model, String key) {
        return Objects.requireNonNull(model, "model").getRawAttribute(key);
    }

    private static ModelQuery<?> entryOf(Model model) {
        Class<?> type = Objects.requireNonNull(model, "model").getClass();
        ModelQuery<?> entry = ModelQuery.registered(type);
        if (entry == null) {
            throw new UnregisteredModelException(type);
        }
        return entry;
    }

    @Override
    public boolean isAutoloading(List<? extends Model> models) {
        for (Model model : Objects.requireNonNull(models, "models")) {
            if (model.isAutoloading()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void autoload(List<? extends Model> models) {
        AutoloadGroup.bind(Objects.requireNonNull(models, "models"));
    }
}
