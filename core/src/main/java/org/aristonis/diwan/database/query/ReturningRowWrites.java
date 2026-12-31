// --- about start ---
// desc: Reports changed rows for databases whose write statements can return columns.
// outline: ReturningRowWrites, insert, insertOrIgnore, insertGetId, insertUsing, upsert, update,
//   delete
// --- about end ---
package org.aristonis.diwan.database.query;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.QueryKind;
import org.aristonis.diwan.database.Row;
import org.aristonis.diwan.database.exception.internal.QueryErrors;
import org.aristonis.diwan.database.internal.WriteStatements;

/**
 * The {@link RowWrites} of a database with {@code returning}: each write runs the grammar's compiled
 * statement with {@code returning} and the key columns added, as a read on the query's connection
 * reported under the kind of the unwatched write, and the returned rows give both the keys and the
 * count. A subclass supplies {@link #keyColumns(Builder)}.
 */
@Internal
public abstract class ReturningRowWrites extends RowWrites {

    /** Creates the writes. */
    protected ReturningRowWrites() {
    }

    @Override
    public Written insert(Builder query, List<? extends Map<String, ?>> rows, List<String> key) {
        return run(query, QueryKind.INSERT, insertSql(query, rows), insertBindings(query, rows),
                key);
    }

    @Override
    public Written insertOrIgnore(Builder query, List<? extends Map<String, ?>> rows, List<String> key) {
        return run(query, QueryKind.AFFECTING, compileInsertOrIgnore(query, rows),
                insertBindings(query, rows), key);
    }

    /**
     * {@inheritDoc}
     *
     * @implNote One statement returns the key columns and the {@code sequence} column.
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code
     *     {@code ROW_CHANGE_UNSUPPORTED} if no row or no such column comes back
     */
    @Override
    public Written insertGetId(Builder query, Map<String, ?> row, String sequence, List<String> key) {
        Objects.requireNonNull(sequence, "sequence");
        List<? extends Map<String, ?>> rows = Collections.singletonList(Objects.requireNonNull(row, "row"));
        List<String> returned = new ArrayList<>(key);
        if (!returned.contains(sequence)) {
            returned.add(sequence);
        }
        List<Row> result = returning(query, QueryKind.SELECT_ONE, insertSql(query, rows),
                insertBindings(query, rows), returned);
        if (result.isEmpty()) {
            throw QueryErrors.rowChangeUnsupported("the insert returned no row");
        }
        Object id = query.getProcessor().toId(value(result.get(0), sequence));
        return new Written(result.size(), keys(result, key), id);
    }

    @Override
    public Written insertUsing(Builder query, List<String> columns, String sql, List<Object> bindings,
            boolean isIgnoring, List<String> key) {
        QueryGrammar grammar = query.getGrammar();
        String insert = isIgnoring ? grammar.compileInsertOrIgnoreUsing(query, columns, sql)
                : grammar.compileInsertUsing(query, columns, sql);
        return run(query, QueryKind.AFFECTING, insert, bindings, key);
    }

    @Override
    public Written upsert(Builder query, List<? extends Map<String, ?>> rows, List<String> uniqueBy,
            List<String> excluded, Map<String, ?> values, List<String> key) {
        return run(query, QueryKind.AFFECTING,
                compileUpsert(query, rows, uniqueBy, excluded, values),
                upsertBindings(query, rows, values), key);
    }

    @Override
    public Written update(Builder query, Map<String, ?> values, List<String> key) {
        QueryGrammar grammar = query.getGrammar();
        return run(query, QueryKind.UPDATE, grammar.compileUpdate(query, values),
                grammar.prepareBindings(grammar.prepareBindingsForUpdate(query, values)), key);
    }

    @Override
    public Written delete(Builder query, List<String> key) {
        QueryGrammar grammar = query.getGrammar();
        return run(query, QueryKind.DELETE, grammar.compileDelete(query),
                grammar.prepareBindings(grammar.prepareBindingsForDelete(query)), key);
    }

    private static String insertSql(Builder query, List<? extends Map<String, ?>> rows) {
        Optional<String> sql = query.getGrammar().compileInsert(query, rows);
        return sql.orElseThrow(() -> QueryErrors.insertNotCompiled("An insert of rows always compiles"));
    }

    private Written run(Builder query, QueryKind kind, String sql, List<Object> bindings,
            List<String> key) {
        List<Row> result = returning(query, kind, sql, bindings, key);
        return new Written(result.size(), keys(result, key));
    }

    private static List<Row> returning(Builder query, QueryKind kind, String sql,
            List<Object> bindings, List<String> columns) {
        // A new line, because a raw condition at the end of the statement may end in a comment.
        String returning = sql + "\nreturning " + query.getGrammar().columnize(columns);
        List<Row> rows = new ArrayList<>();
        for (Row row : WriteStatements.read(query.getConnection(), kind, returning, bindings)) {
            rows.add(row);
        }
        return rows;
    }

    private static List<Map<String, Object>> keys(List<Row> rows, List<String> key) {
        List<Map<String, Object>> keys = new ArrayList<>(rows.size());
        for (Row row : rows) {
            Map<String, Object> values = new LinkedHashMap<>();
            for (String column : key) {
                values.put(column, value(row, column));
            }
            keys.add(values);
        }
        return keys;
    }

    private static Object value(Row row, String column) {
        if (!row.has(column)) {
            throw QueryErrors.rowChangeUnsupported("the database returned no column " + column);
        }
        return row.get(column);
    }
}
