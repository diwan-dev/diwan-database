// --- about start ---
// desc: Turns uncast attribute values into the plain forms that toMap and toJson emit.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import org.aristonis.diwan.contracts.support.JsonEncoder;
import org.aristonis.diwan.contracts.support.exception.DiwanContractsJsonTooDeepException;
import org.aristonis.diwan.database.eloquent.casts.BackedValue;
import org.aristonis.diwan.database.eloquent.internal.VisitPath;

/**
 * Turns uncast attribute values into the plain forms that {@code toMap()} and {@code toJson()}
 * emit.
 *
 * <p>Stateless and safe to call from any thread, each with its own walk. The input is never
 * changed; maps and lists are copied.
 */
final class SerialValues {

    /** The datetime form: UTC with microseconds. */
    static final DateTimeFormatter MOMENT_FORMAT = DateTimeFormatter
            .ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSSSS'Z'", Locale.ROOT)
            .withZone(ZoneOffset.UTC);

    private SerialValues() {
    }

    /**
     * Returns the serializable form of a value.
     *
     * <p>Moments ({@code Instant}, {@code OffsetDateTime}, {@code ZonedDateTime},
     * {@code java.util.Date} and {@code java.sql.Timestamp}) become UTC text with microseconds; a
     * {@code LocalDateTime} is read in the given zone first. A {@code LocalDate} or
     * {@code java.sql.Date} becomes ISO {@code uuuu-MM-dd}. An enum becomes
     * {@link BackedValue#value()} when it implements {@link BackedValue}, else its name. A map
     * becomes a new {@code LinkedHashMap} with {@code String.valueOf} keys and converted values, in
     * the source order; any other collection becomes a new {@code ArrayList} of converted elements.
     * A {@link Model} becomes its map, built on the same walk, so a relation that leads back to a
     * model being serialized ends there. Everything else, including {@code byte[]} and null, is
     * returned unchanged.
     *
     * <p>Maps, collections and models nest at most {@link JsonEncoder#DEFAULT_MAX_DEPTH} levels,
     * counted along the walk. This is a fixed limit of the model, whatever the codec's own
     * {@link JsonEncoder#maxDepth()} is.
     *
     * @param value the value to convert; may be null
     * @param zone the supplier of the zone a {@code LocalDateTime} is read in, asked only for that type; not null
     * @param path the walk the value belongs to, never {@code null}
     * @return the converted value, a new mutable map or list for maps and collections
     * @throws DiwanContractsJsonTooDeepException if the value nests deeper than the limit, as one
     *     that holds itself does
     */
    static Object toSerializable(Object value, Supplier<ZoneId> zone, VisitPath path) {
        return convert(value, zone, path, path.valueDepth());
    }

    private static Object convert(Object value, Supplier<ZoneId> zone, VisitPath path, int depth) {
        if (value instanceof Model) {
            return modelMap((Model) value, path, nextLevel(depth));
        }
        if (value instanceof Map) {
            return copyMap((Map<?, ?>) value, zone, path, nextLevel(depth));
        }
        if (value instanceof Collection) {
            return copyList((Collection<?>) value, zone, path, nextLevel(depth));
        }
        if (value instanceof Enum) {
            return value instanceof BackedValue ? ((BackedValue) value).value() : ((Enum<?>) value).name();
        }
        return temporal(value, zone);
    }

    private static Object temporal(Object value, Supplier<ZoneId> zone) {
        if (value instanceof Instant) {
            return MOMENT_FORMAT.format((Instant) value);
        }
        if (value instanceof OffsetDateTime) {
            return MOMENT_FORMAT.format(((OffsetDateTime) value).toInstant());
        }
        if (value instanceof ZonedDateTime) {
            return MOMENT_FORMAT.format(((ZonedDateTime) value).toInstant());
        }
        if (value instanceof LocalDateTime) {
            return MOMENT_FORMAT.format(((LocalDateTime) value).atZone(zone.get()).toInstant());
        }
        if (value instanceof LocalDate) {
            return value.toString();
        }
        // java.sql.Date must come before java.util.Date: its toInstant() throws, and it carries a
        // calendar day, not a moment. Its toString() is already yyyy-mm-dd, and toLocalDate() is
        // missing on Android.
        if (value instanceof java.sql.Date) {
            return value.toString();
        }
        if (value instanceof Date) {
            // Timestamp overrides toInstant() and keeps its nanoseconds, so micros survive.
            return MOMENT_FORMAT.format(((Date) value).toInstant());
        }
        return value;
    }

    // The copy runs before any encoder sees the value, so it needs its own bound: without one a
    // structure that holds itself overflows the stack.
    private static int nextLevel(int depth) {
        int level = depth + 1;
        if (level > JsonEncoder.DEFAULT_MAX_DEPTH) {
            throw new DiwanContractsJsonTooDeepException(JsonEncoder.DEFAULT_MAX_DEPTH, level);
        }
        return level;
    }

    // Accessors can lead from a model back to itself, which the walk's relation guard does not see,
    // so the level travels with the walk into the model's own values.
    private static Map<String, Object> modelMap(Model model, VisitPath path, int level) {
        int outer = path.valueDepth();
        path.valueDepth(level);
        try {
            return model.toMap(path);
        } finally {
            path.valueDepth(outer);
        }
    }

    private static Map<String, Object> copyMap(
            Map<?, ?> source, Supplier<ZoneId> zone, VisitPath path, int depth) {
        Map<String, Object> copy = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : source.entrySet()) {
            copy.put(String.valueOf(entry.getKey()), convert(entry.getValue(), zone, path, depth));
        }
        return copy;
    }

    private static List<Object> copyList(
            Collection<?> source, Supplier<ZoneId> zone, VisitPath path, int depth) {
        List<Object> copy = new ArrayList<>(source.size());
        for (Object element : source) {
            copy.add(convert(element, zone, path, depth));
        }
        return copy;
    }
}
