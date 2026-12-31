// --- about start ---
// desc: Reads from a SQLite schema which columns identify a row of the table a query writes.
// outline: of, keyColumns, isRowidAlias, collations, insertableColumns, column, referTo,
//   tableOf, quote, isWithoutRowid, ALIAS
// --- about end ---
package org.aristonis.diwan.database.sqlite;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.Row;
import org.aristonis.diwan.database.query.Builder;

/**
 * The schema of one table, read for one write and dropped with it, so a migration is seen by the
 * next write. The table is resolved as SQLite resolves the name in a statement: a named
 * schema, else the temporary one, then {@code main}, then the attached ones.
 */
final class SQLiteRowKeys {

    // The look-behind and the possessive quantifiers keep a long run of spaces linear.
    static final Pattern ALIAS = Pattern.compile("(?<!\\s)\\s++as\\s++", Pattern.CASE_INSENSITIVE);
    private static final int[] TABLE_XINFO_SINCE = {3, 26, 0};
    private static final String ROWID = "rowid";
    private static final String PRIMARY_KEY_ORIGIN = "pk";
    // The column id pragma_index_xinfo gives the rowid; an expression has a lower one.
    private static final long ROWID_COLUMN_ID = -1;
    private static final long ORDINARY_COLUMN = 0;

    private final Connection connection;
    private final String schema;
    private final String table;
    private final List<Row> columns;
    private List<Row> indexes;

    private SQLiteRowKeys(Connection connection, String schema, String table) {
        this.connection = connection;
        this.schema = schema;
        this.table = table;
        this.columns = schema == null ? Collections.<Row>emptyList() : readColumns();
    }

    /** Reads the table of the query; a view and a missing table have no columns. */
    static SQLiteRowKeys of(Builder query) {
        Connection connection = query.getConnection();
        String name = ALIAS.split(query.getFrom())[0];
        int dot = name.lastIndexOf('.');
        String table = query.getGrammar().getTablePrefix() + name.substring(dot + 1);
        String schema = schemaOfTable(connection, dot < 0 ? null : name.substring(0, dot), table);
        return new SQLiteRowKeys(connection, schema, table);
    }

    // Null when the name is not a table in any schema it can resolve to.
    private static String schemaOfTable(Connection connection, String named, String table) {
        List<String> schemas = new ArrayList<>();
        if (named == null) {
            for (Row row : connection.select(
                    "select name from pragma_database_list order by name <> 'temp', seq")) {
                schemas.add(row.get("name").toString());
            }
        } else {
            schemas.add(named);
        }
        for (String schema : schemas) {
            Optional<Object> type = connection.scalar("select m.type from " + quote(schema)
                    + ".sqlite_master as m where m.type in ('table', 'view') and m.name = ?"
                    + " collate nocase", table);
            if (type.isPresent()) {
                return "table".equals(type.get().toString()) ? schema : null;
            }
        }
        return null;
    }

    // table_info leaves generated columns out, which SQLite has from 3.31.
    private List<Row> readColumns() {
        boolean hasXinfo = SQLiteVersion.atLeast(connection.getDriverInfo().databaseVersion(),
                TABLE_XINFO_SINCE[0], TABLE_XINFO_SINCE[1], TABLE_XINFO_SINCE[2]);
        String sql = hasXinfo
                ? "select name, \"notnull\", pk, hidden from pragma_table_xinfo(?, ?) order by cid"
                : "select name, \"notnull\", pk, 0 as hidden from pragma_table_info(?, ?)"
                        + " order by cid";
        List<Row> rows = new ArrayList<>();
        for (Row row : connection.select(sql, table, schema)) {
            rows.add(row);
        }
        return rows;
    }

    /**
     * Returns the primary key when no column of it can be null. A table with no primary key has
     * the columns of its smallest usable unique index instead, the first by name among equals.
     * Empty when the primary key can be null or there is neither, and for a table without a rowid
     * or with a column named {@code rowid}, whose rows the writes could not address.
     */
    List<String> keyColumns() {
        if (columns.isEmpty() || column(ROWID).isPresent()) {
            return Collections.emptyList();
        }
        Optional<Row> primaryIndex = primaryKeyIndex();
        if (primaryIndex.isPresent() && !holdsRowid(primaryIndex.get())) {
            return Collections.emptyList();
        }
        List<String> primary = primaryColumns();
        if (primary.isEmpty()) {
            return smallestUniqueIndex(indexes());
        }
        // A unique index never stands in for a declared primary key that can be null.
        return isRowidAlias(primary.get(0)) || isNotNull(primary) ? primary
                : Collections.<String>emptyList();
    }

    /** Returns whether the table is declared {@code without rowid}. */
    boolean isWithoutRowid() {
        return !columns.isEmpty()
                && primaryKeyIndex().filter(index -> !holdsRowid(index)).isPresent();
    }

    /**
     * Returns whether this column is the rowid under another name, so never null: the only
     * primary key column, without an index of its own.
     */
    boolean isRowidAlias(String name) {
        List<String> primary = primaryColumns();
        return primary.size() == 1 && primary.get(0).equalsIgnoreCase(name)
                && !primaryKeyIndex().isPresent();
    }

    private Optional<Row> primaryKeyIndex() {
        for (Row index : indexes()) {
            if (PRIMARY_KEY_ORIGIN.equals(index.get("origin"))) {
                return Optional.of(index);
            }
        }
        return Optional.empty();
    }

    // Sorted by place in the key, which can differ from the column order.
    private List<String> primaryColumns() {
        List<Row> primary = new ArrayList<>();
        for (Row column : columns) {
            if (SQLiteTableState.number(column.get("pk")) > 0) {
                primary.add(column);
            }
        }
        primary.sort(Comparator.comparingLong(
                column -> SQLiteTableState.number(column.get("pk"))));
        return names(primary);
    }

    private List<String> smallestUniqueIndex(List<Row> indexes) {
        String bestName = null;
        List<String> best = Collections.emptyList();
        for (Row index : indexes) {
            if (!isPlainUnique(index)) {
                continue;
            }
            List<String> found = new ArrayList<>(indexColumns(index).keySet());
            String name = index.get("name").toString();
            boolean isBetter = bestName == null || found.size() < best.size()
                    || (found.size() == best.size() && name.compareTo(bestName) < 0);
            if (!found.isEmpty() && isNotNull(found) && isBetter) {
                bestName = name;
                best = found;
            }
        }
        return best;
    }

    /**
     * Returns the collation of each column of the unique index that covers exactly the named
     * columns, by lower case column name; empty when no index does, as for the rowid.
     */
    Map<String, String> collations(List<String> names) {
        List<String> wanted = lowerCase(names);
        Collections.sort(wanted);
        // SQLite resolves a conflict target against the indexes in this order.
        for (Row index : indexes()) {
            if (!isPlainUnique(index)) {
                continue;
            }
            Map<String, String> found = new LinkedHashMap<>();
            for (Map.Entry<String, String> column : indexColumns(index).entrySet()) {
                found.put(column.getKey().toLowerCase(Locale.ROOT), column.getValue());
            }
            List<String> sorted = new ArrayList<>(found.keySet());
            Collections.sort(sorted);
            if (sorted.equals(wanted)) {
                return found;
            }
        }
        return Collections.emptyMap();
    }

    /** Returns the columns an insert without a column list fills, in table order. */
    List<String> insertableColumns() {
        List<String> names = new ArrayList<>();
        for (Row column : columns) {
            if (SQLiteTableState.number(column.get("hidden")) == ORDINARY_COLUMN) {
                names.add(column.get("name").toString());
            }
        }
        return names;
    }

    /** Returns the column of this name, ignoring case, as the table spells it. */
    Optional<String> column(String name) {
        for (Row column : columns) {
            String found = column.get("name").toString();
            if (found.equalsIgnoreCase(name)) {
                return Optional.of(found);
            }
        }
        return Optional.empty();
    }

    private List<Row> indexes() {
        if (indexes == null) {
            List<Row> read = new ArrayList<>();
            for (Row row : connection.select("select name, \"unique\", origin, partial"
                    + " from pragma_index_list(?, ?) order by seq", table, schema)) {
                read.add(row);
            }
            indexes = read;
        }
        return indexes;
    }

    private static boolean isPlainUnique(Row index) {
        return SQLiteTableState.number(index.get("unique")) == 1
                && SQLiteTableState.number(index.get("partial")) == 0;
    }

    // Every index of a rowid table stores the rowid; the primary key of one without does not.
    private boolean holdsRowid(Row index) {
        String sql = "select 1 from pragma_index_xinfo(?, ?) where cid = " + ROWID_COLUMN_ID;
        return connection.scalar(sql, index.get("name"), schema).isPresent();
    }

    // Column names with their collations, in index order; empty for an index on an expression.
    private Map<String, String> indexColumns(Row index) {
        Map<String, String> found = new LinkedHashMap<>();
        for (Row part : connection.select("select cid, name, coll from pragma_index_xinfo(?, ?)"
                + " where \"key\" = 1 order by seqno", index.get("name"), schema)) {
            if (SQLiteTableState.number(part.get("cid")) < 0) {
                return Collections.emptyMap();
            }
            found.put(part.get("name").toString(), part.get("coll").toString());
        }
        return found;
    }

    private boolean isNotNull(List<String> names) {
        for (Row column : columns) {
            if (names.contains(column.get("name").toString())
                    && SQLiteTableState.number(column.get("notnull")) == 0) {
                return false;
            }
        }
        // A generated column that table_info left out is in none of the rows.
        return lowerCase(names(columns)).containsAll(lowerCase(names));
    }

    private static List<String> names(List<Row> rows) {
        List<String> names = new ArrayList<>(rows.size());
        for (Row row : rows) {
            names.add(row.get("name").toString());
        }
        return names;
    }

    private static List<String> lowerCase(List<String> names) {
        List<String> lower = new ArrayList<>(names.size());
        for (String name : names) {
            lower.add(name.toLowerCase(Locale.ROOT));
        }
        return lower;
    }

    /**
     * Returns the quoted name that qualifies a column of the query's table: its alias, else its
     * name without the schema, both with the table prefix.
     */
    static String referTo(Builder query) {
        String[] parts = ALIAS.split(query.getFrom());
        String name = parts.length > 1 ? parts[1]
                : parts[0].substring(parts[0].lastIndexOf('.') + 1);
        return quote(query.getGrammar().getTablePrefix() + name);
    }

    /** Returns the table of the query without its alias. */
    static String tableOf(Builder query) {
        return ALIAS.split(query.getFrom())[0];
    }

    /** Quotes one name whole, so a dot in it is not read as a qualifier. */
    static String quote(String name) {
        return "\"" + name.replace("\"", "\"\"") + "\"";
    }
}
