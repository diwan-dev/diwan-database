// --- about start ---
// desc: Works out the column labels and the java.time read type of each date column for one JDBC
//   result.
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.exception.internal.ConnectionErrors;
import org.aristonis.diwan.database.jdbc.spi.JdbcDialect;

/**
 * Reads the rows of one result: the column labels, checked for duplicates, and the java.time type
 * each date or time column is read as, both worked out once per result and not once per cell.
 * Immutable.
 */
final class JdbcColumns {

    // ResultSet.getObject(int, Class) is JDBC 4.1, missing from Android 28's java.sql; looked up once.
    private static final Method TYPED_GET_OBJECT = typedGetObject();

    private final String[] labels;
    private final Class<?>[] wanted;
    private final boolean[] isExactNumeric;
    private final JdbcDialect dialect;

    private JdbcColumns(String[] labels, Class<?>[] wanted, boolean[] isExactNumeric, JdbcDialect dialect) {
        this.labels = labels;
        this.wanted = wanted;
        this.isExactNumeric = isExactNumeric;
        this.dialect = dialect;
    }

    /**
     * Describes the columns of a result.
     *
     * @throws DiwanDatabaseException with code {@code DUPLICATE_COLUMN_LABEL} if two columns share
     *     a label
     */
    static JdbcColumns of(ResultSetMetaData metaData, JdbcDialect dialect) throws SQLException {
        int columnCount = metaData.getColumnCount();
        String[] labels = new String[columnCount];
        Map<String, Boolean> seen = new LinkedHashMap<>();
        for (int i = 0; i < columnCount; i++) {
            String label = metaData.getColumnLabel(i + 1);
            if (seen.put(label, Boolean.TRUE) != null) {
                throw duplicateLabel(label);
            }
            labels[i] = label;
        }
        Class<?>[] wanted = new Class<?>[columnCount];
        if (dialect.readsTemporalTypes()) {
            for (int i = 0; i < columnCount; i++) {
                wanted[i] = temporalType(metaData.getColumnType(i + 1), metaData.getColumnTypeName(i + 1));
            }
        }
        boolean[] numeric = new boolean[columnCount];
        if (dialect.readsColumnTypeNames()) {
            for (int i = 0; i < columnCount; i++) {
                numeric[i] = dialect.isExactNumeric(metaData.getColumnTypeName(i + 1));
            }
        }
        return new JdbcColumns(labels, wanted, numeric, dialect);
    }

    /** Reads the current row into a new mutable map, columns in select order. */
    Map<String, Object> read(ResultSet resultSet) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < labels.length; i++) {
            Object value = readValue(resultSet, i + 1, wanted[i]);
            if (isExactNumeric[i] && isNonFinite(value)) {
                throw nonFiniteNumeric(labels[i]);
            }
            row.put(labels[i], JdbcValues.read(value, dialect));
        }
        return row;
    }

    // A numeric column can hold NaN and Infinity in some databases (PostgreSQL does); the driver
    // hands them back as a Double or as their text, and neither fits the BigDecimal such a column
    // otherwise reads as.
    private static boolean isNonFinite(Object value) {
        if (value instanceof Double) {
            return !Double.isFinite((Double) value);
        }
        return "NaN".equals(value) || "Infinity".equals(value) || "-Infinity".equals(value);
    }

    private static SQLException nonFiniteNumeric(String label) {
        // Client-side, so no SQLState: the server did not fail and the transaction stays usable. The
        // label is statement text; the value is left out of the message.
        return new SQLException("numeric value in column '" + label + "' cannot be represented");
    }

    // java.time getters avoid Timestamp.toString(), which shifts dates before 1582 and times in a
    // daylight-saving gap and drops a timestamptz's offset. SQLite keeps dates as text, read as is.
    private static Object readValue(ResultSet resultSet, int column, Class<?> wanted) throws SQLException {
        if (wanted == null) {
            return resultSet.getObject(column);
        }
        if (TYPED_GET_OBJECT == null) {
            return resultSet.getObject(column);
        }
        try {
            return TYPED_GET_OBJECT.invoke(resultSet, column, wanted);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof SQLFeatureNotSupportedException || cause instanceof AbstractMethodError) {
                return resultSet.getObject(column);
            }
            if (cause instanceof SQLException) {
                throw (SQLException) cause;
            }
            throw new SQLException("Reading a date or time failed", cause);
        } catch (IllegalAccessException e) {
            return resultSet.getObject(column);
        }
    }

    private static Method typedGetObject() {
        try {
            return ResultSet.class.getMethod("getObject", int.class, Class.class);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    private static Class<?> temporalType(int type, String typeName) {
        String name = typeName == null ? "" : typeName.toLowerCase(java.util.Locale.ROOT);
        switch (type) {
            case Types.TIMESTAMP_WITH_TIMEZONE:
                return OffsetDateTime.class;
            case Types.TIMESTAMP:
                return name.equals("timestamptz") ? OffsetDateTime.class : java.time.LocalDateTime.class;
            case Types.DATE:
                return java.time.LocalDate.class;
            case Types.TIME_WITH_TIMEZONE:
                return java.time.OffsetTime.class;
            case Types.TIME:
                return name.equals("timetz") ? java.time.OffsetTime.class : java.time.LocalTime.class;
            default:
                return null;
        }
    }

    private static DiwanDatabaseException duplicateLabel(String label) {
        // A label is part of the statement text, not a bound value, so naming it is safe.
        String message = "Result has two columns labelled '" + label
                + "'; give the columns distinct aliases";
        return ConnectionErrors.duplicateColumnLabel(message, label);
    }
}
