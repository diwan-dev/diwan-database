// --- about start ---
// desc: Runs the statement of a watched write under the kind the unwatched write reports.
// outline: WriteStatements, read, affect
// --- about end ---
package org.aristonis.diwan.database.internal;

import java.util.List;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.QueryKind;
import org.aristonis.diwan.database.Rows;

/**
 * Sends a write under a {@link QueryKind} of the caller's choice, when the public method that
 * gives the needed result has another one. A connection that is not one of the library's own
 * runs it under the kind of that method. For the query package only; not part of the API.
 */
@Internal
public final class WriteStatements {

    private WriteStatements() {
    }

    /**
     * Runs a statement that returns rows.
     *
     * @param connection the connection to run on
     * @param kind the kind the query events report
     * @param sql the statement
     * @param bindings the values of the parameters
     * @return the rows
     * @throws org.aristonis.diwan.database.exception.QueryException if the database refuses it
     */
    public static Rows read(Connection connection, QueryKind kind, String sql,
            List<Object> bindings) {
        if (!(connection instanceof AbstractConnection)) {
            return connection.select(sql, bindings);
        }
        return ((AbstractConnection) connection).query(sql, Bindings.check(bindings), kind);
    }

    /**
     * Runs a statement that returns a row count.
     *
     * @param connection the connection to run on
     * @param kind the kind the query events report
     * @param sql the statement
     * @param bindings the values of the parameters
     * @return the number of rows changed
     * @throws org.aristonis.diwan.database.exception.QueryException if the database refuses it
     */
    public static int affect(Connection connection, QueryKind kind, String sql,
            List<Object> bindings) {
        if (!(connection instanceof AbstractConnection)) {
            return connection.affectingStatement(sql, bindings);
        }
        return ((AbstractConnection) connection).affect(sql, Bindings.check(bindings), kind);
    }
}
