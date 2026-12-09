// --- about start ---
// desc: Reports that a scalar read returned a row with more than one column.
// --- about end ---
package org.aristonis.diwan.database.exception;

import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.internal.MessageText;
import java.util.Collections;
import java.util.Objects;

/**
 * Reports that {@link Connection#scalar(String, Object...)} read a row with more than one column.
 *
 * <p>The code is {@code diwan.database.MULTIPLE_COLUMNS_SELECTED}, kind USAGE, with no context.
 *
 * <p>The SQL in the message has its line breaks escaped and is cut after 1000 characters.
 *
 * <p>Instances are immutable after construction and safe to share between threads.
 */
public final class MultipleColumnsSelectedException extends DiwanDatabaseException {

    private static final long serialVersionUID = 2L;

    /**
     * Creates the failure for a statement.
     *
     * @param sql the statement that selected several columns, never {@code null}
     * @throws NullPointerException if {@code sql} is {@code null}
     */
    public MultipleColumnsSelectedException(String sql) {
        super(
                DiwanDatabaseErrorCode.MULTIPLE_COLUMNS_SELECTED,
                "Scalar query selected more than one column: " + MessageText.sql(Objects.requireNonNull(sql, "sql")),
                Collections.<String, Object>emptyMap());
    }
}
