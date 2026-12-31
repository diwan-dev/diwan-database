// --- about start ---
// desc: Builds the query-builder errors and the grammar states that should never be reached.
// outline: invalidColumnList, invalidWhereOperator, invalidDatePart, invalidChunkSize,
//   orderByRequired, invalidCursorToken, rowKeyMissing, rowKeyChanged, rowChangeUnsupported,
//   unsupportedWriteClause
// --- about end ---
package org.aristonis.diwan.database.exception.internal;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;

/**
 * Builds the query-builder errors: bad column lists, where clauses, cursors, pagination, inserts and
 * upserts, row hooks, and the grammar states that should never be reached.
 *
 * <p>Each method returns the error so the caller writes {@code throw QueryErrors.x(...)}. Methods
 * with a cause parameter keep the failure that led to the error.
 */
@Internal
public final class QueryErrors {

    private QueryErrors() {
    }

    private static DiwanDatabaseException build(
            DiwanDatabaseErrorCode code, String message, Map<String, Object> context, Throwable cause) {
        return cause == null
                ? DiwanDatabaseException.of(code, message, context)
                : DiwanDatabaseException.of(code, message, context, cause);
    }

    private static Map<String, Object> none() {
        return Collections.<String, Object>emptyMap();
    }

    /**
     * Builds the error for a column list that is empty, has a blank or null name, or repeats a name.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidColumnList(String message) {
        return build(DiwanDatabaseErrorCode.INVALID_COLUMN_LIST, message, none(), null);
    }

    /**
     * Builds the error for a negative decimal scale.
     *
     * @param message the description of the problem
     * @param scale the scale that was given
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidDecimalScale(String message, int scale) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("scale", scale);
        return build(DiwanDatabaseErrorCode.INVALID_DECIMAL_SCALE, message, context, null);
    }

    /**
     * Builds the error for an operator that is not valid for the value, row-value or existence form.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidWhereOperator(String message) {
        return build(DiwanDatabaseErrorCode.INVALID_WHERE_OPERATOR, message, none(), null);
    }

    /**
     * Builds the error for a list or subquery given where one value is needed.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException whereValueNotScalar(String message) {
        return build(DiwanDatabaseErrorCode.WHERE_VALUE_NOT_SCALAR, message, none(), null);
    }

    /**
     * Builds the error for a day or month value that is not a whole number.
     *
     * @param message the description of the problem
     * @param cause the failure that led to this one
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidDatePart(String message, Throwable cause) {
        return build(DiwanDatabaseErrorCode.INVALID_DATE_PART, message, none(), cause);
    }

    /**
     * Builds the error for a between clause that did not get exactly two values.
     *
     * @param message the description of the problem
     * @param count the number of values that were given
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidBetweenValues(String message, int count) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("count", count);
        return build(DiwanDatabaseErrorCode.INVALID_BETWEEN_VALUES, message, context, null);
    }

    /**
     * Builds the error for a chunk size below 1.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidChunkSize(String message) {
        return build(DiwanDatabaseErrorCode.INVALID_CHUNK_SIZE, message, none(), null);
    }

    /**
     * Builds the error for an operation that needs an order by.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException orderByRequired(String message) {
        return build(DiwanDatabaseErrorCode.ORDER_BY_REQUIRED, message, none(), null);
    }

    /**
     * Builds the error for a key column that is missing in a chunk or keyset page result.
     *
     * @param message the description of the problem
     * @param column the key column name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException keyColumnMissing(String message, String column) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("column", column);
        return build(DiwanDatabaseErrorCode.KEY_COLUMN_MISSING, message, context, null);
    }

    /**
     * Builds the error for a cursor value of a type the cursor cannot hold.
     *
     * @param message the description of the problem
     * @param type the class name of the value
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException unsupportedCursorValue(String message, String type) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("type", type);
        return build(DiwanDatabaseErrorCode.UNSUPPORTED_CURSOR_VALUE, message, context, null);
    }

    /**
     * Builds the error for a cursor token text that cannot be decoded.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidCursorToken(String message) {
        return build(DiwanDatabaseErrorCode.INVALID_CURSOR_TOKEN, message, none(), null);
    }

    /**
     * Builds the error for a cursor token text that cannot be decoded.
     *
     * @param message the description of the problem
     * @param cause the failure that led to this one
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidCursorToken(String message, Throwable cause) {
        return build(DiwanDatabaseErrorCode.INVALID_CURSOR_TOKEN, message, none(), cause);
    }

    /**
     * Builds the error for a runtime that lacks UTF-8.
     *
     * @param message the description of the problem
     * @param cause the failure that led to this one
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException utf8Unavailable(String message, Throwable cause) {
        return build(DiwanDatabaseErrorCode.UTF8_UNAVAILABLE, message, none(), cause);
    }

    /**
     * Builds the error for a union or union part that carries a row lock.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException rowLockInUnion(String message) {
        return build(DiwanDatabaseErrorCode.ROW_LOCK_IN_UNION, message, none(), null);
    }

    /**
     * Builds the error for a where-group index outside the where list.
     *
     * @param message the description of the problem
     * @param count the number of where clauses
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidWhereGroupIndex(String message, int count) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("count", count);
        return build(DiwanDatabaseErrorCode.INVALID_WHERE_GROUP_INDEX, message, context, null);
    }

    /**
     * Builds the error for a write started on a query with no table name.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException writeTableRequired(String message) {
        return build(DiwanDatabaseErrorCode.WRITE_TABLE_REQUIRED, message, none(), null);
    }

    /**
     * Builds the error for a column that is neither a String nor an Expression.
     *
     * @param message the description of the problem
     * @param type the class name of the value
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException unsupportedColumnType(String message, String type) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("type", type);
        return build(DiwanDatabaseErrorCode.UNSUPPORTED_COLUMN_TYPE, message, context, null);
    }

    /**
     * Builds the error for cursor pagination without an order by a column.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException cursorOrderRequired(String message) {
        return build(DiwanDatabaseErrorCode.CURSOR_ORDER_REQUIRED, message, none(), null);
    }

    /**
     * Builds the error for a cursor made for other order columns.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException cursorOrderMismatch(String message) {
        return build(DiwanDatabaseErrorCode.CURSOR_ORDER_MISMATCH, message, none(), null);
    }

    /**
     * Builds the error for a cursor built with no parameter.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException emptyCursor(String message) {
        return build(DiwanDatabaseErrorCode.EMPTY_CURSOR, message, none(), null);
    }

    /**
     * Builds the error for a cursor that has no parameter of the asked name.
     *
     * @param message the description of the problem
     * @param parameter the parameter name that was asked for
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException cursorParameterNotFound(String message, String parameter) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("parameter", parameter);
        return build(DiwanDatabaseErrorCode.CURSOR_PARAMETER_NOT_FOUND, message, context, null);
    }

    /**
     * Builds the error for a grammar and a connection that use different table prefixes.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException tablePrefixMismatch(String message) {
        return build(DiwanDatabaseErrorCode.TABLE_PREFIX_MISMATCH, message, none(), null);
    }

    /**
     * Builds the error for a table name that is null or blank.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidTableName(String message) {
        return build(DiwanDatabaseErrorCode.INVALID_TABLE_NAME, message, none(), null);
    }

    /**
     * Builds the error for a connection whose database differs from the one the grammar writes SQL for.
     *
     * @param message the description of the problem
     * @param expected the database the grammar writes SQL for
     * @param actual the database of the connection
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException driverMismatch(String message, String expected, String actual) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("expected", expected);
        context.put("actual", actual);
        return build(DiwanDatabaseErrorCode.DRIVER_MISMATCH, message, context, null);
    }

    /**
     * Builds the error for a grammar that compiled no aggregate for an aggregate query.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException aggregateNotCompiled(String message) {
        return build(DiwanDatabaseErrorCode.AGGREGATE_NOT_COMPILED, message, none(), null);
    }

    /**
     * Builds the error for a one-row insert that did not compile.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException insertNotCompiled(String message) {
        return build(DiwanDatabaseErrorCode.INSERT_NOT_COMPILED, message, none(), null);
    }

    /**
     * Builds the error for a having, order or where type the grammar has no case for.
     *
     * @param message the description of the problem
     * @param type the class name of the clause
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException unknownClauseType(String message, String type) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("type", type);
        return build(DiwanDatabaseErrorCode.UNKNOWN_CLAUSE_TYPE, message, context, null);
    }

    /**
     * Builds the error for insert rows that are inconsistent.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidInsertRows(String message) {
        return build(DiwanDatabaseErrorCode.INVALID_INSERT_ROWS, message, none(), null);
    }

    /**
     * Builds the error for an update with no column.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException emptyUpdate(String message) {
        return build(DiwanDatabaseErrorCode.EMPTY_UPDATE, message, none(), null);
    }

    /**
     * Builds the error for text with a NUL that cannot be written as a SQL literal.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException nulInString(String message) {
        return build(DiwanDatabaseErrorCode.NUL_IN_STRING, message, none(), null);
    }

    /**
     * Builds the error for a raw expression or raw subquery with no SQL.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException emptyRawSql(String message) {
        return build(DiwanDatabaseErrorCode.EMPTY_RAW_SQL, message, none(), null);
    }

    /**
     * Builds the error for a page or rows-per-page value below 1.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidPage(String message) {
        return build(DiwanDatabaseErrorCode.INVALID_PAGE, message, none(), null);
    }

    /**
     * Builds the error for an order direction that is not asc or desc.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidOrderDirection(String message) {
        return build(DiwanDatabaseErrorCode.INVALID_ORDER_DIRECTION, message, none(), null);
    }

    /**
     * Builds the error for an alias that is not of the form "name as alias".
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidAlias(String message) {
        return build(DiwanDatabaseErrorCode.INVALID_ALIAS, message, none(), null);
    }

    /**
     * Builds the error for an increment amount that is not a finite standard number.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidIncrementAmount(String message) {
        return build(DiwanDatabaseErrorCode.INVALID_INCREMENT_AMOUNT, message, none(), null);
    }

    /**
     * Builds the error for a where value that must be an integer and is not.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException notAnInteger(String message) {
        return build(DiwanDatabaseErrorCode.NOT_AN_INTEGER, message, none(), null);
    }

    /**
     * Builds the error for row-value columns and values that differ in count.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException rowValueCountMismatch(String message) {
        return build(DiwanDatabaseErrorCode.ROW_VALUE_COUNT_MISMATCH, message, none(), null);
    }

    /**
     * Builds the error for an upsert with no unique column or a row with no column.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidUpsert(String message) {
        return build(DiwanDatabaseErrorCode.INVALID_UPSERT, message, none(), null);
    }

    /**
     * Builds the error for a search value that is null.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException searchValueRequired(String message) {
        return build(DiwanDatabaseErrorCode.SEARCH_VALUE_REQUIRED, message, none(), null);
    }

    /**
     * Builds the error for a watched table with no key: no primary key and no usable unique index
     * was found, which is also so when the name is a view or a table that does not exist.
     *
     * @param table the table that was written
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException rowKeyMissing(String table) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("table", table);
        return build(DiwanDatabaseErrorCode.ROW_KEY_MISSING,
                "Table [" + table + "] has a row hook but no primary key and no usable unique index"
                        + " was found; check that the table exists and is not a view, add a key, or"
                        + " skip it with onRowsChangedExcept",
                context, null);
    }

    /**
     * Builds the error for a write that sets a key column of a watched table.
     *
     * @param table the table that was written
     * @param column the key column the write sets
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException rowKeyChanged(String table, String column) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("table", table);
        context.put("column", column);
        return build(DiwanDatabaseErrorCode.ROW_KEY_CHANGED,
                "A write to table [" + table + "], which has a row hook, sets the key column [" + column
                        + "]; leave it out of the update columns of upsert, or delete and insert the row",
                context, null);
    }

    /**
     * Builds the error for a write or connection that cannot report its rows to the row hooks.
     *
     * @param reason why the rows cannot be reported
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException rowChangeUnsupported(String reason) {
        return build(DiwanDatabaseErrorCode.ROW_CHANGE_UNSUPPORTED,
                "The changed rows cannot be reported to the row hooks: " + reason, none(), null);
    }

    /**
     * Builds the error for a delete or update that carries a clause it cannot write.
     *
     * @param message the description of the problem
     * @param clause the name of the clause
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException unsupportedWriteClause(String message, String clause) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("clause", clause);
        return build(DiwanDatabaseErrorCode.UNSUPPORTED_WRITE_CLAUSE, message, context, null);
    }
}
