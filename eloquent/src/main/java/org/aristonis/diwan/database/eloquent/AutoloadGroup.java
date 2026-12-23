// --- about start ---
// desc: Loads a missing relation in one eager load for the models of a result on one connection.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.aristonis.diwan.database.eloquent.internal.Access;

/**
 * The models of one result that load a missing relation together: the first read of a relation on
 * any member loads it for every member of the same class and connection that lacks it, in one
 * eager load, so members of another database load their own.
 *
 * <p>A group is shared by its members and is not thread safe: a load changes every member from the
 * reader's thread. It holds its own read-only copy of the member list, so one held member keeps the
 * whole group alive.
 */
final class AutoloadGroup {

    private final List<Model> members;

    private AutoloadGroup(List<? extends Model> models) {
        this.members = Collections.unmodifiableList(new ArrayList<>(models));
    }

    /**
     * Puts the models in one new group, replacing any group a model had.
     *
     * @param models the models of one result, never {@code null}; empty does nothing
     * @throws NullPointerException if {@code models} is {@code null}
     */
    static void bind(List<? extends Model> models) {
        if (models.isEmpty()) {
            return;
        }
        AutoloadGroup group = new AutoloadGroup(models);
        for (Model model : group.members) {
            model.joinAutoloadGroup(group);
        }
    }

    /**
     * Puts the models in one new group when automatic eager loading is on and there are several.
     *
     * @param models the models of one result, never {@code null}
     * @throws NullPointerException if {@code models} is {@code null}
     */
    static void bindIfEnabled(List<? extends Model> models) {
        if (models.size() > 1 && ModelQuery.automaticallyEagerLoadsRelationships()) {
            bind(models);
        }
    }

    /**
     * Loads a relation on every member of the reader's class and connection that has not loaded it
     * yet.
     *
     * @param reader the member that reads the relation, never {@code null}
     * @param name the relation name, never {@code null}
     * @return whether the reader has the relation loaded afterwards
     * @throws org.aristonis.diwan.database.eloquent.exception.RelationNotFoundException if the name
     *     is not a relation
     * @throws RuntimeException if the load fails; the relation is then unset on every model that
     *     was to load it, whatever the failure
     */
    boolean load(Model reader, String name) {
        List<Model> missing = new ArrayList<>();
        for (Model member : members) {
            if (member.getClass() == reader.getClass() && !member.relationLoaded(name)
                    && KeptConnection.isShared(reader, member)) {
                missing.add(member);
            }
        }
        if (missing.isEmpty()) {
            return reader.relationLoaded(name);
        }
        boolean isLoaded = false;
        try {
            Access.relations().loadMissing(missing, WithParser.parse(name));
            isLoaded = true;
        } finally {
            if (!isLoaded) {
                // The loader marks each model loaded before it queries; undo that for the whole batch.
                for (Model member : missing) {
                    member.unsetRelation(name);
                }
            }
        }
        return reader.relationLoaded(name);
    }
}
