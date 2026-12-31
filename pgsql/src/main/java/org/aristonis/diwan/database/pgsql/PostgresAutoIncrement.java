// --- about start ---
// desc: Refuses change() on a column that numbers its own rows, as the live table has it.
// outline: PostgresAutoIncrement, refuse
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import java.util.Arrays;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.schema.DatabaseVersion;

/**
 * Finds identity columns and columns that own their sequence, whose numbering a change would cut
 * off by dropping the default.
 *
 * <p>A default from a sequence the column does not own, such as one shared by several tables, is
 * an ordinary default and stays changeable.
 */
final class PostgresAutoIncrement {

    private static final int IDENTITY_SINCE = 10;

    // Ownership is the dependency of a sequence on the column: 'a' for serial and owned by,
    // 'i' for identity. A default that only calls nextval records no such dependency.
    private static final String OWNS_SEQUENCE = "exists (select 1 from pg_depend d"
            + " join pg_class s on s.oid = d.objid and s.relkind = 'S'"
            + " where d.classid = 'pg_class'::regclass and d.refclassid = 'pg_class'::regclass"
            + " and d.refobjid = a.attrelid and d.refobjsubid = a.attnum"
            + " and d.deptype in ('a', 'i'))";

    private PostgresAutoIncrement() {
    }

    /**
     * Refuses the change of an identity column or of a column that owns a sequence. A table or
     * column that does not exist passes, so the statement itself reports it.
     *
     * @param connection the connection to read the catalog with, never {@code null}
     * @param wrappedTable the prefixed table name as the statement writes it, never {@code null}
     * @param table the prefixed table name, never {@code null}
     * @param column the column name, never {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code
     *     {@code AUTO_INCREMENT_COLUMN_LOCKED} if the column numbers its own rows
     */
    static void refuse(Connection connection, String wrappedTable, String table, String column) {
        String identity = DatabaseVersion.atLeast(PostgresVersion.of(connection), IDENTITY_SINCE)
                ? "a.attidentity <> '' or " : "";
        // to_regclass resolves the name as the alter table does, through the search path.
        String sql = "select 1 from pg_attribute a"
                + " where a.attrelid = to_regclass(?) and a.attname = ?"
                + " and not a.attisdropped and (" + identity + OWNS_SEQUENCE + ")";
        if (!connection.select(sql, Arrays.asList(wrappedTable, column)).isEmpty()) {
            String example = "alter table " + wrappedTable + " alter column \""
                    + column.replace("\"", "\"\"") + "\" type bigint";
            String message = "Column " + column + " of table " + table + " is auto-increment and"
                    + " cannot be changed, since change() would drop its numbering; to change its"
                    + " type, run the SQL yourself with statement(), for example " + example;
            throw PostgresErrors.autoIncrementColumnLocked(message, table, column);
        }
    }
}
