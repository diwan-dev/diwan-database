// --- about start ---
// desc: Refuses a delete or update carrying a clause its statement cannot write.
// outline: require
// --- about end ---
package org.aristonis.diwan.database.query;

import org.aristonis.diwan.database.exception.internal.QueryErrors;

/** The check a grammar runs before it compiles a delete or an update. */
final class WriteClauseCheck {

    private WriteClauseCheck() {
    }

    // Without a join or a full select the statement holds only the table and the wheres. Dropping
    // a clause that narrows or regroups the rows would change more of them than the query matches.
    static void require(Builder query, boolean isFullSelect) {
        if (!query.joins.isEmpty() || isFullSelect) {
            return;
        }
        String clause;
        if (query.getOffset().orElse(0) > 0) {
            clause = "offset";
        } else if (!query.groups.isEmpty()) {
            clause = "groupBy";
        } else if (!query.havings.isEmpty()) {
            clause = "having";
        } else if (!query.unions.isEmpty()) {
            clause = "union";
        } else {
            return;
        }
        throw QueryErrors.unsupportedWriteClause("This delete or update cannot write the " + clause
                + " clause: its statement holds only the table and the conditions. A limit makes it"
                + " possible on a database whose grammar writes the whole query", clause);
    }
}
