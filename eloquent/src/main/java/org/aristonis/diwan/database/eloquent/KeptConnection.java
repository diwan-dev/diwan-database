// --- about start ---
// desc: The connection one model is bound to or stays on, and the lookup that uses it.
// outline: runLent, liveLoan, current, resolve, connectionNameOf, nameToKeep, keep,
//   nameForOthers, bindByUser, loan, borrow, dropName, rememberBinding, remember, passOn,
//   lendOn, unlent, adopt, isShared, keyOf, Key, zone, rememberZone.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.eloquent.exception.internal.ModelErrors;
import org.aristonis.diwan.database.eloquent.internal.FactoryLoan;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.query.QueryFactory;

/**
 * Where one model finds its connection: the factory or resolver it is bound to, and the name it
 * stays on once it is loaded or inserted, so that a later change of the resolver's default, such
 * as the end of a {@code usingConnection} block, does not move it. A model whose class names a
 * connection keeps none; made through a relation, it looks its name up in the other model's
 * resolver, never taking that model's factory or loan. A factory wins over a resolver when a
 * model has both.
 *
 * <p>A {@link FactoryLoan}, such as that of a transaction, wins over the bound factory while it is
 * open and leaves it as it was. A model on a loan that was rolled back, itself or one outside it,
 * answers with that loan's ended factory, whatever the model did inside: what it holds may no
 * longer match the database.
 *
 * <p>It also notes the time zone of the connection a model was read or written on, so the model
 * still reads its dates once that connection cannot be reached.
 */
final class KeptConnection {

    QueryFactory factory;
    ConnectionResolver resolver;
    private FactoryLoan loan;
    private String name;
    // One instance per connection, so a result of many rows shares it.
    ZoneId zone;

    /**
     * Notes the zone of the connection the model is on now, UTC when that has none, unless a zone
     * is noted already or the model has no connection to ask.
     *
     * @param model the model this belongs to, never {@code null}
     */
    void rememberZone(Model model) {
        if (zone != null || !model.hasConnection()) {
            return;
        }
        try {
            zone = resolve(model).connection().getTimeZone().orElse(ZoneOffset.UTC);
        } catch (DiwanDatabaseException unresolvable) {
            // Noting the zone must not fail a read or write that worked; a later use of the zone
            // asks the connection again and reports this there.
        }
    }

    /**
     * Runs work with the model on a loan, then puts back the earlier one. A model that carried
     * none stays on the loan outside this one, if there is one, as it belongs to that
     * transaction. The loan is not settled.
     *
     * @param <R> the type of the result
     * @param next the loan, or {@code null} to run the work as things stand
     * @param work the work, never {@code null}
     * @return the result of the work
     */
    <R> R runLent(FactoryLoan next, Supplier<R> work) {
        if (next == null) {
            return work.get();
        }
        FactoryLoan prior = loan;
        loan = next;
        try {
            return work.get();
        } finally {
            // A factory the work bound itself has dropped the loan and stays.
            if (loan == next) {
                loan = prior != null ? prior : next.outer();
            }
        }
    }

    /** Returns the innermost open loan the model is on, or {@code null}. */
    FactoryLoan liveLoan() {
        return loan == null ? null : loan.live();
    }

    /**
     * Returns the ended factory of a rolled back loan, else the open loan's, else the bound one,
     * or {@code null}.
     */
    QueryFactory current() {
        FactoryLoan undone = loan == null ? null : loan.rolledBack();
        if (undone != null) {
            return undone.factory();
        }
        FactoryLoan open = liveLoan();
        return open != null ? open.factory() : factory;
    }

    /**
     * Returns the lent or bound factory, else the factory of the class's connection name,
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
     * Returns the name of the connection a model is on: that of the lent or bound factory,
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

    // The name a model made from this one stays on. Before the insert of a save in a
    // transaction, only the loan knows it.
    String nameForOthers() {
        FactoryLoan open = liveLoan();
        return name != null || open == null ? name : open.name();
    }

    /** Keeps a name, unless one is already kept; {@code null} keeps nothing. */
    void keep(String next) {
        if (name == null) {
            name = next;
        }
    }

    /** Binds a factory the caller chose, which stays and drops any loan. */
    void bindByUser(QueryFactory next) {
        factory = next;
        loan = null;
        zone = null;
    }

    /** Returns the loan the model carries, open or not, or {@code null}. */
    FactoryLoan loan() {
        return loan;
    }

    /** Puts the model on a loan; {@code null} takes it off. */
    void borrow(FactoryLoan next) {
        loan = next;
    }

    /** Drops the kept name, so a later {@link #keep(String)} takes effect. */
    void dropName() {
        name = null;
    }

    /**
     * Remembers the bound factory, the resolver, the kept name and the noted zone, not the loan.
     *
     * @return the step that puts them on a model's connection, holding no reference to this one,
     *     never {@code null}
     */
    Consumer<KeptConnection> rememberBinding() {
        QueryFactory priorFactory = factory;
        ConnectionResolver priorResolver = resolver;
        String priorName = name;
        ZoneId priorZone = zone;
        return to -> {
            to.factory = priorFactory;
            to.resolver = priorResolver;
            to.name = priorName;
            to.zone = priorZone;
        };
    }

    /**
     * Remembers the bound factory, the resolver, the kept name, the noted zone and the loan.
     *
     * @return the step that puts them back, never {@code null}
     */
    Runnable remember() {
        Consumer<KeptConnection> binding = rememberBinding();
        FactoryLoan priorLoan = loan;
        return () -> {
            binding.accept(this);
            loan = priorLoan;
        };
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
            to.kept.keep(from.kept.nameForOthers());
        }
    }

    /**
     * Gives a model made from another one that model's loan and kept name. The new model is
     * already bound to the other one's own factory and resolver.
     *
     * @param from the model the new one is made from, never {@code null}
     * @param to the new model, never {@code null}
     */
    static void lendOn(Model from, Model to) {
        to.kept.loan = from.kept.loan;
        passOn(from, to);
    }

    // A replica is a new model, so a rolled back loan does not follow it.
    static <M extends Model> M unlent(M copy) {
        KeptConnection to = copy.kept;
        if (to.loan != null && to.loan.rolledBack() != null) {
            to.loan = to.liveLoan();
        }
        return copy;
    }

    /**
     * Puts a child that is about to be saved through a relation on its parent's connection. A
     * child bound to no factory and no resolver takes the parent's, with the parent's loan, and
     * the name the parent stays on goes over any name the child was created with, unless the
     * parent is bound to a factory. A child whose class names a connection takes only the
     * parent's resolver, and only when it is bound to nothing. An existing child and one bound to
     * another resolver are left alone.
     *
     * @param parent the model the relation belongs to, never {@code null}
     * @param child the related model, never {@code null}
     */
    static void adopt(Model parent, Model child) {
        if (child.exists()) {
            return;
        }
        KeptConnection from = parent.kept;
        KeptConnection to = child.kept;
        boolean isUnbound = to.factory == null && to.resolver == null;
        if (child.getConnectionName() != null) {
            if (isUnbound) {
                to.resolver = from.resolver;
            }
            return;
        }
        // A replica carries its source's zone, which its parent's connection may not share.
        to.zone = null;
        if (isUnbound) {
            to.factory = from.factory;
            to.resolver = from.resolver;
            if (from.loan != null) {
                to.loan = from.loan;
            }
        }
        String passed = from.nameForOthers();
        if (passed != null && from.factory == null && to.resolver == from.resolver) {
            to.name = passed;
        }
    }

    /**
     * Tells whether two models are sure to read from the same connection, without building one:
     * both bound to factories of one connection, or both unbound with the same class connection
     * name and kept name. Either way they need the same resolver, which their related models
     * that name a connection are looked up in.
     *
     * @param first a model, never {@code null}
     * @param second another model, never {@code null}
     * @return whether one eager load may serve both
     */
    static boolean isShared(Model first, Model second) {
        QueryFactory mine = first.kept.current();
        QueryFactory theirs = second.kept.current();
        if (ConnectionResolver.identityOf(first.kept.resolver)
                != ConnectionResolver.identityOf(second.kept.resolver)) {
            return false;
        }
        if (mine != null || theirs != null) {
            return mine != null && theirs != null && mine.connection() == theirs.connection();
        }
        return Objects.equals(first.getConnectionName(), second.getConnectionName())
                && Objects.equals(first.kept.name, second.kept.name);
    }

    /**
     * Returns what tells the database a model is on apart from others, without building a
     * connection. A loan is left out, so a transaction does not split one database.
     *
     * @param model a model, never {@code null}
     * @return the key, never {@code null}
     */
    static Key keyOf(Model model) {
        KeptConnection kept = model.kept;
        Connection bound = kept.factory == null ? null : kept.factory.connection();
        return new Key(ConnectionResolver.identityOf(kept.resolver), bound,
                kept.connectionNameOf(model));
    }

    /**
     * A resolver, the connection of a bound factory and a connection name, the first two compared
     * by identity: a name alone does not tell two databases apart.
     */
    static final class Key {

        private final Object resolver;
        private final Connection bound;
        private final String name;

        private Key(Object resolver, Connection bound, String name) {
            this.resolver = resolver;
            this.bound = bound;
            this.name = name;
        }

        String name() {
            return name;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Key key && resolver == key.resolver && bound == key.bound
                    && Objects.equals(name, key.name);
        }

        @Override
        public int hashCode() {
            int hash = 31 * System.identityHashCode(resolver) + System.identityHashCode(bound);
            return 31 * hash + Objects.hashCode(name);
        }
    }
}
