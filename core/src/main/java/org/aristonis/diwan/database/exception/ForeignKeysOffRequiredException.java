// --- about start ---
// desc: Reports a schema change in a transaction that needs foreign key enforcement off, which
//   must be set before the transaction starts.
// --- about end ---
package org.aristonis.diwan.database.exception;

import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.database.schema.Schema;

/**
 * Thrown when a schema change inside a transaction needs foreign key enforcement off, which the
 * database can only switch before the transaction starts.
 *
 * <p>Its code is {@code diwan.database.FOREIGN_KEYS_OFF_REQUIRED}, of kind {@code USAGE}; the
 * context holds {@code table}.
 *
 * <p>On SQLite this is a rebuild of a table other tables point at: with enforcement on, dropping the
 * old table would apply their delete actions. The migrator catches it and runs the migration again
 * with enforcement off; other callers run the change through
 * {@link Schema#withoutForeignKeyConstraints(java.util.function.Consumer)}.
 */
public class ForeignKeysOffRequiredException extends DiwanDatabaseException {

    private static final long serialVersionUID = 2L;

    /**
     * Creates the exception.
     *
     * @param table the table that must be rebuilt, never {@code null}
     * @param message the explanation, never {@code null}
     * @throws NullPointerException if {@code table} or {@code message} is {@code null}
     */
    public ForeignKeysOffRequiredException(String table, String message) {
        super(DiwanDatabaseErrorCode.FOREIGN_KEYS_OFF_REQUIRED, message, context(table));
    }

    private static Map<String, Object> context(String table) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("table", table);
        return context;
    }
}
