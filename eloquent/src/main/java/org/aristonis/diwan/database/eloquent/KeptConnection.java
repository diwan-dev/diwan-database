// --- about start ---
// desc: The connection one model is bound to or stays on, and the lookup that uses it.
// outline: runOn, current, resolve, connectionNameOf, nameToKeep, name, keep, restore, passOn,
//   adopt, isShared.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import java.util.Objects;
import java.util.function.Supplier;
import org.aristonis.diwan.database.eloquent.exception.internal.ModelErrors;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.query.QueryFactory;

/**
 * Where one model finds its connection: the factory or resolver it is bound to, and the name it
 * stays on once it is loaded or inserted, so that a later change of the resolver's default, such
 * as the end of a {@code usingConnection} block, does not move it. A model whose class names a
 * connection keeps none.
 *
 * <p>A temporary factory, set for the length of one piece of work such as a transaction, wins over
 * the bound one and leaves it as it was.
 */
final class KeptConnection {

    QueryFactory factory;
    ConnectionResolver resolver;
    private QueryFactory temporary;
    private String name;

    /**
     * Runs work with a temporary factory, then puts back the earlier one.
     *
     * @param <R> the type of the result
     * @param next the factory to run on, or {@code null} to run the work as things stand
     * @param work the work, never {@code null}
     * @return the result of the work
     */
    <R> R runOn(QueryFactory next, Supplier<R> work) {
        if (next == null) {
            return work.get();
        }
        QueryFactory prior = temporary;
        temporary = next;
        try {
            return work.get();
        } finally {
            temporary = prior;
        }
    }

    /** Returns the temporary factory, else the bound one, or {@code null}. */
    QueryFactory current() {
        return temporary != null ? temporary : factory;
    }

    /**
     * Returns the temporary or bound factory, else the factory of the class's connection name,
     * else of the kept one, else of the default, looked up in the model's resolver or, without
     * one, the process-wide default resolver.
     *
     * @param model the model this belongs to, never {@code null}
     * @return the factory, never {@code null}
     * @throws DiwanDatabaseException with code {@code NO_CONNECTION_FOR_MODEL} if there is no
     *     factory and no resolver, or with code {@code UNKNOWN_CONNECTION} if the resolver has no
     *     connection of the name
     */
    QueryFactory resolve(Model model) {
        QueryFactory held = current();
        if (held != null) {
            return held;
        }
        ConnectionResolver found = ownOrDefault();
        if (found == null) {
            String type = model.getClass().getName();
            throw ModelErrors.noConnectionForModel("No connection for model [" + type
                    + "]: use ModelQuery.on(...) or ModelQuery.using(...), or install "
                    + "ConnectionResolver.setDefault(...)", type);
        }
        String declared = model.getConnectionName();
        return found.resolve(declared != null ? declared : name);
    }

    /**
     * Returns the name of the connection a model is on: that of the temporary or bound factory,
     * else the one behind the class's, kept or default name. Builds no connection, runs no
     * statement and does not fail on a closed manager or an unknown name.
     *
     * @param model the model this belongs to, never {@code null}
     * @return the name; without a resolver, or with a closed manager, the class's or kept name,
     *     {@code null} when there is neither
     */
    String connectionNameOf(Model model) {
        QueryFactory held = current();
        if (held != null) {
            return held.connection().getName();
        }
        String declared = model.getConnectionName();
        String key = declared != null ? declared : name;
        ConnectionResolver found = ownOrDefault();
        return found == null ? key : found.connectionNameBehind(key);
    }

    /**
     * Returns the name a model would be inserted on now, without failing when there is no
     * resolver.
     *
     * @param model the model this belongs to, never {@code null}
     * @return the kept name, else the resolver's default; {@code null} for a model that exists,
     *     one bound to a factory, one whose class names a connection, or when there is no resolver
     * @throws DiwanDatabaseException if the resolver's database manager is closed
     */
    String nameToKeep(Model model) {
        // A bound factory wins anyway, and a closed default manager would throw for nothing.
        if (model.exists() || factory != null || model.getConnectionName() != null) {
            return null;
        }
        if (name != null) {
            return name;
        }
        ConnectionResolver found = ownOrDefault();
        return found == null ? null : found.getDefaultConnection();
    }

    private ConnectionResolver ownOrDefault() {
        return resolver != null ? resolver : ConnectionResolver.getDefault().orElse(null);
    }

    /** Returns the kept name, or {@code null}. */
    String name() {
        return name;
    }

    /** Keeps a name, unless one is already kept; {@code null} keeps nothing. */
    void keep(String next) {
        if (name == null) {
            name = next;
        }
    }

    /** Puts back an earlier value of {@link #name()}. */
    void restore(String previous) {
        name = previous;
    }

    /**
     * Keeps on a model the name another model stays on, when the receiving model's class names no
     * connection and it keeps none yet.
     *
     * @param from the model whose kept name to pass on, never {@code null}
     * @param to the receiving model, never {@code null}
     */
    static void passOn(Model from, Model to) {
        if (to.getConnectionName() == null) {
            to.kept.keep(from.kept.name);
        }
    }

    /**
     * Puts a child that is about to be saved through a relation on its parent's connection. A
     * child bound to no factory and no resolver takes the parent's, and the name the parent stays
     * on goes over any name the child was created with, unless the parent is bound to a factory.
     * An existing child, one whose class names a connection, and one bound to another resolver are
     * left alone.
     *
     * @param parent the model the relation belongs to, never {@code null}
     * @param child the related model, never {@code null}
     * @return the parent's temporary factory when the child's save must run on it, else
     *     {@code null}
     */
    static QueryFactory adopt(Model parent, Model child) {
        if (child.exists() || child.getConnectionName() != null) {
            return null;
        }
        KeptConnection from = parent.kept;
        KeptConnection to = child.kept;
        boolean isUnbound = to.factory == null && to.resolver == null;
        if (isUnbound) {
            to.factory = from.factory;
            to.resolver = from.resolver;
        }
        if (from.name != null && from.factory == null && to.resolver == from.resolver) {
            to.name = from.name;
        }
        return isUnbound ? from.temporary : null;
    }

    /**
     * Tells whether two models are sure to read from the same connection, without building one:
     * both bound to factories of one connection, or both unbound with the same resolver, class
     * connection name and kept name.
     *
     * @param first a model, never {@code null}
     * @param second another model, never {@code null}
     * @return whether one eager load may serve both
     */
    static boolean isShared(Model first, Model second) {
        QueryFactory mine = first.kept.current();
        QueryFactory theirs = second.kept.current();
        if (mine != null || theirs != null) {
            return mine != null && theirs != null && mine.connection() == theirs.connection();
        }
        return first.kept.resolver == second.kept.resolver
                && Objects.equals(first.getConnectionName(), second.getConnectionName())
                && Objects.equals(first.kept.name, second.kept.name);
    }
}
