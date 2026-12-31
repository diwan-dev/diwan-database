// --- about start ---
// desc: Runs the writes of a watched SQLite table and reads the keys of the rows each one changed,
//   without returning.
// outline: SQLiteRowWrites, prepare, keyColumns, insert, insertOrIgnore, insertGetId, insertUsing,
//   upsert, update, delete
// --- about end ---
package org.aristonis.diwan.database.sqlite;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.Expression;
import org.aristonis.diwan.database.QueryKind;
import org.aristonis.diwan.database.Row;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.exception.QueryException;
import org.aristonis.diwan.database.exception.internal.QueryErrors;
import org.aristonis.diwan.database.query.Builder;
import org.aristonis.diwan.database.query.QueryGrammar;
import org.aristonis.diwan.database.query.RowWrites;

/**
 * The {@link RowWrites} of SQLite, one method for every version, so none of them needs
 * {@code returning}. An update or delete selects the {@code rowid} and key of its rows first and
 * then writes exactly those rows. An insert or upsert runs row by row and reads each key right
 * after its row, since {@code last_insert_rowid()} only tells the latest one. A statement and the
 * read of its key run with the query events held back, so no listener writes in between.
 *
 * <p>An instance serves one write on one thread: it keeps the table it read for that write.
 */
final class SQLiteRowWrites extends RowWrites {

    private static final String ROWID_LABEL = "r";
    private static final String KEY_LABEL = "k";
    private static final String SOURCE = "\"diwan_source\"";
    private static final String LAST_ID = "last_insert_rowid()";
    // For a write that picked no row: running its own condition again could match one by now.
    private static final String NO_ROW = "1 = 0";
    private static final Pattern WHOLE_NUMBER = Pattern.compile("-?\\d{1,18}");

    private final Function<Builder, String> wheres;
    private final BiFunction<Builder, Map<String, ?>, String> assignments;
    private final Predicate<Builder> isFullSelect;
    private Builder described;
    private SQLiteRowKeys description;

    /**
     * Creates the writes from the parts only the grammar can compile: its where clause, its
     * {@code set} list, and whether it picks the rows of an update or delete with a whole select.
     */
    SQLiteRowWrites(Function<Builder, String> wheres,
            BiFunction<Builder, Map<String, ?>, String> assignments,
            Predicate<Builder> isFullSelect) {
        this.wheres = wheres;
        this.assignments = assignments;
        this.isFullSelect = isFullSelect;
    }

    /**
     * {@inheritDoc}
     *
     * @implNote A delete that matches nothing takes the write lock, so the write waits for another
     *     writer: a transaction that has already read gets no such wait from SQLite. It comes
     *     before the table is read. Any other refusal is left to the key read or the write itself:
     *     a view, a missing table, or a table a mismatched foreign key names, which takes inserts
     *     but no delete.
     */
    @Override
    public void prepare(Builder query) {
        String table = query.getGrammar().wrapTable(SQLiteRowKeys.tableOf(query));
        try {
            query.getConnection().affectingStatement("delete from " + table + " where 0",
                    Collections.emptyList());
        } catch (QueryException refused) {
            if (refused.isConcurrencyFailure()) {
                throw refused;
            }
        }
    }

    /**
     * {@inheritDoc}
     *
     * @throws DiwanDatabaseException with code {@code ROW_KEY_MISSING} if the table is declared
     *     {@code without rowid}: it has a key, but these writes find their rows by {@code rowid}
     */
    @Override
    public List<String> keyColumns(Builder query) {
        SQLiteRowKeys keys = table(query);
        List<String> key = keys.keyColumns();
        if (key.isEmpty() && keys.isWithoutRowid()) {
            throw withoutRowid(query.getFrom());
        }
        return key;
    }

    private static DiwanDatabaseException withoutRowid(String table) {
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.ROW_KEY_MISSING,
                "Table [" + table + "] has a row hook but is declared without rowid, and SQLite"
                        + " reads the changed rows by rowid; skip it with onRowsChangedExcept",
                Collections.<String, Object>singletonMap("table", table));
    }

    private SQLiteRowKeys table(Builder query) {
        if (described != query) {
            description = SQLiteRowKeys.of(query);
            described = query;
        }
        return description;
    }

    @Override
    public Written insert(Builder query, List<? extends Map<String, ?>> rows, List<String> key) {
        QueryGrammar grammar = query.getGrammar();
        Changed changed = new Changed();
        for (Map<String, ?> row : SQLiteComputedRows.of(query, rows)) {
            List<? extends Map<String, ?>> one = Collections.singletonList(row);
            String sql = grammar.compileInsert(query, one).orElseThrow(
                    () -> QueryErrors.insertNotCompiled("An insert of one row always compiles"));
            insertOne(query, QueryKind.INSERT, sql, insertBindings(query, one), key, changed);
        }
        return changed.written();
    }

    @Override
    public Written insertOrIgnore(Builder query, List<? extends Map<String, ?>> rows,
            List<String> key) {
        Changed changed = new Changed();
        for (Map<String, ?> row : SQLiteComputedRows.of(query, rows)) {
            List<? extends Map<String, ?>> one = Collections.singletonList(row);
            String sql = compileInsertOrIgnore(query, one);
            insertOne(query, QueryKind.AFFECTING, sql, insertBindings(query, one), key, changed);
        }
        return changed.written();
    }

    /**
     * {@inheritDoc}
     *
     * @implNote Where the driver's SQLite has no {@code returning}, the id is the new
     *     {@code rowid} whatever {@code sequence} names, and for a skipped row the last
     *     {@code rowid} of the session, both as an unwatched insert returns. With
     *     {@code returning} a skipped row gives {@code null}.
     */
    @Override
    public Written insertGetId(Builder query, Map<String, ?> row, String sequence,
            List<String> key) {
        List<? extends Map<String, ?>> one = Collections.singletonList(row);
        String sql = query.getGrammar().compileInsertGetId(query, row, sequence);
        Connection connection = query.getConnection();
        boolean isReturning = SQLiteProcessor.supportsReturning(
                connection.getDriverInfo().databaseVersion());
        return withoutListeners(query, () -> {
            // The unwatched insert reads the key with returning where SQLite has it.
            QueryKind kind = isReturning ? QueryKind.SELECT_ONE : QueryKind.INSERT;
            if (affect(query, kind, sql, insertBindings(query, one)) == 0) {
                Object stale = isReturning ? null
                        : connection.scalar("select " + LAST_ID).orElse(null);
                return new Written(0, new ArrayList<Map<String, Object>>(), toId(stale));
            }
            String column = isReturning ? table(query).column(sequence).orElse(null) : null;
            List<String> read = new ArrayList<>(key);
            if (column != null) {
                read.add(column);
            }
            Row inserted = onlyRow(lastInserted(query, read));
            Object id = inserted.get(column == null ? ROWID_LABEL : KEY_LABEL + key.size());
            return new Written(1, Collections.singletonList(keyOf(inserted, key)), toId(id));
        });
    }

    /**
     * {@inheritDoc}
     *
     * @implNote The source rows are all read before the first is inserted, under column names of
     *     their own, so two columns of the subquery with one label stay two values.
     */
    @Override
    public Written insertUsing(Builder query, List<String> columns, String sql,
            List<Object> bindings, boolean isIgnoring, List<String> key) {
        boolean hasNoColumns = columns.isEmpty() || columns.equals(Collections.singletonList("*"));
        int width = hasNoColumns ? table(query).insertableColumns().size()
                : columns.size();
        List<String> names = new ArrayList<>(width);
        for (int i = 1; i <= width; i++) {
            names.add("c" + i);
        }
        // A new line, because the subquery may end in a comment.
        List<Row> source = new ArrayList<>();
        String read = "with " + SOURCE + "(" + String.join(", ", names) + ") as (" + sql
                + "\n) select * from " + SOURCE;
        for (Row row : query.getConnection().select(read, bindings)) {
            source.add(row);
        }
        String values = "values (" + String.join(", ", Collections.nCopies(width, "?")) + ")";
        QueryGrammar grammar = query.getGrammar();
        String insert = isIgnoring ? grammar.compileInsertOrIgnoreUsing(query, columns, values)
                : grammar.compileInsertUsing(query, columns, values);
        Changed changed = new Changed();
        for (Row row : source) {
            List<Object> one = new ArrayList<>(width);
            for (String name : names) {
                one.add(row.get(name));
            }
            insertOne(query, QueryKind.AFFECTING, insert, one, key, changed);
        }
        return changed.written();
    }

    /**
     * {@inheritDoc}
     *
     * @implNote The written row is found by its values in {@code uniqueBy}, compared under the
     *     collations of the unique index; with a {@code null} among them it can only be a new row.
     *     A row two rows of the list write counts twice and has one key.
     * @throws DiwanDatabaseException with code
     *     {@code ROW_CHANGE_UNSUPPORTED} before any write if a row lacks a column of
     *     {@code uniqueBy} or gives it as an {@code Expression}, and after a write whose row is
     *     not found by those values
     */
    @Override
    public Written upsert(Builder query, List<? extends Map<String, ?>> rows,
            List<String> uniqueBy, List<String> excluded, Map<String, ?> values,
            List<String> key) {
        List<String> set = new ArrayList<>(excluded);
        set.addAll(values.keySet());
        set.removeAll(uniqueBy);
        SQLiteUpdateChecks.requireRowidUnchanged(query, table(query), set, key);
        List<Map<String, Object>> uniques = new ArrayList<>(rows.size());
        for (Map<String, ?> row : rows) {
            uniques.add(uniqueValues(row, uniqueBy));
        }
        Map<String, String> collations = table(query)
                .collations(new ArrayList<>(uniques.get(0).keySet()));
        List<? extends Map<String, ?>> computed = SQLiteComputedRows.of(query, rows);
        Changed changed = new Changed();
        for (int i = 0; i < computed.size(); i++) {
            List<? extends Map<String, ?>> one = Collections.singletonList(computed.get(i));
            String sql = compileUpsert(query, one, uniqueBy, excluded, values);
            List<Object> bindings = upsertBindings(query, one, values);
            Map<String, Object> unique = uniques.get(i);
            withoutListeners(query, () -> {
                int count = query.getConnection().affectingStatement(sql, bindings);
                if (count > 0) {
                    List<Row> found = unique.containsValue(null) ? lastInserted(query, key)
                            : matching(query, key, unique, collations);
                    changed.add(count, onlyRow(found), key);
                }
                return null;
            });
        }
        return changed.written();
    }

    // The values of one row in the uniqueBy columns, under the column names without a qualifier.
    private static Map<String, Object> uniqueValues(Map<String, ?> row, List<String> uniqueBy) {
        Map<String, Object> unique = new LinkedHashMap<>();
        for (String name : uniqueBy) {
            String column = name.substring(name.lastIndexOf('.') + 1);
            String found = null;
            for (String candidate : row.keySet()) {
                if (candidate.equalsIgnoreCase(column) || candidate.equalsIgnoreCase(name)) {
                    found = candidate;
                }
            }
            if (found == null || row.get(found) instanceof Expression) {
                throw QueryErrors.rowChangeUnsupported(
                        "each upsert row needs a plain value for the unique column " + column);
            }
            unique.put(column, row.get(found));
        }
        return unique;
    }

    private List<Row> matching(Builder query, List<String> key, Map<String, Object> unique,
            Map<String, String> collations) {
        String table = SQLiteRowKeys.referTo(query);
        List<String> conditions = new ArrayList<>(unique.size());
        for (String column : unique.keySet()) {
            String collation = collations.get(column.toLowerCase(Locale.ROOT));
            conditions.add(table + "." + SQLiteRowKeys.quote(column) + " = ?"
                    + (collation == null ? "" : " collate " + SQLiteRowKeys.quote(collation)));
        }
        return rowsWhere(query, key, String.join(" and ", conditions),
                insertBindings(query, Collections.singletonList(unique)));
    }

    // A conflict clause or a trigger can skip any insert, and last_insert_rowid() then still names
    // an older row, so it is read only after a row was counted.
    private void insertOne(Builder query, QueryKind kind, String sql, List<Object> bindings,
            List<String> key, Changed changed) {
        withoutListeners(query, () -> {
            int count = affect(query, kind, sql, bindings);
            if (count > 0) {
                changed.add(count, onlyRow(lastInserted(query, key)), key);
            }
            return null;
        });
    }

    private List<Row> lastInserted(Builder query, List<String> columns) {
        String table = SQLiteRowKeys.referTo(query);
        String condition = table + ".\"rowid\" = " + LAST_ID;
        return rowsWhere(query, columns, condition, Collections.emptyList());
    }

    private static List<Row> rowsWhere(Builder query, List<String> columns, String condition,
            List<Object> bindings) {
        String from = query.getGrammar().wrapTable(SQLiteRowKeys.tableOf(query));
        String table = SQLiteRowKeys.referTo(query);
        String sql = selectList(table, columns) + " from " + from + " as " + table
                + " where " + condition;
        List<Row> rows = new ArrayList<>();
        for (Row row : query.getConnection().select(sql, bindings)) {
            rows.add(row);
        }
        return rows;
    }

    // Every column is qualified: SQLite reads a quoted name it cannot resolve as text.
    private static String selectList(String table, List<String> columns) {
        StringBuilder sql = new StringBuilder("select ").append(table).append(".\"rowid\" as ")
                .append(SQLiteRowKeys.quote(ROWID_LABEL));
        for (int i = 0; i < columns.size(); i++) {
            sql.append(", ").append(table).append('.').append(SQLiteRowKeys.quote(columns.get(i)))
                    .append(" as ").append(SQLiteRowKeys.quote(KEY_LABEL + i));
        }
        return sql.toString();
    }

    private static Row onlyRow(List<Row> rows) {
        if (rows.size() != 1) {
            throw QueryErrors.rowChangeUnsupported("a written row was found " + rows.size()
                    + " times when its key was read");
        }
        return rows.get(0);
    }

    private static Long rowid(Row row) {
        return ((Number) row.get(ROWID_LABEL)).longValue();
    }

    private static Map<String, Object> keyOf(Row row, List<String> key) {
        Map<String, Object> values = new LinkedHashMap<>();
        for (int i = 0; i < key.size(); i++) {
            values.put(key.get(i), row.get(KEY_LABEL + i));
        }
        return values;
    }

    /**
     * {@inheritDoc}
     *
     * @implNote An update that picks no row still runs one that can match none, so it is reported
     *     as an update and a wrong column in its values fails the same way.
     * @throws DiwanDatabaseException with code
     *     {@code ROW_CHANGE_UNSUPPORTED} before any write if the rows need several statements and
     *     a value is a subquery or an {@code Expression} other than an increment or decrement,
     *     since each statement would compute it again, and after a write that did not change
     *     exactly the picked rows, as when a conflict clause or a trigger skips one; with code
     *     {@code ROW_KEY_CHANGED} before any write if the key is the rowid under another name and
     *     {@code values} sets the rowid itself
     */
    @Override
    public Written update(Builder query, Map<String, ?> values, List<String> key) {
        SQLiteUpdateChecks.requireRowidUnchanged(query, table(query), values.keySet(), key);
        Picked picked = pick(query, key);
        QueryGrammar grammar = query.getGrammar();
        if (picked.rowids.size() > grammar.inlineKeyChunkSize()) {
            SQLiteUpdateChecks.requireSameInEveryChunk(grammar, values);
        }
        List<Object> bindings = grammar.prepareBindings(
                grammar.prepareBindingsForUpdate(query.newQuery(), values));
        String update = "update " + grammar.wrapTable(query.getFrom()) + " set "
                + assignments.apply(query, values);
        List<String> conditions = picked.rowids.isEmpty()
                ? Collections.singletonList(NO_ROW) : chunks(query, picked.rowids);
        int count = 0;
        for (String condition : conditions) {
            // A new line, because a raw value at the end of the set list may end in a comment.
            count += query.getConnection().update(update + "\nwhere " + condition, bindings);
        }
        if (count != picked.rowids.size()) {
            throw QueryErrors.rowChangeUnsupported("the update changed " + count + " rows where "
                    + picked.rowids.size() + " were picked");
        }
        return new Written(count, picked.keys);
    }

    /**
     * {@inheritDoc}
     *
     * @implNote A picked row that is still there after the delete, skipped by a trigger, is
     *     counted as the database counts it and has no key in the result. The rows are looked up
     *     only when fewer were deleted than picked: a trigger may put a deleted row back.
     */
    @Override
    public Written delete(Builder query, List<String> key) {
        Picked picked = pick(query, key);
        String from = query.getGrammar().wrapTable(query.getFrom());
        if (picked.rowids.isEmpty()) {
            // Still reported as a delete, and refused where any delete on the table is.
            query.getConnection().delete("delete from " + from + " where " + NO_ROW,
                    Collections.emptyList());
        }
        List<String> chunks = chunks(query, picked.rowids);
        int count = 0;
        for (String chunk : chunks) {
            count += query.getConnection().delete("delete from " + from + " where " + chunk,
                    Collections.emptyList());
        }
        if (count >= picked.rowids.size()) {
            return new Written(count, picked.keys);
        }
        Set<Long> left = new HashSet<>();
        String remaining = "select " + SQLiteRowKeys.referTo(query) + ".\"rowid\" as "
                + SQLiteRowKeys.quote(ROWID_LABEL) + " from " + from + " where ";
        for (String chunk : chunks) {
            for (Row row : query.getConnection().select(remaining + chunk,
                    Collections.emptyList())) {
                left.add(rowid(row));
            }
        }
        List<Map<String, Object>> keys = new ArrayList<>(picked.keys.size());
        for (int i = 0; i < picked.rowids.size(); i++) {
            if (!left.contains(picked.rowids.get(i))) {
                keys.add(picked.keys.get(i));
            }
        }
        return new Written(count, keys);
    }

    // The rows an unwatched write would change: its where clause, or with joins or a limit the same
    // select the grammar puts in "rowid in (...)", which also returns each row once.
    private Picked pick(Builder query, List<String> key) {
        QueryGrammar grammar = query.getGrammar();
        String table = SQLiteRowKeys.referTo(query);
        String condition;
        if (isFullSelect.test(query)) {
            Builder rowids = query.clone().select(Expression.raw(table + ".\"rowid\""));
            condition = "where " + table + ".\"rowid\" in (" + grammar.compileSelect(rowids) + ")";
        } else {
            condition = wheres.apply(query);
        }
        String sql = selectList(table, key) + " from " + grammar.wrapTable(query.getFrom()) + " "
                + condition;
        List<Object> bindings = grammar.prepareBindings(grammar.prepareBindingsForDelete(query));
        Picked picked = new Picked();
        for (Row row : query.getConnection().select(sql, bindings)) {
            picked.rowids.add(rowid(row));
            picked.keys.add(keyOf(row, key));
        }
        return picked;
    }

    private static List<String> chunks(Builder query, List<Long> rowids) {
        int size = query.getGrammar().inlineKeyChunkSize();
        String column = SQLiteRowKeys.referTo(query) + ".\"rowid\"";
        List<String> chunks = new ArrayList<>();
        for (int start = 0; start < rowids.size(); start += size) {
            StringBuilder chunk = new StringBuilder(column).append(" in (");
            for (int i = start; i < Math.min(start + size, rowids.size()); i++) {
                chunk.append(i == start ? "" : ",").append(rowids.get(i).longValue());
            }
            chunks.add(chunk.append(')').toString());
        }
        return chunks;
    }

    // As Processor normalizes a returned key, which only a processor itself can call.
    private static Object toId(Object raw) {
        if (raw instanceof Integer || raw instanceof Long || raw instanceof Short
                || raw instanceof Byte) {
            return ((Number) raw).longValue();
        }
        if (raw instanceof String && WHOLE_NUMBER.matcher((String) raw).matches()) {
            return Long.valueOf((String) raw);
        }
        return raw;
    }

    /** The rows an update or delete is about to change. */
    private static final class Picked {

        private final List<Long> rowids = new ArrayList<>();
        private final List<Map<String, Object>> keys = new ArrayList<>();
    }

    /** The count of a row by row write, and one key for each row it wrote. */
    private static final class Changed {

        private int count;
        private final List<Map<String, Object>> keys = new ArrayList<>();
        private final Set<Long> rowids = new HashSet<>();

        private void add(int rows, Row written, List<String> key) {
            count += rows;
            if (rowids.add(rowid(written))) {
                keys.add(keyOf(written, key));
            }
        }

        private Written written() {
            return new Written(count, keys);
        }
    }
}
