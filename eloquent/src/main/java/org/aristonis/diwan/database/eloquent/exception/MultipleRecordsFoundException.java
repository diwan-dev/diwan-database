// --- about start ---
// desc: Signals that a sole lookup matched more than one row.
// outline: getCount
// --- about end ---
package org.aristonis.diwan.database.eloquent.exception;

import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.database.eloquent.EloquentBuilder;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;

/**
 * Thrown by {@link EloquentBuilder#sole()} when more than one row matches, with the message
 * {@code "diwan.database.MULTIPLE_RECORDS_FOUND: 2 records were found."}.
 *
 * <p>The code is {@code diwan.database.MULTIPLE_RECORDS_FOUND}, of kind {@code DATA}; the context
 * holds {@code count}.
 */
public final class MultipleRecordsFoundException extends DiwanDatabaseException {

    private static final long serialVersionUID = 2L;

    /** The number of rows found. */
    private final int count;

    /**
     * Creates the exception for the number of rows found.
     *
     * @param count the number of rows found; {@code sole} reads at most two
     */
    public MultipleRecordsFoundException(int count) {
        super(DiwanDatabaseErrorCode.MULTIPLE_RECORDS_FOUND, count + " records were found.", context(count));
        this.count = count;
    }

    private static Map<String, Object> context(int count) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("count", count);
        return context;
    }

    /**
     * Returns the number of rows found.
     *
     * @return the count
     */
    public int getCount() {
        return count;
    }
}
