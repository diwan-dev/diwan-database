// --- about start ---
// desc: Converts a row value to a requested Java type under the rules the row type documents.
// --- about end ---
package org.aristonis.diwan.database.internal;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Set;
import org.aristonis.diwan.database.exception.internal.ConnectionErrors;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;

/** Converts a row value to a requested Java type under the rules {@code Row} documents. */
final class RowValues {

    private RowValues() {
    }

    static DiwanDatabaseException missing(String column, Set<String> columns) {
        return ConnectionErrors.columnNotInRow(
                "Column \"" + column + "\" is not in this row; columns: " + new ArrayList<>(columns), column);
    }

    // Names the two types only: the value itself may be personal data.
    private static DiwanDatabaseException wrongType(String column, Object value, Class<?> wanted) {
        return ConnectionErrors.rowValueTypeMismatch(
                "Column \"" + column + "\" holds " + value.getClass().getName() + ", not " + wanted.getName(),
                column, value.getClass().getName(), wanted.getName());
    }

    private static boolean isIntegral(Object value) {
        return value instanceof Byte || value instanceof Short || value instanceof Integer
                || value instanceof Long || value instanceof BigInteger;
    }

    static String asString(String column, Object value) {
        if (value == null || value instanceof String) {
            return (String) value;
        }
        throw wrongType(column, value, String.class);
    }

    static Long asLong(String column, Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Byte || value instanceof Short || value instanceof Integer || value instanceof Long) {
            return ((Number) value).longValue();
        }
        if (value instanceof BigInteger) {
            // BigInteger.longValueExact is above the Android API level the library supports.
            BigInteger big = (BigInteger) value;
            if (big.bitLength() >= Long.SIZE) {
                throw outOfRange(column, Long.class, new ArithmeticException("BigInteger out of long range"));
            }
            return big.longValue();
        }
        if (value instanceof BigDecimal) {
            try {
                return ((BigDecimal) value).longValueExact();
            } catch (ArithmeticException e) {
                throw outOfRange(column, Long.class, e);
            }
        }
        throw wrongType(column, value, Long.class);
    }

    static Integer asInt(String column, Object value) {
        Long wide = asLongFor(column, value, Integer.class);
        if (wide == null) {
            return null;
        }
        try {
            return Math.toIntExact(wide);
        } catch (ArithmeticException e) {
            throw outOfRange(column, Integer.class, e);
        }
    }

    private static DiwanDatabaseException outOfRange(String column, Class<?> wanted, ArithmeticException cause) {
        return ConnectionErrors.rowValueOutOfRange(
                "Column \"" + column + "\" holds a value that does not fit " + wanted.getSimpleName(),
                column, wanted.getSimpleName(), cause);
    }

    private static Long asLongFor(String column, Object value, Class<?> wanted) {
        try {
            return asLong(column, value);
        } catch (DiwanDatabaseException failure) {
            if (failure.errorCode() == DiwanDatabaseErrorCode.ROW_VALUE_OUT_OF_RANGE
                    && failure.getCause() instanceof ArithmeticException) {
                throw outOfRange(column, wanted, (ArithmeticException) failure.getCause());
            }
            if (failure.errorCode() != DiwanDatabaseErrorCode.ROW_VALUE_TYPE_MISMATCH) {
                throw failure;
            }
            throw wrongType(column, value, wanted);
        }
    }

    static Double asDouble(String column, Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number) {
            return ((Number) value).doubleValue();
        }
        throw wrongType(column, value, Double.class);
    }

    static BigDecimal asBigDecimal(String column, Object value) {
        if (value == null || value instanceof BigDecimal) {
            return (BigDecimal) value;
        }
        if (value instanceof BigInteger) {
            return new BigDecimal((BigInteger) value);
        }
        if (value instanceof Byte || value instanceof Short || value instanceof Integer || value instanceof Long) {
            return BigDecimal.valueOf(((Number) value).longValue());
        }
        if (value instanceof Float || value instanceof Double) {
            double number = ((Number) value).doubleValue();
            if (Double.isNaN(number) || Double.isInfinite(number)) {
                throw wrongType(column, value, BigDecimal.class);
            }
            return BigDecimal.valueOf(number);
        }
        throw wrongType(column, value, BigDecimal.class);
    }

    static Boolean asBoolean(String column, Object value) {
        if (value == null || value instanceof Boolean) {
            return (Boolean) value;
        }
        if (isIntegral(value)) {
            if (isNumber(value, 0)) {
                return Boolean.FALSE;
            }
            if (isNumber(value, 1)) {
                return Boolean.TRUE;
            }
        }
        throw wrongType(column, value, Boolean.class);
    }

    private static boolean isNumber(Object integral, long expected) {
        if (integral instanceof BigInteger) {
            return integral.equals(BigInteger.valueOf(expected));
        }
        return ((Number) integral).longValue() == expected;
    }

    @SuppressWarnings("unchecked")
    static <T> T as(String column, Object value, Class<T> type) {
        if (value == null) {
            return null;
        }
        Class<?> target = boxed(type);
        Object converted;
        if (target == Integer.class) {
            converted = asInt(column, value);
        } else if (target == Long.class) {
            converted = asLong(column, value);
        } else if (target == Double.class) {
            converted = asDouble(column, value);
        } else if (target == BigDecimal.class) {
            converted = asBigDecimal(column, value);
        } else if (target == Boolean.class) {
            converted = asBoolean(column, value);
        } else if (target == String.class) {
            converted = asString(column, value);
        } else if (type.isInstance(value)) {
            converted = value;
        } else {
            throw wrongType(column, value, type);
        }
        return (T) converted;
    }

    private static Class<?> boxed(Class<?> type) {
        if (type == int.class) {
            return Integer.class;
        }
        if (type == long.class) {
            return Long.class;
        }
        if (type == double.class) {
            return Double.class;
        }
        if (type == boolean.class) {
            return Boolean.class;
        }
        return type;
    }
}
