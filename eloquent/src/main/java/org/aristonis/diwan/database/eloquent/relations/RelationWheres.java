// --- about start ---
// desc: Adds the condition that keeps a relation query of a keyless parent empty.
// outline: matchNoRow
// --- about end ---
package org.aristonis.diwan.database.eloquent.relations;

import java.util.Collections;
import org.aristonis.diwan.database.eloquent.EloquentBuilder;

/** The where condition a relation adds when its parent has no key. */
final class RelationWheres {

    private RelationWheres() {
    }

    /**
     * Makes the query match no row, for a parent with no key: comparing with {@code null} would
     * reach the rows whose key is null, and adding no condition would reach every row.
     *
     * @param query the query to change, never {@code null}
     * @param column the key column, never {@code null}; an empty {@code in} never compiles it
     */
    static void matchNoRow(EloquentBuilder<?> query, String column) {
        query.whereIn(column, Collections.emptyList());
    }
}
