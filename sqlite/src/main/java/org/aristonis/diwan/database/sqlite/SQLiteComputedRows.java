// --- about start ---
// desc: Computes the raw values of a list of rows in one statement, ahead of writing row by row.
// outline: of
// --- about end ---
package org.aristonis.diwan.database.sqlite;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.aristonis.diwan.database.Expression;
import org.aristonis.diwan.database.Row;
import org.aristonis.diwan.database.exception.internal.QueryErrors;
import org.aristonis.diwan.database.query.Builder;
import org.aristonis.diwan.database.query.QueryGrammar;

/**
 * A list insert that runs row by row would compute each {@code Expression} after the rows before
 * it are written, so a subquery of the target table would see them. This computes them all first,
 * as the single statement of the list does.
 */
final class SQLiteComputedRows {

    private static final String SOURCE = "\"diwan_values\"";
    private static final String POSITION = "p";
    private static final String COLUMN = "c";

    private SQLiteComputedRows() {
    }

    /**
     * Returns the rows with each {@code Expression} replaced by what it computes; every other
     * value stays the object it was. A list of one row, or without an {@code Expression}, comes
     * back as it is.
     */
    static List<? extends Map<String, ?>> of(Builder query,
            List<? extends Map<String, ?>> rows) {
        if (rows.size() < 2) {
            return rows;
        }
        List<String> computed = new ArrayList<>();
        for (String column : query.getGrammar().insertColumns(rows)) {
            if (rows.stream().anyMatch(row -> row.get(column) instanceof Expression)) {
                computed.add(column);
            }
        }
        if (computed.isEmpty()) {
            return rows;
        }
        List<Row> results = select(query, rows, computed);
        List<Map<String, Object>> replaced = new ArrayList<>(rows.size());
        for (int i = 0; i < rows.size(); i++) {
            Map<String, Object> row = new LinkedHashMap<>(rows.get(i));
            for (int c = 0; c < computed.size(); c++) {
                if (row.get(computed.get(c)) instanceof Expression) {
                    row.put(computed.get(c), results.get(i).get(COLUMN + c));
                }
            }
            replaced.add(row);
        }
        return replaced;
    }

    // One tuple for each row: its position, then its raw SQL, and null where it has a plain value.
    private static List<Row> select(Builder query, List<? extends Map<String, ?>> rows,
            List<String> columns) {
        QueryGrammar grammar = query.getGrammar();
        List<String> names = new ArrayList<>(columns.size() + 1);
        names.add(POSITION);
        for (int c = 0; c < columns.size(); c++) {
            names.add(COLUMN + c);
        }
        List<String> tuples = new ArrayList<>(rows.size());
        for (int i = 0; i < rows.size(); i++) {
            StringBuilder tuple = new StringBuilder("(").append(i);
            for (String column : columns) {
                Object value = rows.get(i).get(column);
                tuple.append(", ")
                        .append(value instanceof Expression ? grammar.parameter(value) : "null");
            }
            tuples.add(tuple.append(')').toString());
        }
        String sql = "with " + SOURCE + "(" + String.join(", ", names) + ") as (values "
                + String.join(", ", tuples) + ") select * from " + SOURCE + " order by "
                + POSITION;
        List<Row> results = new ArrayList<>(rows.size());
        for (Row row : query.getConnection().select(sql)) {
            results.add(row);
        }
        if (results.size() != rows.size()) {
            throw QueryErrors.rowChangeUnsupported("the values of the rows gave " + results.size()
                    + " results for " + rows.size() + " rows");
        }
        return results;
    }
}
