// --- about start ---
// desc: Turns a caller value bound against a model column into the form that column stores, for
//   where clauses and bulk writes.
// outline: equality, equalities, comparison, list, between, datePart, rowValues, forWrite,
//   forWriteRows
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import org.aristonis.diwan.database.eloquent.MomentForms.Stored;
import org.aristonis.diwan.database.eloquent.MomentForms.Target;
import org.aristonis.diwan.database.query.Builder;

/**
 * Shapes the values a model query binds against date columns: a moment on a date column becomes
 * the text, instant or date the column stores, and a value finer than the column keeps is
 * rewritten for a range or refused for an exact match.
 *
 * <p>Package-private and stateless. Every method returns new values and never changes a list or
 * map it was given. A value that is not a java.time moment or a number, and a column that is not a
 * date column of the model, pass through without the model's casts or zone being read.
 */
final class StoredMoments {

    private static final String GREATER = ">";
    private static final String GREATER_OR_EQUAL = ">=";
    private static final String LESS = "<";
    private static final String LESS_OR_EQUAL = "<=";

    private StoredMoments() {
    }

    /** An operator and a value, as a where clause binds them. */
    static final class Comparison {
        private final String operator;
        private final Object value;

        /**
         * Creates a comparison.
         *
         * @param operator the operator to bind
         * @param value the value to bind
         */
        Comparison(String operator, Object value) {
            this.operator = operator;
            this.value = value;
        }

        /**
         * Returns the operator to bind.
         *
         * @return the operator
         */
        String operator() {
            return operator;
        }

        /**
         * Returns the value to bind.
         *
         * @return the value, possibly {@code null}
         */
        Object value() {
            return value;
        }
    }

    /** The two bounds of a between clause, and the nested group that replaces a plain between. */
    static final class Between {
        private final boolean isPlain;
        private final List<Object> values;
        private final Consumer<Builder> group;

        /**
         * Creates the result of a between conversion.
         *
         * @param isPlain whether a plain between suffices
         * @param values the converted bounds
         * @param group the replacing group, or {@code null}
         */
        Between(boolean isPlain, List<Object> values, Consumer<Builder> group) {
            this.isPlain = isPlain;
            this.values = values;
            this.group = group;
        }

        /**
         * Returns whether the plain between clause with {@link #values()} is right.
         *
         * @return whether a plain between suffices
         */
        boolean isPlain() {
            return isPlain;
        }

        /**
         * Returns the converted bounds.
         *
         * @return the converted bounds, or a copy of the range when it does not hold two values
         */
        List<Object> values() {
            return values;
        }

        /**
         * Returns the nested group that replaces the between clause.
         *
         * @return the group, or {@code null} when {@link #isPlain()} is {@code true}
         */
        Consumer<Builder> group() {
            return group;
        }
    }

    /**
     * Converts a value for an exact match.
     *
     * @param model the model that owns the column
     * @param column the column as the caller wrote it
     * @param value the caller value, possibly {@code null}
     * @return the stored form, or the value itself when it is not converted
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code
     *     {@code DATE_VALUE_NOT_STORABLE} if the value is finer than the column stores or is a
     *     number the column cannot store
     */
    static Object equality(Model model, String column, Object value) {
        return exact(new Target(model, column), value);
    }

    /**
     * Converts the values of an equality map, as {@link #equality(Model, String, Object)} per entry.
     *
     * @param model the model that owns the columns
     * @param values the caller values by column; never changed
     * @return a new map in the same order
     * @throws NullPointerException if {@code values} is {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code
     *     {@code DATE_VALUE_NOT_STORABLE} as {@link #equality(Model, String, Object)}
     */
    static Map<String, Object> equalities(Model model, Map<String, ?> values) {
        return convertEach(values, (column, value) -> equality(model, column, value));
    }

    /**
     * Converts the value of a comparison, and rewrites the operator when the value is finer than
     * the column stores: {@code >=} and {@code >} become {@code >}, {@code <} and {@code <=}
     * become {@code <=}. The operator is matched exactly as written, with no trimming, so an
     * operator with spaces passes through unchanged for the query builder to refuse.
     *
     * @param model the model that owns the column
     * @param column the column as the caller wrote it
     * @param operator the operator; one outside {@code = < > <= >= <> !=} passes through
     * @param value the caller value, possibly {@code null}
     * @return the operator and value to bind
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code
     *     {@code DATE_VALUE_NOT_STORABLE} if an equality operator meets a value finer than the
     *     column stores, a range meets a text pattern that does not sort like time, or a number
     *     cannot be stored
     */
    static Comparison comparison(Model model, String column, String operator, Object value) {
        if (!isComparisonOperator(operator) || !MomentForms.isCandidate(value)) {
            return new Comparison(operator, value);
        }
        Target target = new Target(model, column);
        boolean isRange = isRange(operator);
        if (isRange) {
            MomentForms.requireSortable(target, value);
        }
        Stored stored = MomentForms.convert(target, value);
        if (stored.isExact()) {
            return new Comparison(operator, stored.form());
        }
        if (!isRange) {
            throw MomentForms.inexact(target, stored);
        }
        boolean isLowerBound = operator.startsWith(GREATER);
        return new Comparison(isLowerBound ? GREATER : LESS_OR_EQUAL, stored.form());
    }

    /**
     * Converts the elements of an {@code in} list, each as an exact match.
     *
     * @param model the model that owns the column
     * @param column the column as the caller wrote it
     * @param values the caller values; read once, never changed
     * @return a new list with the same order, duplicates and nulls, possibly empty
     * @throws NullPointerException if {@code values} is {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code
     *     {@code DATE_VALUE_NOT_STORABLE} as {@link #equality(Model, String, Object)}
     */
    static List<Object> list(Model model, String column, Collection<?> values) {
        Objects.requireNonNull(values, "values");
        List<Object> snapshot = new ArrayList<>(values);
        return exactAll(new Target(model, column), snapshot);
    }

    /**
     * Converts the bounds of a between clause. Bounds that are exact keep the plain between; a
     * bound finer than the column stores gives a nested group of two comparisons instead.
     *
     * @param model the model that owns the column
     * @param column the column as the caller wrote it
     * @param range the caller bounds; read once, never changed
     * @return the converted bounds; a range that does not hold two values is plain with its copied
     *     values, so the query builder keeps its own check
     * @throws NullPointerException if {@code range} is {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code
     *     {@code DATE_VALUE_NOT_STORABLE} if a bound is a moment on a text column whose pattern
     *     does not sort like time, or is a number the column cannot store
     */
    static Between between(Model model, String column, List<?> range) {
        Objects.requireNonNull(range, "range");
        List<Object> snapshot = new ArrayList<>(range);
        if (snapshot.size() != 2 || !(MomentForms.isCandidate(snapshot.get(0))
                || MomentForms.isCandidate(snapshot.get(1)))) {
            return new Between(true, snapshot, null);
        }
        Target target = new Target(model, column);
        MomentForms.requireSortable(target, snapshot.get(0));
        MomentForms.requireSortable(target, snapshot.get(1));
        Stored low = MomentForms.convert(target, snapshot.get(0));
        Stored high = MomentForms.convert(target, snapshot.get(1));
        List<Object> forms = new ArrayList<>(2);
        forms.add(low.form());
        forms.add(high.form());
        if (low.isExact() && high.isExact()) {
            return new Between(true, forms, null);
        }
        String lowOperator = low.isExact() ? GREATER_OR_EQUAL : GREATER;
        Object lowForm = low.form();
        Object highForm = high.form();
        Consumer<Builder> group = q -> q.where(column, lowOperator, lowForm).where(column, LESS_OR_EQUAL, highForm);
        return new Between(false, forms, group);
    }

    /**
     * Converts the value of a date-part clause: an absolute moment becomes the wall time in the
     * model's zone, which the query builder then formats.
     *
     * @param model the model that owns the column
     * @param column the column as the caller wrote it
     * @param value the caller value, possibly {@code null}
     * @return a {@code LocalDateTime} for an {@code Instant}, {@code OffsetDateTime} or
     *     {@code ZonedDateTime} on a date column, else the value itself
     */
    static Object datePart(Model model, String column, Object value) {
        if (!MomentForms.isAbsolute(value)) {
            return value;
        }
        Target target = new Target(model, column);
        if (target.kind() == MomentForms.Kind.NONE) {
            return value;
        }
        return MomentForms.absolute(value).atZone(target.zone()).toLocalDateTime();
    }

    /**
     * Converts the values of a row-values clause, each against its column as an exact match.
     *
     * @param model the model that owns the columns
     * @param columns the columns as the caller wrote them
     * @param operator the operator of the clause
     * @param values the caller values; read once, never changed
     * @return a new list; a copy of the values when the sizes differ, so the query builder keeps
     *     its own check
     * @throws NullPointerException if {@code columns} or {@code values} is {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code
     *     {@code DATE_VALUE_NOT_STORABLE} if a value is finer than its column stores, a range
     *     operator meets a moment on a text column whose pattern does not sort like time, or a
     *     number cannot be stored
     */
    static List<Object> rowValues(Model model, List<String> columns, String operator, List<?> values) {
        Objects.requireNonNull(columns, "columns");
        Objects.requireNonNull(values, "values");
        List<Object> snapshot = new ArrayList<>(values);
        if (snapshot.size() != columns.size()) {
            return snapshot;
        }
        boolean isRange = operator != null && isRange(operator);
        List<Object> converted = new ArrayList<>(snapshot.size());
        for (int i = 0; i < snapshot.size(); i++) {
            Target target = new Target(model, columns.get(i));
            if (isRange) {
                MomentForms.requireSortable(target, snapshot.get(i));
            }
            converted.add(exact(target, snapshot.get(i)));
        }
        return converted;
    }

    /**
     * Converts one value for a write: a value finer than the column stores is floored to it, as a
     * save does, and is not refused.
     *
     * @param model the model that owns the column
     * @param column the column
     * @param value the caller value, possibly {@code null}
     * @return the stored form, or the value itself when it is not converted
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code
     *     {@code DATE_VALUE_NOT_STORABLE} if the value is a number the column cannot store
     */
    static Object forWrite(Model model, String column, Object value) {
        return MomentForms.convert(new Target(model, column), value).form();
    }

    /**
     * Converts the values of a write, as {@link #forWrite(Model, String, Object)} per entry.
     *
     * @param model the model that owns the columns
     * @param values the caller values by column; never changed
     * @return a new map in the same order
     * @throws NullPointerException if {@code values} is {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code
     *     {@code DATE_VALUE_NOT_STORABLE} if a value is a number its column cannot store
     */
    static Map<String, Object> forWrite(Model model, Map<String, ?> values) {
        return convertEach(values, (column, value) -> forWrite(model, column, value));
    }

    /**
     * Converts the rows of a bulk write, as {@link #forWrite(Model, Map)} per row.
     *
     * @param model the model that owns the columns
     * @param rows the caller rows; read once, never changed
     * @return a new list of new maps in the same order
     * @throws NullPointerException if {@code rows} is {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code
     *     {@code DATE_VALUE_NOT_STORABLE} if a value is a number its column cannot store
     */
    static List<Map<String, Object>> forWriteRows(Model model, List<? extends Map<String, ?>> rows) {
        Objects.requireNonNull(rows, "rows");
        List<Map<String, Object>> converted = new ArrayList<>();
        for (Map<String, ?> row : new ArrayList<Map<String, ?>>(rows)) {
            converted.add(forWrite(model, row));
        }
        return converted;
    }

    private static Map<String, Object> convertEach(Map<String, ?> values,
            BiFunction<String, Object, Object> convert) {
        Objects.requireNonNull(values, "values");
        Map<String, Object> converted = new LinkedHashMap<>();
        // Copied first: a synchronized map of the caller is only safe to read in one call.
        for (Map.Entry<String, ?> entry : new ArrayList<Map.Entry<String, ?>>(values.entrySet())) {
            converted.put(entry.getKey(), convert.apply(entry.getKey(), entry.getValue()));
        }
        return converted;
    }

    private static List<Object> exactAll(Target target, List<Object> snapshot) {
        List<Object> converted = new ArrayList<>(snapshot.size());
        for (Object value : snapshot) {
            converted.add(exact(target, value));
        }
        return converted;
    }

    private static Object exact(Target target, Object value) {
        Stored stored = MomentForms.convert(target, value);
        if (!stored.isExact()) {
            throw MomentForms.inexact(target, stored);
        }
        return stored.form();
    }

    private static boolean isRange(String operator) {
        return GREATER.equals(operator) || GREATER_OR_EQUAL.equals(operator) || LESS.equals(operator)
                || LESS_OR_EQUAL.equals(operator);
    }

    private static boolean isComparisonOperator(String operator) {
        return isRange(operator) || "=".equals(operator) || "<>".equals(operator) || "!=".equals(operator);
    }
}
