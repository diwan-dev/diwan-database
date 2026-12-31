// --- about start ---
// desc: Holds the read, write and compare steps of a built-in cast that converts raw values.
// outline: name, get, set, serialize, compare, convert, same
// --- about end ---
package org.aristonis.diwan.database.eloquent.casts;

import java.util.Map;
import java.util.Objects;
import org.aristonis.diwan.database.eloquent.Model;
import org.aristonis.diwan.database.eloquent.exception.EloquentErrorCode;
import org.aristonis.diwan.database.eloquent.exception.InvalidCastException;

/**
 * A built-in cast that reads and compares through one conversion. Null is skipped; a failed
 * conversion compares as a change.
 *
 * @param <T> the converted type
 */
abstract class ConvertingCast<T> implements Cast<Object>, CastComparator, CastSerializer<Object> {

    private final String name;

    ConvertingCast(String name) {
        this.name = Objects.requireNonNull(name, "name");
    }

    String name() {
        return name;
    }

    @Override
    public Object get(Model model, String key, Object raw, Map<String, Object> attributes) {
        return raw == null ? null : convert(EloquentErrorCode.CAST_DATA_UNREADABLE, model, key, raw);
    }

    @Override
    public Object set(Model model, String key, Object value, Map<String, Object> attributes) {
        return value == null ? null : convert(EloquentErrorCode.CAST_FAILED, model, key, value);
    }

    @Override
    public Object serialize(Model model, String key, Object value, Map<String, Object> attributes) {
        return value;
    }

    @Override
    public boolean compare(Model model, String key, Object originalRaw, Object currentRaw) {
        if (originalRaw == null || currentRaw == null) {
            return originalRaw == currentRaw;
        }
        try {
            return same(convert(EloquentErrorCode.CAST_DATA_UNREADABLE, model, key, originalRaw),
                    convert(EloquentErrorCode.CAST_DATA_UNREADABLE, model, key, currentRaw));
        } catch (InvalidCastException e) {
            return false;
        }
    }

    // code is CAST_DATA_UNREADABLE for a stored value and CAST_FAILED for a caller's value.
    abstract T convert(EloquentErrorCode code, Model model, String key, Object raw);

    boolean same(T original, T current) {
        return original.equals(current);
    }
}
