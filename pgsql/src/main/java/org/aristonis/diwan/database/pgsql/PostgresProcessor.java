// --- about start ---
// desc: Processes PostgreSQL query results, including the generated key of an insert.
// outline: PostgresProcessor, processInsertGetId
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import java.util.List;
import java.util.Objects;
import org.aristonis.diwan.database.Row;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.query.Builder;
import org.aristonis.diwan.database.query.Processor;

/**
 * Processes PostgreSQL query results.
 *
 * <p>Instances hold no state and are safe to share between threads.
 */
public class PostgresProcessor extends Processor {

    /** Creates a processor. */
    public PostgresProcessor() {
    }

    /**
     * {@inheritDoc}
     *
     * @implNote Runs {@code sql}, an {@code insert ... returning} statement, as a read on
     *     {@code query.getConnection()} and returns the {@code sequence} column of the row it
     *     returns.
     * @throws DiwanDatabaseException with code {@code INSERT_RETURNING_MISSING} if the statement returns no row or
     *     no {@code sequence} column,
     *     for example when the connection only pretends to run statements
     */
    @Override
    public Object processInsertGetId(Builder query, String sql, List<Object> values, String sequence) {
        Objects.requireNonNull(query, "query");
        Objects.requireNonNull(sql, "sql");
        Objects.requireNonNull(values, "values");
        Objects.requireNonNull(sequence, "sequence");
        Row row = query.getConnection().selectOne(sql, values)
                .orElseThrow(() -> PostgresErrors.insertReturningMissing("The insert returned no row"));
        if (!row.has(sequence)) {
            throw PostgresErrors.insertReturningMissing("The insert returned no column named " + sequence);
        }
        return toId(row.get(sequence));
    }
}
