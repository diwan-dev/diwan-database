// --- about start ---
// desc: Holds a subquery compiled when it is attached, with its SQL and its bindings.
// --- about end ---
package org.aristonis.diwan.database.query;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import org.aristonis.diwan.database.exception.internal.QueryErrors;

/**
 * A subquery compiled once, when it is attached: its SQL and its bindings, taken together.
 *
 * <p>A builder is compiled with its own grammar, raw text is taken as
 * given with no bindings. Both parts are fixed at attach time, so changing the source builder
 * afterwards cannot change the outer query.
 */
final class SubQuery {
    final String sql;
    final List<Object> bindings;

    private SubQuery(String sql, List<Object> bindings) {
        this.sql = sql;
        this.bindings = bindings;
    }

    static SubQuery of(Builder query) {
        Objects.requireNonNull(query, "query");
        return new SubQuery(query.toSql(), query.getBindings());
    }

    static SubQuery of(String sql) {
        Objects.requireNonNull(sql, "query");
        if (sql.trim().isEmpty()) {
            throw QueryErrors.emptyRawSql("A raw subquery is empty");
        }
        return new SubQuery(sql, Collections.emptyList());
    }
}
