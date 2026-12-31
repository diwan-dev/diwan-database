// --- about start ---
// desc: Tests typed, name-based access to one result row: lookup, conversions and value equality.
// --- about end ---
package org.aristonis.diwan.database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.aristonis.diwan.contracts.support.Arrayable;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/** Typed, name-based access to one result row: lookup, conversions, error messages and value semantics. */
class RowTest {

    private static Row row(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((String) pairs[i], pairs[i + 1]);
        }
        return Row.of(map);
    }

    private static void assertOutOfRange(Executable read, String expectedType) {
        DiwanDatabaseException failure = assertThrows(DiwanDatabaseException.class, read);

        assertEquals(DiwanDatabaseErrorCode.ROW_VALUE_OUT_OF_RANGE, failure.errorCode());
        assertEquals(expectedType, failure.context().get("expectedType"));
        assertTrue(failure.getCause() instanceof ArithmeticException, String.valueOf(failure.getCause()));
    }

    private static void assertMissingColumn(Executable read) {
        DiwanDatabaseException failure = assertThrows(DiwanDatabaseException.class, read);

        assertEquals(DiwanDatabaseErrorCode.COLUMN_NOT_IN_ROW, failure.errorCode());
        assertEquals("x", failure.context().get("column"));
    }

    private static DiwanDatabaseException assertTypeMismatch(Executable read) {
        DiwanDatabaseException failure = assertThrows(DiwanDatabaseException.class, read);

        assertEquals(DiwanDatabaseErrorCode.ROW_VALUE_TYPE_MISMATCH, failure.errorCode());
        return failure;
    }

    @Test
    void getReturnsTheValueByColumnName() {
        Row row = row("id", 7, "name", "ann");

        assertEquals(7, row.get("id"));
        assertEquals("ann", row.get("name"));
    }

    @Test
    void getOnAMissingColumnNamesTheColumnAndListsThePresentOnes() {
        Row row = row("a", "secret-value", "b", 2);

        DiwanDatabaseException e = assertThrows(DiwanDatabaseException.class, () -> row.get("x"));

        assertEquals(DiwanDatabaseErrorCode.COLUMN_NOT_IN_ROW, e.errorCode());
        assertEquals("x", e.context().get("column"));
        assertEquals("diwan.database.COLUMN_NOT_IN_ROW: Column \"x\" is not in this row; columns: [a, b]",
                e.getMessage());
        assertFalse(e.getMessage().contains("secret-value"));
    }

    @Test
    void everyGetterOnAMissingColumnThrowsColumnNotInRow() {
        Row row = row("a", 1);

        assertMissingColumn(() -> row.getString("x"));
        assertMissingColumn(() -> row.getInt("x"));
        assertMissingColumn(() -> row.getLong("x"));
        assertMissingColumn(() -> row.getDouble("x"));
        assertMissingColumn(() -> row.getBigDecimal("x"));
        assertMissingColumn(() -> row.getBoolean("x"));
        assertMissingColumn(() -> row.get("x", String.class));
    }

    @Test
    void sqlNullComesBackAsNullFromEveryGetter() {
        Row row = row("n", null);

        assertNull(row.get("n"));
        assertNull(row.get("n", String.class));
        assertNull(row.getString("n"));
        assertNull(row.getInt("n"));
        assertNull(row.getLong("n"));
        assertNull(row.getDouble("n"));
        assertNull(row.getBigDecimal("n"));
        assertNull(row.getBoolean("n"));
        assertTrue(row.has("n"));
    }

    @Test
    void getStringReturnsAStringValue() {
        assertEquals("ann", row("name", "ann").getString("name"));
    }

    @Test
    void getStringOnAnotherTypeNamesTheTypesAndNotTheValue() {
        Row row = row("n", 123456789L);

        DiwanDatabaseException e = assertTypeMismatch(() -> row.getString("n"));

        assertEquals("diwan.database.ROW_VALUE_TYPE_MISMATCH: Column \"n\" holds java.lang.Long, not java.lang.String", e.getMessage());
        assertFalse(e.getMessage().contains("123456789"));
    }

    @Test
    void getLongAcceptsEveryIntegralNumberType() {
        Row row = row(
                "i", 5, "s", (short) 6, "b", (byte) 7, "l", 8L,
                "bi", BigInteger.valueOf(9), "bd", new BigDecimal("10"));

        assertEquals(5L, row.getLong("i"));
        assertEquals(6L, row.getLong("s"));
        assertEquals(7L, row.getLong("b"));
        assertEquals(8L, row.getLong("l"));
        assertEquals(9L, row.getLong("bi"));
        assertEquals(10L, row.getLong("bd"));
    }

    @Test
    void getLongFromABigDecimalWithAFractionIsOutOfRange() {
        Row row = row("d", new BigDecimal("1.5"));

        assertOutOfRange(() -> row.getLong("d"), "Long");
    }

    @Test
    void getLongFromABigIntegerBeyondLongRangeIsOutOfRange() {
        Row row = row("big", BigInteger.valueOf(Long.MAX_VALUE).add(BigInteger.ONE));

        assertOutOfRange(() -> row.getLong("big"), "Long");
    }

    @Test
    void getLongReadsBigIntegersAtBothEndsOfTheLongRange() {
        Row row = row("min", BigInteger.valueOf(Long.MIN_VALUE), "max", BigInteger.valueOf(Long.MAX_VALUE));

        assertEquals(Long.MIN_VALUE, row.getLong("min"));
        assertEquals(Long.MAX_VALUE, row.getLong("max"));
    }

    @Test
    void getLongFromABigIntegerBelowLongRangeIsOutOfRange() {
        Row row = row("small", BigInteger.valueOf(Long.MIN_VALUE).subtract(BigInteger.ONE));

        assertOutOfRange(() -> row.getLong("small"), "Long");
    }

    @Test
    void getLongFromADoubleThrowsTypeMismatch() {
        Row row = row("d", 1.0d);

        DiwanDatabaseException e = assertTypeMismatch(() -> row.getLong("d"));

        assertEquals("diwan.database.ROW_VALUE_TYPE_MISMATCH: Column \"d\" holds java.lang.Double, not java.lang.Long", e.getMessage());
    }

    @Test
    void getLongFromAStringThrowsTypeMismatch() {
        Row row = row("s", "12");

        assertTypeMismatch(() -> row.getLong("s"));
    }

    @Test
    void getIntNarrowsALongThatFits() {
        assertEquals(42, row("l", 42L).getInt("l"));
    }

    @Test
    void getIntOnAValueBeyondIntRangeIsOutOfRange() {
        Row row = row("l", Integer.MAX_VALUE + 1L);

        assertOutOfRange(() -> row.getInt("l"), "Integer");
    }

    @Test
    void getDoubleConvertsAnyNumber() {
        Row row = row("i", 3, "bd", new BigDecimal("2.5"), "d", 1.25d);

        assertEquals(3.0d, row.getDouble("i"));
        assertEquals(2.5d, row.getDouble("bd"));
        assertEquals(1.25d, row.getDouble("d"));
    }

    @Test
    void getDoubleOnANonNumberThrowsTypeMismatch() {
        assertTypeMismatch(() -> row("s", "1.5").getDouble("s"));
    }

    @Test
    void getBigDecimalConvertsNumbers() {
        Row row = row(
                "l", 12L, "d", 1.5d, "bi", BigInteger.valueOf(99), "bd", new BigDecimal("3.10"));

        assertEquals(BigDecimal.valueOf(12L), row.getBigDecimal("l"));
        assertEquals(BigDecimal.valueOf(1.5d), row.getBigDecimal("d"));
        assertEquals(new BigDecimal(BigInteger.valueOf(99)), row.getBigDecimal("bi"));
        assertEquals(new BigDecimal("3.10"), row.getBigDecimal("bd"));
    }

    @Test
    void getBigDecimalOnNaNThrowsTypeMismatch() {
        Row row = row("d", Double.NaN);

        assertTypeMismatch(() -> row.getBigDecimal("d"));
    }

    @Test
    void getBigDecimalOnAStringThrowsTypeMismatch() {
        assertTypeMismatch(() -> row("s", "1").getBigDecimal("s"));
    }

    @Test
    void getBooleanReadsABooleanAndZeroOrOne() {
        Row row = row("t", true, "f", false, "one", 1, "zero", 0);

        assertEquals(Boolean.TRUE, row.getBoolean("t"));
        assertEquals(Boolean.FALSE, row.getBoolean("f"));
        assertEquals(Boolean.TRUE, row.getBoolean("one"));
        assertEquals(Boolean.FALSE, row.getBoolean("zero"));
    }

    @Test
    void getBooleanOnTwoThrowsTypeMismatch() {
        Row row = row("two", 2);

        assertTypeMismatch(() -> row.getBoolean("two"));
    }

    @Test
    void getBooleanOnAStringThrowsTypeMismatch() {
        Row row = row("s", "true");

        assertTypeMismatch(() -> row.getBoolean("s"));
    }

    @Test
    void getWithTypeUsesTheMatchingConversion() {
        Row row = row("s", "x", "l", 5L, "i", 6L);

        assertEquals("x", row.get("s", String.class));
        assertEquals(5L, row.get("l", Long.class));
        assertEquals(6, row.get("i", Integer.class));
        assertEquals(5L, row.get("l", long.class));
    }

    @Test
    void getWithTypeReturnsAnInstanceOfAnyOtherClass() {
        LocalDate date = LocalDate.of(2026, 1, 2);
        Row row = row("d", date);

        assertEquals(date, row.get("d", LocalDate.class));
    }

    @Test
    void getWithTheWrongClassThrowsTypeMismatch() {
        Row row = row("s", "secret-value");

        DiwanDatabaseException e = assertTypeMismatch(() -> row.get("s", LocalDate.class));

        assertFalse(e.getMessage().contains("secret-value"));
    }

    @Test
    void getWithANullTypeThrowsNullPointer() {
        Row row = row("s", "x");

        assertThrows(NullPointerException.class, () -> row.get("s", null));
    }

    @Test
    void hasReportsPresenceOfAColumn() {
        Row row = row("a", 1);

        assertTrue(row.has("a"));
        assertFalse(row.has("b"));
    }

    @Test
    void columnsKeepSelectOrder() {
        Row row = row("z", 1, "a", 2, "m", 3);

        assertEquals(Arrays.asList("z", "a", "m"), row.columns());
    }

    @Test
    void columnsListIsUnmodifiable() {
        List<String> columns = row("a", 1).columns();

        assertThrows(UnsupportedOperationException.class, () -> columns.add("b"));
    }

    @Test
    void toMapKeepsSelectOrder() {
        Row row = row("z", 1, "a", 2, "m", 3);

        assertEquals(Arrays.asList("z", "a", "m"), List.copyOf(row.toMap().keySet()));
        assertEquals(Map.of("z", 1, "a", 2, "m", 3), row.toMap());
    }

    @Test
    void toMapIsUnmodifiable() {
        Map<String, Object> map = row("a", 1).toMap();

        assertThrows(UnsupportedOperationException.class, () -> map.put("b", 2));
    }

    @Test
    void rowCanBeUsedAsAnArrayable() {
        Arrayable<String, Object> arrayable = row("z", 1, "a", 2, "m", 3);

        Map<String, Object> map = arrayable.toMap();

        assertEquals(Arrays.asList("z", "a", "m"), List.copyOf(map.keySet()));
        assertThrows(UnsupportedOperationException.class, () -> map.put("b", 2));
    }

    @Test
    void ofCopiesTheSourceMap() {
        Map<String, Object> source = new LinkedHashMap<>();
        source.put("a", 1);
        Row row = Row.of(source);

        source.put("a", 2);
        source.put("b", 3);

        assertEquals(1, row.get("a"));
        assertFalse(row.has("b"));
    }

    @Test
    void ofRejectsANullMap() {
        assertThrows(NullPointerException.class, () -> Row.of(null));
    }

    @Test
    void rowsWithEqualMapsAreEqualAndShareAHashCode() {
        Row first = row("a", 1, "b", "x");
        Row second = row("a", 1, "b", "x");

        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
    }

    @Test
    void rowsWithDifferentValuesAreNotEqual() {
        assertNotEquals(row("a", 1), row("a", 2));
    }

    @Test
    void toStringMatchesTheMapToString() {
        Row row = row("a", 1, "b", "x");

        assertEquals(row.toMap().toString(), row.toString());
    }

    @Test
    void getIntOnADoubleNamesTheTypesNotTheValue() {
        Row row = row("x", 12345.678);

        DiwanDatabaseException failure = assertTypeMismatch(() -> row.getInt("x"));

        assertEquals("diwan.database.ROW_VALUE_TYPE_MISMATCH: Column \"x\" holds java.lang.Double, not java.lang.Integer", failure.getMessage());
        assertFalse(failure.getMessage().contains("12345.678"));
    }

    @Test
    void getIntOnABigDecimalWithAFractionIsOutOfRange() {
        Row row = row("x", new BigDecimal("1.5"));

        assertOutOfRange(() -> row.getInt("x"), "Integer");
    }

    @Test
    void getBooleanAcceptsOnlyZeroAndOneIntegers() {
        Row row = row("two", 2, "bigTwo", BigInteger.valueOf(2), "bigOne", BigInteger.ONE);

        assertTypeMismatch(() -> row.getBoolean("two"));
        assertTypeMismatch(() -> row.getBoolean("bigTwo"));
        assertTrue(row.getBoolean("bigOne"));
    }

    @Test
    void getBigDecimalReadsAFloat() {
        Row row = row("x", 1.5f);

        assertEquals(new BigDecimal("1.5"), row.getBigDecimal("x"));
    }

    @Test
    void getBigDecimalRejectsAnUnsupportedNumberWithoutTheValue() {
        Row row = row("x", new java.util.concurrent.atomic.AtomicInteger(987654));

        DiwanDatabaseException failure = assertTypeMismatch(() -> row.getBigDecimal("x"));

        assertEquals("diwan.database.ROW_VALUE_TYPE_MISMATCH: Column \"x\" holds java.util.concurrent.atomic.AtomicInteger, not java.math.BigDecimal",
                failure.getMessage());
        assertFalse(failure.getMessage().contains("987654"));
    }

    @Test
    void typeErrorMessagesNeverContainTheValue() {
        Row row = row("s", "secret-text", "n", 424242, "b", 77);

        assertFalse(assertTypeMismatch(() -> row.getInt("s")).getMessage()
                .contains("secret-text"));
        assertFalse(assertTypeMismatch(() -> row.getString("n")).getMessage()
                .contains("424242"));
        assertFalse(assertTypeMismatch(() -> row.getBoolean("b")).getMessage()
                .contains("77"));
    }

    @Test
    void aRowEqualsAUserImplementedRowWithTheSameMap() {
        Row library = row("a", 1, "b", "x");
        Row custom = new UserRow(library.toMap());

        assertEquals(library, custom);
        assertEquals(custom, library);
        assertEquals(library.hashCode(), custom.hashCode());
    }

    /** A user-written row over a map, equal to any row with the same map as the Row contract asks. */
    private static final class UserRow implements Row {

        private final Map<String, Object> values;

        UserRow(Map<String, Object> values) {
            this.values = new LinkedHashMap<>(values);
        }

        @Override
        public Object get(String column) {
            return values.get(column);
        }

        @Override
        public <T> T get(String column, Class<T> type) {
            return type.cast(values.get(column));
        }

        @Override
        public String getString(String column) {
            return (String) values.get(column);
        }

        @Override
        public Integer getInt(String column) {
            return (Integer) values.get(column);
        }

        @Override
        public Long getLong(String column) {
            return (Long) values.get(column);
        }

        @Override
        public Double getDouble(String column) {
            return (Double) values.get(column);
        }

        @Override
        public BigDecimal getBigDecimal(String column) {
            return (BigDecimal) values.get(column);
        }

        @Override
        public Boolean getBoolean(String column) {
            return (Boolean) values.get(column);
        }

        @Override
        public boolean has(String column) {
            return values.containsKey(column);
        }

        @Override
        public List<String> columns() {
            return new java.util.ArrayList<>(values.keySet());
        }

        @Override
        public Map<String, Object> toMap() {
            return new LinkedHashMap<>(values);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Row && toMap().equals(((Row) other).toMap());
        }

        @Override
        public int hashCode() {
            return toMap().hashCode();
        }
    }
}
