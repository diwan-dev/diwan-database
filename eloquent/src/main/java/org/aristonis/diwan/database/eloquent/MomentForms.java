// --- about start ---
// desc: Turns a caller value bound against a model column into the form that column stores.
// outline: Target, Stored, convert, requireSortable, isSortable, isCandidate
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.temporal.ChronoField;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAccessor;
import java.time.temporal.TemporalQueries;
import java.util.Locale;
import java.util.Map;
import org.aristonis.diwan.database.eloquent.casts.Cast;
import org.aristonis.diwan.database.eloquent.casts.Casts;
import org.aristonis.diwan.database.eloquent.exception.internal.ModelErrors;

/**
 * Value conversion for a model's date columns: finds the kind of a column and turns a java.time
 * value or a number into the form the column stores.
 *
 * <p>Package-private. It never parses a String, and the kind and zone of a column are looked up
 * only once a value is a candidate, so any other value passes through without touching the model.
 */
final class MomentForms {

    /** The kinds a bound column can have. */
    enum Kind {
        /** Not a date column: values stay as given. */
        NONE,
        /** Stored as wall-time text in the model's date format. */
        MOMENT,
        /** Stored as an {@code Instant} at microsecond precision. */
        INSTANT,
        /** Stored as an ISO date. */
        DATE
    }

    private static final int MIN_FIELD_WIDTH = 2;
    private static final int YEAR_WIDTH = 4;
    private static final String FIELD_ORDER = "yMdHmsS";
    private static final String SEPARATORS = "-:. /";

    private MomentForms() {
    }

    /** A model column a value is bound against; its kind and zone are resolved on first use. */
    static final class Target {
        private final Model model;
        private final String column;
        private Kind kind;
        private boolean isEpochSeconds;
        private ZoneId zone;
        private DateTimeFormatter reader;

        /**
         * Creates a target.
         *
         * @param model the model that owns the column
         * @param column the column as the caller wrote it
         */
        Target(Model model, String column) {
            this.model = model;
            this.column = column;
        }

        /**
         * Returns the model.
         *
         * @return the model
         */
        Model model() {
            return model;
        }

        /**
         * Returns the column as the caller wrote it.
         *
         * @return the column
         */
        String column() {
            return column;
        }

        /**
         * Returns the kind of the column, resolving it on the first call.
         *
         * @return the kind
         */
        Kind kind() {
            if (kind == null) {
                resolve();
            }
            return kind;
        }

        /**
         * Returns the zone of the model, reading it on the first call.
         *
         * @return the zone
         */
        ZoneId zone() {
            if (zone == null) {
                zone = model.getTimeZone();
            }
            return zone;
        }

        private DateTimeFormatter reader() {
            if (reader == null) {
                reader = new DateTimeFormatterBuilder()
                        .appendPattern(model.getDateFormat())
                        .parseDefaulting(ChronoField.HOUR_OF_DAY, 0)
                        .parseDefaulting(ChronoField.MINUTE_OF_HOUR, 0)
                        .parseDefaulting(ChronoField.SECOND_OF_MINUTE, 0)
                        .parseDefaulting(ChronoField.NANO_OF_SECOND, 0)
                        .toFormatter(Locale.ROOT);
            }
            return reader;
        }

        private void resolve() {
            String bare = bareName();
            kind = Kind.NONE;
            if (bare == null) {
                return;
            }
            Map<String, Cast<?>> casts = model.getCasts();
            Cast<?> cast = casts.get(bare);
            if (cast != null) {
                kind = kindOfCast(Casts.typeName(cast));
            } else if (model.timestamps()
                    && (bare.equals(model.getCreatedAtColumn()) || bare.equals(model.getUpdatedAtColumn()))) {
                kind = Kind.MOMENT;
            }
            if (kind == Kind.MOMENT && model.getTimestampFormat() == TimestampFormat.INSTANT) {
                kind = Kind.INSTANT;
            }
        }

        private Kind kindOfCast(String typeName) {
            switch (typeName) {
                case "timestamp":
                    isEpochSeconds = true;
                    return Kind.MOMENT;
                case "datetime":
                    return Kind.MOMENT;
                case "instant":
                    return Kind.INSTANT;
                case "date":
                    return Kind.DATE;
                default:
                    return Kind.NONE;
            }
        }

        private String bareName() {
            if (column == null) {
                return null;
            }
            String prefix = model.getTable() + ".";
            if (column.startsWith(prefix)) {
                return column.substring(prefix.length());
            }
            return column.indexOf('.') < 0 ? column : null;
        }

        // An offset in the text decides which of two equal local times is meant.
        private Stored readBack(String text, Instant moment) {
            try {
                TemporalAccessor parsed = reader().parse(text);
                LocalDateTime wall = LocalDateTime.from(parsed);
                ZoneOffset offset = parsed.query(TemporalQueries.offset());
                if (offset != null) {
                    return new Stored(text, wall.toInstant(offset).equals(moment));
                }
                ZonedDateTime local = wall.atZone(zone());
                boolean isExact = local.toInstant().equals(moment);
                return new Stored(text, isExact,
                        !isExact && local.withLaterOffsetAtOverlap().toInstant().equals(moment));
            } catch (DateTimeException e) {
                return new Stored(text, false);
            }
        }
    }

    /** A converted value and whether it stands for the caller's value exactly. */
    static final class Stored {
        private final Object form;
        private final boolean isExact;
        private final boolean isRepeated;

        /**
         * Creates a converted value.
         *
         * @param form the stored form
         * @param isExact whether the form is exact
         */
        Stored(Object form, boolean isExact) {
            this(form, isExact, false);
        }

        private Stored(Object form, boolean isExact, boolean isRepeated) {
            this.form = form;
            this.isExact = isExact;
            this.isRepeated = isRepeated;
        }

        /**
         * Returns the stored form.
         *
         * @return the form, possibly {@code null}
         */
        Object form() {
            return form;
        }

        /**
         * Returns whether the form stands for the caller's value without losing precision.
         *
         * @return whether the form is exact
         */
        boolean isExact() {
            return isExact;
        }
    }

    /**
     * Returns whether a value is one the conversion looks at: a java.time moment, a local date
     * time, a local date or a number.
     *
     * @param value the value, possibly {@code null}
     * @return whether the value is a candidate
     */
    static boolean isCandidate(Object value) {
        return value instanceof Instant || value instanceof OffsetDateTime || value instanceof ZonedDateTime
                || value instanceof LocalDateTime || value instanceof LocalDate || value instanceof Number;
    }

    /**
     * Returns whether a value is an absolute moment.
     *
     * @param value the value, possibly {@code null}
     * @return whether it is an {@code Instant}, {@code OffsetDateTime} or {@code ZonedDateTime}
     */
    static boolean isAbsolute(Object value) {
        return value instanceof Instant || value instanceof OffsetDateTime || value instanceof ZonedDateTime;
    }

    /**
     * Returns the moment of an absolute value.
     *
     * @param value an {@code Instant}, {@code OffsetDateTime} or {@code ZonedDateTime}
     * @return the moment
     */
    static Instant absolute(Object value) {
        if (value instanceof OffsetDateTime) {
            return ((OffsetDateTime) value).toInstant();
        }
        if (value instanceof ZonedDateTime) {
            return ((ZonedDateTime) value).toInstant();
        }
        return (Instant) value;
    }

    /**
     * Converts a value to the form the column stores.
     *
     * @param target the column
     * @param value the caller value, possibly {@code null}
     * @return the converted value; a value that is not a candidate, or a column that is not a date
     *     column, gives the value itself as an exact form
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code
     *     {@code DATE_VALUE_NOT_STORABLE} if a number cannot be stored in the column
     */
    static Stored convert(Target target, Object value) {
        if (!isCandidate(value)) {
            return new Stored(value, true);
        }
        Kind kind = target.kind();
        if (kind == Kind.NONE) {
            return new Stored(value, true);
        }
        if (value instanceof Number) {
            return number(target, kind, (Number) value);
        }
        if (kind == Kind.DATE) {
            return date(target, value);
        }
        Instant moment = toInstant(target, value);
        return kind == Kind.INSTANT ? instantForm(moment) : textForm(target, moment);
    }

    /**
     * Refuses a moment bound against a text column whose pattern does not sort like time, because a
     * range on it would compare wrongly.
     *
     * @param target the column
     * @param value the caller value, possibly {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code
     *     {@code DATE_VALUE_NOT_STORABLE} if the value is a candidate and the pattern is not sortable
     */
    static void requireSortable(Target target, Object value) {
        if (!isCandidate(value) || target.kind() != Kind.MOMENT) {
            return;
        }
        String pattern = target.model().getDateFormat();
        if (!isSortable(pattern)) {
            throw notStorable(target, "The date format '" + pattern + "' of column '" + target.column()
                    + "' does not sort like time, so a range cannot compare it. Use a format that starts with the"
                    + " year and runs year, month, day, hour, minute, second, or compare with equality.");
        }
    }

    /**
     * Returns whether a date format sorts like time: it starts with a four-letter year, its fields
     * follow in the order year, month, day, hour, minute, second, fraction with fixed widths, and
     * between them it holds only quoted literals and the separators {@code - : . space /}.
     *
     * @param pattern the {@code DateTimeFormatter} pattern
     * @return whether text in the pattern sorts like the moments it stands for
     */
    static boolean isSortable(String pattern) {
        if (!pattern.startsWith("yyyy") && !pattern.startsWith("uuuu")) {
            return false;
        }
        int rank = -1;
        int i = 0;
        while (i < pattern.length()) {
            char c = pattern.charAt(i);
            if (c == '\'') {
                int close = pattern.indexOf('\'', i + 1);
                if (close < 0) {
                    return false;
                }
                i = close + 1;
            } else if (SEPARATORS.indexOf(c) >= 0) {
                i++;
            } else {
                int next = FIELD_ORDER.indexOf(c == 'u' ? 'y' : c);
                int end = i;
                while (end < pattern.length() && pattern.charAt(end) == c) {
                    end++;
                }
                if (!isFieldAllowed(next, end - i, rank, c)) {
                    return false;
                }
                rank = next;
                i = end;
            }
        }
        return rank >= 0;
    }

    private static boolean isFieldAllowed(int next, int width, int rank, char letter) {
        if (next < 0 || next <= rank) {
            return false;
        }
        if (next == 0) {
            return width == YEAR_WIDTH;
        }
        return letter == 'S' || width == MIN_FIELD_WIDTH;
    }

    private static Instant toInstant(Target target, Object value) {
        if (isAbsolute(value)) {
            return absolute(value);
        }
        if (value instanceof LocalDateTime) {
            return ((LocalDateTime) value).atZone(target.zone()).toInstant();
        }
        return ((LocalDate) value).atStartOfDay(target.zone()).toInstant();
    }

    private static Stored instantForm(Instant moment) {
        Instant form = moment.truncatedTo(ChronoUnit.MICROS);
        return new Stored(form, form.equals(moment));
    }

    private static Stored textForm(Target target, Instant moment) {
        Object form = target.model().fromDateTime(moment);
        return target.readBack((String) form, moment);
    }

    private static Stored date(Target target, Object value) {
        if (value instanceof LocalDate) {
            return new Stored(value, true);
        }
        if (value instanceof LocalDateTime) {
            LocalDateTime wall = (LocalDateTime) value;
            LocalDate day = wall.toLocalDate();
            return new Stored(day.toString(), wall.equals(day.atStartOfDay()));
        }
        Instant moment = toInstant(target, value);
        LocalDate day = moment.atZone(target.zone()).toLocalDate();
        return new Stored(day.toString(), day.atStartOfDay(target.zone()).toInstant().equals(moment));
    }

    private static Stored number(Target target, Kind kind, Number value) {
        if (kind == Kind.INSTANT) {
            return new Stored(value, true);
        }
        boolean isWholeCount = value instanceof Long || value instanceof Integer;
        if (kind == Kind.MOMENT && target.isEpochSeconds && isWholeCount) {
            try {
                return textForm(target, Instant.ofEpochSecond(value.longValue()));
            } catch (DateTimeException e) {
                throw notStorable(target, "A count of seconds for column '" + target.column()
                        + "' lies outside the range of moments.");
            }
        }
        String unit = kind == Kind.DATE ? "an ISO date" : "wall-time text in '" + target.model().getDateFormat() + "'";
        throw notStorable(target, "Column '" + target.column() + "' stores " + unit
                + ", so a number cannot be stored. Pass a java.time value or a String in the stored form.");
    }

    /**
     * Builds the error for a value the column cannot store whole.
     *
     * @param target the column
     * @param message the message, which must not hold the value
     * @return the exception to throw
     */
    static RuntimeException notStorable(Target target, String message) {
        return ModelErrors.dateValueNotStorable(message, target.model().getClass().getName(), target.column());
    }

    /**
     * Builds the error for an inexact value that an exact match cannot take.
     *
     * @param target the column
     * @param inexact the converted value that is not exact
     * @return the exception to throw
     */
    static RuntimeException inexact(Target target, Stored inexact) {
        if (inexact.isRepeated) {
            String format = target.model().getDateFormat();
            String column = target.column();
            return notStorable(target, "Column '" + column + "' stores wall-time text in '"
                    + format + "', and the local time of the value occurs twice in zone "
                    + target.zone() + ", so the text cannot tell the two moments apart. Use a"
                    + " date format that holds an offset, or pass a String in the stored form.");
        }
        String stored = target.kind() == Kind.DATE ? "an ISO date"
                : target.kind() == Kind.INSTANT ? "an instant at microsecond precision"
                : "wall-time text in '" + target.model().getDateFormat() + "'";
        return notStorable(target, "Column '" + target.column() + "' stores " + stored
                + ", and the value is finer than that, so it cannot match exactly. Pass a value whole in the"
                + " stored unit, use a range, or pass a String in the stored form.");
    }
}
