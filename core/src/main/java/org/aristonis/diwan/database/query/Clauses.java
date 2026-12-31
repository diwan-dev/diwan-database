// --- about start ---
// desc: Applies the value and operator rules to a clause before the builder records it.
// --- about end ---
package org.aristonis.diwan.database.query;

import org.aristonis.diwan.database.Expression;
import org.aristonis.diwan.database.internal.AsciiCase;
import org.aristonis.diwan.database.internal.MessageText;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoField;
import java.time.temporal.TemporalAccessor;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import org.aristonis.diwan.database.exception.internal.QueryErrors;

/** The value and operator rules the builder applies before it records a clause. */
final class Clauses {

    /** Operators that may be paired with a null value: the rest would compare with null and never match. */
    private static final Set<String> NULL_OPERATORS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList("=", "<>", "!=")));

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT);

    private Clauses() {
    }

    /**
     * Checks an operator and its value and returns the operator as the grammar spells it. An
     * operator the grammar does not list is refused, then a null value is refused unless the
     * operator is {@code =}, {@code <>} or {@code !=}.
     */
    static String checkedOperator(String operator, Object value, QueryGrammar grammar) {
        String canonical = supportedOperator(operator, grammar);
        if (value == null && !NULL_OPERATORS.contains(canonical)) {
            throw QueryErrors.invalidWhereOperator("Illegal operator and value combination: " + canonical + " null");
        }
        return canonical;
    }

    /**
     * Returns an operator in the grammar's spelling, or refuses it if the grammar's database does
     * not run it. Only ASCII letters are folded and the match is exact, so the text returned is
     * the listed operator, never a look-alike the caller wrote.
     */
    static String supportedOperator(String operator, QueryGrammar grammar) {
        String folded = AsciiCase.lower(operator);
        if (grammar.isSupportedOperator(folded)) {
            return folded;
        }
        throw QueryErrors.invalidWhereOperator("Operator not supported by this database: "
                + MessageText.name(operator));
    }

    /** Adds an insert value to the bindings; an {@link Expression} is written into the SQL instead. */
    static void addInsertValue(List<Object> values, Object value) {
        Object checked = checkValue(value);
        if (!(checked instanceof Expression)) {
            values.add(checked);
        }
    }

    /**
     * Rejects values that would silently mean something else. An array value is refused rather than reduced to its first element; a builder or consumer is a subquery only where a method says it takes one.
     */
    static Object checkValue(Object value) {
        if (value instanceof Collection || value instanceof Map || value instanceof Object[]) {
            throw QueryErrors.whereValueNotScalar("A list is not a single value; use whereIn for a list");
        }
        if (value instanceof Builder || value instanceof Consumer) {
            throw QueryErrors.whereValueNotScalar("A subquery is not a value here; use a method that takes a subquery");
        }
        return castBinding(value);
    }

    /** Binds a Java enum by its name. */
    static Object castBinding(Object value) {
        return value instanceof Enum ? ((Enum<?>) value).name() : value;
    }

    /** Formats a date value for each date-based where. */
    static Object datePart(DatePart part, Object value) {
        if (value == null || value instanceof Expression) {
            return value;
        }
        TemporalAccessor moment = value instanceof TemporalAccessor ? (TemporalAccessor) value : null;
        switch (part) {
            case DATE:
                return moment != null && moment.isSupported(ChronoField.EPOCH_DAY)
                        ? LocalDate.from(moment).toString() : value;
            case TIME:
                return moment != null && moment.isSupported(ChronoField.NANO_OF_DAY)
                        ? TIME.format(LocalTime.from(moment)) : value;
            case DAY:
                return twoDigits(moment, ChronoField.DAY_OF_MONTH, value);
            case MONTH:
                return twoDigits(moment, ChronoField.MONTH_OF_YEAR, value);
            default:
                return moment != null && moment.isSupported(ChronoField.YEAR)
                        ? String.valueOf(moment.get(ChronoField.YEAR)) : value;
        }
    }

    private static String twoDigits(TemporalAccessor moment, ChronoField field, Object value) {
        long number;
        if (moment != null && moment.isSupported(field)) {
            number = moment.get(field);
        } else if (value instanceof Number) {
            number = ((Number) value).longValue();
        } else {
            try {
                number = Long.parseLong(value.toString().trim());
            } catch (NumberFormatException e) {
                throw QueryErrors.invalidDatePart("A day or month must be a whole number", e);
            }
        }
        return String.format(Locale.ROOT, "%02d", number);
    }

    /** Copies a list into an unmodifiable list that may hold {@code null}. */
    static <T> List<T> copy(List<? extends T> values) {
        return Collections.unmodifiableList(new ArrayList<T>(Objects.requireNonNull(values, "values")));
    }

    static <T> List<T> requireTwo(List<T> values, String what) {
        if (values.size() != 2) {
            throw QueryErrors.invalidBetweenValues(
                    what + " needs exactly two values, got " + values.size(), values.size());
        }
        return values;
    }
}
