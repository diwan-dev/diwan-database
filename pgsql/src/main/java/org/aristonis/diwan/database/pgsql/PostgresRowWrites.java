// --- about start ---
// desc: Finds the key columns of a PostgreSQL table in pg_index, for the keys writes return.
// outline: PostgresRowWrites, keyColumns
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.Row;
import org.aristonis.diwan.database.query.Builder;
import org.aristonis.diwan.database.query.ReturningRowWrites;

/**
 * The row writes of PostgreSQL.
 *
 * <p>The key is the primary key, else the unique index with the fewest columns, then the first by
 * name. An index counts only if it is valid, has no condition and no expression, its key columns
 * are all {@code not null}, and its constraint is not deferrable: after
 * {@code set constraints ... deferred} a deferrable one may hold two rows with the same value
 * until the commit, so a key would not name one row.
 */
final class PostgresRowWrites extends ReturningRowWrites {

    // The look-behind and the possessive quantifiers keep a long run of spaces linear.
    static final Pattern ALIAS = Pattern.compile("(?<!\\s)\\s++as\\s++", Pattern.CASE_INSENSITIVE);

    // indnkeyatts leaves out the INCLUDE columns, which take no part in uniqueness.
    private static final String KEY_COLUMNS = "select a.attname as name from ("
            + "select i.indrelid, i.indkey, i.indnkeyatts from pg_index i"
            + " join pg_class ic on ic.oid = i.indexrelid"
            + " where i.indrelid = to_regclass(?)"
            + " and i.indisunique and i.indisvalid and i.indimmediate"
            + " and i.indpred is null and i.indexprs is null"
            + " and not exists (select 1 from unnest(i.indkey) with ordinality as k(num, ord)"
            + " join pg_attribute n on n.attrelid = i.indrelid and n.attnum = k.num"
            + " where k.ord <= i.indnkeyatts and not n.attnotnull)"
            + " order by i.indisprimary desc, i.indnkeyatts, ic.relname limit 1) best"
            + " join lateral unnest(best.indkey) with ordinality as k(num, ord)"
            + " on k.ord <= best.indnkeyatts"
            + " join pg_attribute a on a.attrelid = best.indrelid and a.attnum = k.num"
            + " order by k.ord";

    @Override
    public List<String> keyColumns(Builder query) {
        // The server resolves the name as it does in the write, so it is quoted and prefixed the
        // same way. A text is bound untyped, so it fits to_regclass whether the server declares
        // its parameter as cstring or as text; a cast would fit only one.
        String table = query.getGrammar().wrapTable(ALIAS.split(query.getFrom())[0]);
        List<String> columns = new ArrayList<>();
        Connection connection = query.getConnection();
        for (Row row : connection.select(KEY_COLUMNS, Collections.singletonList(table))) {
            columns.add((String) row.get("name"));
        }
        return columns;
    }
}
