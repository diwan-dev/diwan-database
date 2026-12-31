// --- about start ---
// desc: Tests that query-building errors build the matching exception with the right code.
// --- about end ---
package org.aristonis.diwan.database.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.contracts.error.ErrorKind;
import org.aristonis.diwan.database.exception.internal.QueryErrors;
import org.junit.jupiter.api.Test;

class QueryErrorsTest {

    private static void assertError(
            DiwanDatabaseErrorCode code, ErrorKind kind, Map<String, Object> context, DiwanDatabaseException error) {
        assertEquals(code, error.errorCode());
        assertEquals(kind, error.errorCode().kind());
        assertEquals(context, error.context());
        assertEquals(code.namespace() + "." + code.caseName() + ": the message", error.getMessage());
    }

    @Test
    void invalidColumnListBuildsInvalidColumnList() {
        DiwanDatabaseException error = QueryErrors.invalidColumnList("the message");

        assertError(DiwanDatabaseErrorCode.INVALID_COLUMN_LIST, ErrorKind.USAGE, Collections.emptyMap(), error);
    }

    @Test
    void invalidDecimalScaleBuildsInvalidDecimalScale() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("scale", 7);
        DiwanDatabaseException error = QueryErrors.invalidDecimalScale("the message", 7);

        assertError(DiwanDatabaseErrorCode.INVALID_DECIMAL_SCALE, ErrorKind.USAGE, context, error);
    }

    @Test
    void invalidWhereOperatorBuildsInvalidWhereOperator() {
        DiwanDatabaseException error = QueryErrors.invalidWhereOperator("the message");

        assertError(DiwanDatabaseErrorCode.INVALID_WHERE_OPERATOR, ErrorKind.USAGE, Collections.emptyMap(), error);
    }

    @Test
    void whereValueNotScalarBuildsWhereValueNotScalar() {
        DiwanDatabaseException error = QueryErrors.whereValueNotScalar("the message");

        assertError(DiwanDatabaseErrorCode.WHERE_VALUE_NOT_SCALAR, ErrorKind.USAGE, Collections.emptyMap(), error);
    }

    @Test
    void invalidDatePartWithCauseBuildsInvalidDatePart() {
        Throwable cause = new RuntimeException("the cause");
        DiwanDatabaseException error = QueryErrors.invalidDatePart("the message", cause);

        assertError(DiwanDatabaseErrorCode.INVALID_DATE_PART, ErrorKind.USAGE, Collections.emptyMap(), error);
        assertSame(cause, error.getCause());
    }

    @Test
    void invalidDatePartWithoutCauseHasNoCause() {
        DiwanDatabaseException error = QueryErrors.invalidDatePart("the message", null);

        assertError(DiwanDatabaseErrorCode.INVALID_DATE_PART, ErrorKind.USAGE, Collections.emptyMap(), error);
        assertNull(error.getCause());
    }

    @Test
    void invalidBetweenValuesBuildsInvalidBetweenValues() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("count", 7);
        DiwanDatabaseException error = QueryErrors.invalidBetweenValues("the message", 7);

        assertError(DiwanDatabaseErrorCode.INVALID_BETWEEN_VALUES, ErrorKind.USAGE, context, error);
    }

    @Test
    void invalidChunkSizeBuildsInvalidChunkSize() {
        DiwanDatabaseException error = QueryErrors.invalidChunkSize("the message");

        assertError(DiwanDatabaseErrorCode.INVALID_CHUNK_SIZE, ErrorKind.USAGE, Collections.emptyMap(), error);
    }

    @Test
    void orderByRequiredBuildsOrderByRequired() {
        DiwanDatabaseException error = QueryErrors.orderByRequired("the message");

        assertError(DiwanDatabaseErrorCode.ORDER_BY_REQUIRED, ErrorKind.USAGE, Collections.emptyMap(), error);
    }

    @Test
    void keyColumnMissingBuildsKeyColumnMissing() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("column", "columnValue");
        DiwanDatabaseException error = QueryErrors.keyColumnMissing("the message", "columnValue");

        assertError(DiwanDatabaseErrorCode.KEY_COLUMN_MISSING, ErrorKind.USAGE, context, error);
    }

    @Test
    void unsupportedCursorValueBuildsUnsupportedCursorValue() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("type", "typeValue");
        DiwanDatabaseException error = QueryErrors.unsupportedCursorValue("the message", "typeValue");

        assertError(DiwanDatabaseErrorCode.UNSUPPORTED_CURSOR_VALUE, ErrorKind.USAGE, context, error);
    }

    @Test
    void invalidCursorTokenBuildsInvalidCursorToken() {
        DiwanDatabaseException error = QueryErrors.invalidCursorToken("the message");

        assertError(DiwanDatabaseErrorCode.INVALID_CURSOR_TOKEN, ErrorKind.DATA, Collections.emptyMap(), error);
    }

    @Test
    void invalidCursorTokenWithCauseBuildsInvalidCursorToken() {
        Throwable cause = new RuntimeException("the cause");
        DiwanDatabaseException error = QueryErrors.invalidCursorToken("the message", cause);

        assertError(DiwanDatabaseErrorCode.INVALID_CURSOR_TOKEN, ErrorKind.DATA, Collections.emptyMap(), error);
        assertSame(cause, error.getCause());
    }

    @Test
    void invalidCursorTokenWithoutCauseHasNoCause() {
        DiwanDatabaseException error = QueryErrors.invalidCursorToken("the message");

        assertError(DiwanDatabaseErrorCode.INVALID_CURSOR_TOKEN, ErrorKind.DATA, Collections.emptyMap(), error);
        assertNull(error.getCause());
    }

    @Test
    void utf8UnavailableWithCauseBuildsUtf8Unavailable() {
        Throwable cause = new RuntimeException("the cause");
        DiwanDatabaseException error = QueryErrors.utf8Unavailable("the message", cause);

        assertError(DiwanDatabaseErrorCode.UTF8_UNAVAILABLE, ErrorKind.ENVIRONMENT, Collections.emptyMap(), error);
        assertSame(cause, error.getCause());
    }

    @Test
    void rowLockInUnionBuildsRowLockInUnion() {
        DiwanDatabaseException error = QueryErrors.rowLockInUnion("the message");

        assertError(DiwanDatabaseErrorCode.ROW_LOCK_IN_UNION, ErrorKind.USAGE, Collections.emptyMap(), error);
    }

    @Test
    void invalidWhereGroupIndexBuildsInvalidWhereGroupIndex() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("count", 7);
        DiwanDatabaseException error = QueryErrors.invalidWhereGroupIndex("the message", 7);

        assertError(DiwanDatabaseErrorCode.INVALID_WHERE_GROUP_INDEX, ErrorKind.USAGE, context, error);
    }

    @Test
    void writeTableRequiredBuildsWriteTableRequired() {
        DiwanDatabaseException error = QueryErrors.writeTableRequired("the message");

        assertError(DiwanDatabaseErrorCode.WRITE_TABLE_REQUIRED, ErrorKind.USAGE, Collections.emptyMap(), error);
    }

    @Test
    void unsupportedColumnTypeBuildsUnsupportedColumnType() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("type", "typeValue");
        DiwanDatabaseException error = QueryErrors.unsupportedColumnType("the message", "typeValue");

        assertError(DiwanDatabaseErrorCode.UNSUPPORTED_COLUMN_TYPE, ErrorKind.USAGE, context, error);
    }

    @Test
    void cursorOrderRequiredBuildsCursorOrderRequired() {
        DiwanDatabaseException error = QueryErrors.cursorOrderRequired("the message");

        assertError(DiwanDatabaseErrorCode.CURSOR_ORDER_REQUIRED, ErrorKind.USAGE, Collections.emptyMap(), error);
    }

    @Test
    void cursorOrderMismatchBuildsCursorOrderMismatch() {
        DiwanDatabaseException error = QueryErrors.cursorOrderMismatch("the message");

        assertError(DiwanDatabaseErrorCode.CURSOR_ORDER_MISMATCH, ErrorKind.USAGE, Collections.emptyMap(), error);
    }

    @Test
    void emptyCursorBuildsEmptyCursor() {
        DiwanDatabaseException error = QueryErrors.emptyCursor("the message");

        assertError(DiwanDatabaseErrorCode.EMPTY_CURSOR, ErrorKind.USAGE, Collections.emptyMap(), error);
    }

    @Test
    void cursorParameterNotFoundBuildsCursorParameterNotFound() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("parameter", "parameterValue");
        DiwanDatabaseException error = QueryErrors.cursorParameterNotFound("the message", "parameterValue");

        assertError(DiwanDatabaseErrorCode.CURSOR_PARAMETER_NOT_FOUND, ErrorKind.USAGE, context, error);
    }

    @Test
    void tablePrefixMismatchBuildsTablePrefixMismatch() {
        DiwanDatabaseException error = QueryErrors.tablePrefixMismatch("the message");

        assertError(DiwanDatabaseErrorCode.TABLE_PREFIX_MISMATCH, ErrorKind.CONFIG, Collections.emptyMap(), error);
    }

    @Test
    void invalidTableNameBuildsInvalidTableName() {
        DiwanDatabaseException error = QueryErrors.invalidTableName("the message");

        assertError(DiwanDatabaseErrorCode.INVALID_TABLE_NAME, ErrorKind.USAGE, Collections.emptyMap(), error);
    }

    @Test
    void driverMismatchBuildsDriverMismatch() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("expected", "expectedValue");
        context.put("actual", "actualValue");
        DiwanDatabaseException error = QueryErrors.driverMismatch("the message", "expectedValue", "actualValue");

        assertError(DiwanDatabaseErrorCode.DRIVER_MISMATCH, ErrorKind.CONFIG, context, error);
    }

    @Test
    void aggregateNotCompiledBuildsAggregateNotCompiled() {
        DiwanDatabaseException error = QueryErrors.aggregateNotCompiled("the message");

        assertError(DiwanDatabaseErrorCode.AGGREGATE_NOT_COMPILED, ErrorKind.INTERNAL, Collections.emptyMap(), error);
    }

    @Test
    void insertNotCompiledBuildsInsertNotCompiled() {
        DiwanDatabaseException error = QueryErrors.insertNotCompiled("the message");

        assertError(DiwanDatabaseErrorCode.INSERT_NOT_COMPILED, ErrorKind.INTERNAL, Collections.emptyMap(), error);
    }

    @Test
    void unknownClauseTypeBuildsUnknownClauseType() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("type", "typeValue");
        DiwanDatabaseException error = QueryErrors.unknownClauseType("the message", "typeValue");

        assertError(DiwanDatabaseErrorCode.UNKNOWN_CLAUSE_TYPE, ErrorKind.INTERNAL, context, error);
    }

    @Test
    void invalidInsertRowsBuildsInvalidInsertRows() {
        DiwanDatabaseException error = QueryErrors.invalidInsertRows("the message");

        assertError(DiwanDatabaseErrorCode.INVALID_INSERT_ROWS, ErrorKind.USAGE, Collections.emptyMap(), error);
    }

    @Test
    void emptyUpdateBuildsEmptyUpdate() {
        DiwanDatabaseException error = QueryErrors.emptyUpdate("the message");

        assertError(DiwanDatabaseErrorCode.EMPTY_UPDATE, ErrorKind.USAGE, Collections.emptyMap(), error);
    }

    @Test
    void nulInStringBuildsNulInString() {
        DiwanDatabaseException error = QueryErrors.nulInString("the message");

        assertError(DiwanDatabaseErrorCode.NUL_IN_STRING, ErrorKind.USAGE, Collections.emptyMap(), error);
    }

    @Test
    void emptyRawSqlBuildsEmptyRawSql() {
        DiwanDatabaseException error = QueryErrors.emptyRawSql("the message");

        assertError(DiwanDatabaseErrorCode.EMPTY_RAW_SQL, ErrorKind.USAGE, Collections.emptyMap(), error);
    }

    @Test
    void invalidPageBuildsInvalidPage() {
        DiwanDatabaseException error = QueryErrors.invalidPage("the message");

        assertError(DiwanDatabaseErrorCode.INVALID_PAGE, ErrorKind.USAGE, Collections.emptyMap(), error);
    }

    @Test
    void invalidOrderDirectionBuildsInvalidOrderDirection() {
        DiwanDatabaseException error = QueryErrors.invalidOrderDirection("the message");

        assertError(DiwanDatabaseErrorCode.INVALID_ORDER_DIRECTION, ErrorKind.USAGE, Collections.emptyMap(), error);
    }

    @Test
    void invalidAliasBuildsInvalidAlias() {
        DiwanDatabaseException error = QueryErrors.invalidAlias("the message");

        assertError(DiwanDatabaseErrorCode.INVALID_ALIAS, ErrorKind.USAGE, Collections.emptyMap(), error);
    }

    @Test
    void invalidIncrementAmountBuildsInvalidIncrementAmount() {
        DiwanDatabaseException error = QueryErrors.invalidIncrementAmount("the message");

        assertError(DiwanDatabaseErrorCode.INVALID_INCREMENT_AMOUNT, ErrorKind.USAGE, Collections.emptyMap(), error);
    }

    @Test
    void notAnIntegerBuildsNotAnInteger() {
        DiwanDatabaseException error = QueryErrors.notAnInteger("the message");

        assertError(DiwanDatabaseErrorCode.NOT_AN_INTEGER, ErrorKind.USAGE, Collections.emptyMap(), error);
    }

    @Test
    void rowValueCountMismatchBuildsRowValueCountMismatch() {
        DiwanDatabaseException error = QueryErrors.rowValueCountMismatch("the message");

        assertError(DiwanDatabaseErrorCode.ROW_VALUE_COUNT_MISMATCH, ErrorKind.USAGE, Collections.emptyMap(), error);
    }

    @Test
    void invalidUpsertBuildsInvalidUpsert() {
        DiwanDatabaseException error = QueryErrors.invalidUpsert("the message");

        assertError(DiwanDatabaseErrorCode.INVALID_UPSERT, ErrorKind.USAGE, Collections.emptyMap(), error);
    }

    @Test
    void searchValueRequiredBuildsSearchValueRequired() {
        DiwanDatabaseException error = QueryErrors.searchValueRequired("the message");

        assertError(DiwanDatabaseErrorCode.SEARCH_VALUE_REQUIRED, ErrorKind.USAGE, Collections.emptyMap(), error);
    }

    @Test
    void unsupportedWriteClauseBuildsUnsupportedWriteClause() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("clause", "offset");
        DiwanDatabaseException error = QueryErrors.unsupportedWriteClause("the message", "offset");

        assertError(
                DiwanDatabaseErrorCode.UNSUPPORTED_WRITE_CLAUSE, ErrorKind.USAGE, context, error);
    }
}
