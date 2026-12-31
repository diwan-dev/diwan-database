// --- about start ---
// desc: Declares how one database runs each write and reports the keys of the rows it changed.
// outline: RowWrites, keyColumns, insert, insertOrIgnore, insertGetId, insertUsing, upsert,
//   update, delete, prepare, withoutListeners, affect, Written
// --- about end ---
package org.aristonis.diwan.database.query;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.QueryKind;
import org.aristonis.diwan.database.internal.WriteStatements;

/**
 * Runs the writes of one database and reports the keys of the rows each one changed, for the row
 * hooks. A database grammar hands out its implementation through {@code rowWrites()}.
 *
 * <p>Every method gets a builder already bound to the connection of the transaction of the write,
 * and runs its statements on {@link Builder#getConnection()}. The write was compiled once by then,
 * so a query the grammar cannot write is already refused. The key columns are the ones
 * {@link #keyColumns} returned for the same builder, never empty, and each key of the result maps
 * them to the values the database returned, in that order. A write that sets a key column is
 * refused before a method is called. No method is called with no rows.
 *
 * <p>An instance serves one write: {@code rowWrites()} gives a new one each time, so it may keep
 * what it read about the table.
 */
@Internal
public abstract class RowWrites {

    /** Creates the writes. */
    protected RowWrites() {
    }

    /**
     * Readies the database for a watched write. It is the first call of the write, inside its
     * transaction and before {@link #keyColumns}. Does nothing unless a subclass overrides it.
     *
     * @param query the query, never {@code null}, with a table
     * @throws org.aristonis.diwan.database.exception.QueryException if the database refuses a statement
     */
    public void prepare(Builder query) {
    }

    /**
     * Returns the columns that identify a row of the query's table.
     *
     * @param query the query, never {@code null}, with a table
     * @return the key columns as the database names them, in key order, never {@code null}; empty
     *     when the table has no usable key
     * @throws org.aristonis.diwan.database.exception.QueryException if the database refuses the read
     */
    public abstract List<String> keyColumns(Builder query);

    /**
     * Inserts rows.
     *
     * @param query the query, never {@code null}
     * @param rows the rows, never {@code null} or empty, all with the same columns
     * @param key the key columns, never {@code null} or empty
     * @return the count and the keys, never {@code null}
     * @throws org.aristonis.diwan.database.exception.QueryException if the database refuses the insert
     */
    public abstract Written insert(Builder query, List<? extends Map<String, ?>> rows, List<String> key);

    /**
     * Inserts rows, skipping each that would break a unique or primary key constraint.
     *
     * @param query the query, never {@code null}
     * @param rows the rows, never {@code null} or empty, all with the same columns
     * @param key the key columns, never {@code null} or empty
     * @return the count and the keys of the rows inserted only, never {@code null}
     * @throws org.aristonis.diwan.database.exception.QueryException if the database refuses the insert
     */
    public abstract Written insertOrIgnore(Builder query, List<? extends Map<String, ?>> rows,
            List<String> key);

    /**
     * Inserts one row and returns the value of its {@code sequence} column as the id.
     *
     * @param query the query, never {@code null}
     * @param row the row, never {@code null}
     * @param sequence the column whose value is the new id, never {@code null}; the key need not
     *     hold it
     * @param key the key columns, never {@code null} or empty
     * @return the count, the key and the id, never {@code null}; the id is normalized as
     *     {@code Processor} normalizes a returned key
     * @throws org.aristonis.diwan.database.exception.QueryException if the database refuses the insert
     */
    public abstract Written insertGetId(Builder query, Map<String, ?> row, String sequence,
            List<String> key);

    /**
     * Inserts the rows a subquery returns.
     *
     * @param query the query, never {@code null}
     * @param columns the target columns, never {@code null}; empty or {@code ["*"]} leaves the
     *     column list out
     * @param sql the subquery's SQL, never {@code null}
     * @param bindings the subquery's bindings, already prepared for the database, never
     *     {@code null}
     * @param isIgnoring whether a row breaking a unique or primary key constraint is skipped
     * @param key the key columns, never {@code null} or empty
     * @return the count and the keys of the rows inserted, never {@code null}
     * @throws org.aristonis.diwan.database.exception.QueryException if the database refuses the insert
     */
    public abstract Written insertUsing(Builder query, List<String> columns, String sql,
            List<Object> bindings, boolean isIgnoring, List<String> key);

    /**
     * Inserts rows and updates the ones that conflict on the unique columns.
     *
     * @param query the query, never {@code null}
     * @param rows the rows, never {@code null} or empty, none without columns
     * @param uniqueBy the columns of the unique index, never {@code null} or empty
     * @param excluded the columns to take from the refused row, never {@code null}
     * @param values the columns to set to a given value, never {@code null}; with {@code excluded}
     *     both empty, a conflicting row is left as it is and is not reported
     * @param key the key columns, never {@code null} or empty
     * @return the count and the keys of the rows inserted or updated, never {@code null}
     * @throws org.aristonis.diwan.database.exception.QueryException if the database refuses the statement
     */
    public abstract Written upsert(Builder query, List<? extends Map<String, ?>> rows, List<String> uniqueBy,
            List<String> excluded, Map<String, ?> values, List<String> key);

    /**
     * Updates the rows the query matches.
     *
     * @param query the query, never {@code null}
     * @param values the columns and new values, never {@code null} or empty; an
     *     {@code Expression} is written as given, a {@link Builder} as a subquery
     * @param key the key columns, never {@code null} or empty
     * @return the count and the keys, never {@code null}
     * @throws org.aristonis.diwan.database.exception.QueryException if the database refuses the update
     */
    public abstract Written update(Builder query, Map<String, ?> values, List<String> key);

    /**
     * Deletes the rows the query matches.
     *
     * @param query the query, never {@code null}
     * @param key the key columns, never {@code null} or empty
     * @return the count and the keys, never {@code null}
     * @throws org.aristonis.diwan.database.exception.QueryException if the database refuses the delete
     */
    public abstract Written delete(Builder query, List<String> key);

    /**
     * Runs work and keeps back the query events of the statements inside it, on the calling
     * thread. The listeners and slow-query handlers get them right after the work, in order.
     * Failed-statement events are not kept back. Calls nest, and the outermost one sends.
     *
     * @param <T> the type of the result
     * @param query the query whose connection runs the statements, never {@code null}
     * @param work the work to run, never {@code null}
     * @return the result of the work, may be {@code null}
     * @throws NullPointerException if an argument is {@code null}
     * @throws org.aristonis.diwan.database.exception.ListenerFailedException if a listener fails
     *     and the work did not; when the work fails too, this failure is suppressed on it
     * @throws RuntimeException any failure of the work
     */
    protected static <T> T withoutListeners(Builder query, Supplier<T> work) {
        return query.getConnection().events().holdQueryEvents(work);
    }

    /**
     * Runs a statement that returns a row count and reports it under the given kind, so a watched
     * write reports the kind of the unwatched one.
     *
     * @param query the query whose connection runs the statement, never {@code null}
     * @param kind the kind the query events report, never {@code null}
     * @param sql the statement, never {@code null}
     * @param bindings the values of the parameters, never {@code null}
     * @return the number of rows changed
     * @throws org.aristonis.diwan.database.exception.QueryException if the database refuses it
     */
    protected static int affect(Builder query, QueryKind kind, String sql, List<Object> bindings) {
        return WriteStatements.affect(query.getConnection(), kind, sql, bindings);
    }

    /**
     * Returns the prepared bindings of an insert of rows, in the order the grammar writes them.
     *
     * @param query the query, never {@code null}
     * @param rows the rows, never {@code null} or empty
     * @return the bindings, {@code Expression} values left out, never {@code null}
     * @throws NullPointerException if an argument is {@code null}
     */
    protected final List<Object> insertBindings(Builder query, List<? extends Map<String, ?>> rows) {
        return query.getGrammar().prepareBindings(rowValues(query.getGrammar(), rows));
    }

    /**
     * Returns the prepared bindings of an upsert: the row values, then the values to set.
     *
     * @param query the query, never {@code null}
     * @param rows the rows, never {@code null} or empty
     * @param values the columns to set to a given value, never {@code null}
     * @return the bindings, {@code Expression} values left out, never {@code null}
     * @throws NullPointerException if an argument is {@code null}
     */
    protected final List<Object> upsertBindings(Builder query, List<? extends Map<String, ?>> rows,
            Map<String, ?> values) {
        return query.getGrammar().prepareBindings(upsertValues(query.getGrammar(), rows, values));
    }

    /**
     * Compiles the grammar's insert that skips conflicting rows.
     *
     * @param query the query, never {@code null}
     * @param rows the rows, never {@code null} or empty
     * @return the SQL, never {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code
     *     {@code UNSUPPORTED_BY_DRIVER} if the grammar has no such SQL
     */
    protected final String compileInsertOrIgnore(Builder query, List<? extends Map<String, ?>> rows) {
        return query.getGrammar().compileInsertOrIgnore(query, rows);
    }

    /**
     * Compiles the grammar's upsert.
     *
     * @param query the query, never {@code null}
     * @param rows the rows, never {@code null} or empty
     * @param uniqueBy the columns of the unique index, never {@code null} or empty
     * @param excluded the columns to take from the refused row, never {@code null}
     * @param values the columns to set to a given value, never {@code null}
     * @return the SQL, never {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code
     *     {@code UNSUPPORTED_BY_DRIVER} if the grammar has no such SQL
     */
    protected final String compileUpsert(Builder query, List<? extends Map<String, ?>> rows,
            List<String> uniqueBy, List<String> excluded, Map<String, ?> values) {
        return query.getGrammar().compileUpsert(query, rows, uniqueBy, excluded, values);
    }

    // The values of the rows in the column order the grammar writes them, Expressions left out.
    static List<Object> rowValues(QueryGrammar grammar, List<? extends Map<String, ?>> rows) {
        List<Object> values = new ArrayList<>();
        if (!rows.get(0).isEmpty()) {
            List<String> columns = grammar.insertColumns(rows);
            for (Map<String, ?> row : rows) {
                for (String column : columns) {
                    Clauses.addInsertValue(values, row.get(column));
                }
            }
        }
        return values;
    }

    static List<Object> upsertValues(QueryGrammar grammar, List<? extends Map<String, ?>> rows,
            Map<String, ?> values) {
        List<Object> all = rowValues(grammar, rows);
        for (Object value : values.values()) {
            Clauses.addInsertValue(all, value);
        }
        return all;
    }

    /**
     * What one write changed: the number of rows, their keys and, for an insert that returns one,
     * the new id.
     */
    @Internal
    public static final class Written {

        private final int count;
        private final List<Map<String, Object>> keys;
        private final Object id;

        /**
         * Creates the result of a write.
         *
         * @param count the number of rows changed
         * @param keys the key of every changed row, never {@code null}
         * @throws NullPointerException if {@code keys} is {@code null}
         */
        public Written(int count, List<Map<String, Object>> keys) {
            this(count, keys, null);
        }

        /**
         * Creates the result of an insert that returns the new id.
         *
         * @param count the number of rows changed
         * @param keys the key of every changed row, never {@code null}
         * @param id the new id, {@code null} if the write returns none
         * @throws NullPointerException if {@code keys} is {@code null}
         */
        public Written(int count, List<Map<String, Object>> keys, Object id) {
            this.count = count;
            this.keys = Collections.unmodifiableList(Objects.requireNonNull(keys, "keys"));
            this.id = id;
        }

        /**
         * Returns the number of rows changed.
         *
         * @return the count
         */
        public int count() {
            return count;
        }

        /**
         * Returns the key of every changed row.
         *
         * @return the keys, unmodifiable, never {@code null}
         */
        public List<Map<String, Object>> keys() {
            return keys;
        }

        /**
         * Returns the new id of an insert that returns one.
         *
         * @return the id, or {@code null} if the write returns none
         */
        public Object id() {
            return id;
        }
    }
}
