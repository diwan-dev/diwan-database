// --- about start ---
// desc: Builds the cast-layer errors, one factory method per error code.
// outline: invalidCastDefinition, castHookMissing, castNotResolved, invalidBinaryId,
//   valueNotConvertible, invalidCastColumns
// --- about end ---
package org.aristonis.diwan.database.eloquent.exception.internal;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;

/**
 * Builds the errors of the cast layer, one method per error code.
 *
 * <p>Each method returns the exception and the caller throws it, so the compiler sees the throw.
 * The message text is the caller's; the code adds its own prefix. The cast failures that name a
 * model, a key and a cast stay with {@code InvalidCastException}.
 *
 * @apiNote Internal support for the cast layer and the model layers, public only so that those
 *     packages can reach it. It is not a stable API and may change in any release.
 */
@Internal
public final class CastErrors {

    private CastErrors() {
    }

    /**
     * Builds the error for a cast spec, factory argument or enum that is not valid.
     *
     * @param message the description, without attribute values
     * @return the error with the code {@code INVALID_CAST_DEFINITION}
     */
    public static DiwanDatabaseException invalidCastDefinition(String message) {
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.INVALID_CAST_DEFINITION, message,
                Collections.<String, Object>emptyMap());
    }

    /**
     * Builds the error for a cast spec, factory argument or enum that is not valid, with its cause.
     *
     * @param message the description, without attribute values
     * @param cause the failure that led to this one, or {@code null} for none
     * @return the error with the code {@code INVALID_CAST_DEFINITION}
     */
    public static DiwanDatabaseException invalidCastDefinition(String message, Throwable cause) {
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.INVALID_CAST_DEFINITION, message,
                Collections.<String, Object>emptyMap(), cause);
    }

    /**
     * Builds the error for a model that supplies no encrypter or hasher the cast needs.
     *
     * @param message the description
     * @param key the attribute key
     * @param cast the cast name or spec
     * @return the error with the code {@code CAST_HOOK_MISSING}
     */
    public static DiwanDatabaseException castHookMissing(String message, String key, String cast) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("key", key);
        context.put("cast", cast);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.CAST_HOOK_MISSING, message, context);
    }

    /**
     * Builds the error for an unresolved cast spec used before it was resolved.
     *
     * @param message the description
     * @return the error with the code {@code CAST_NOT_RESOLVED}
     */
    public static DiwanDatabaseException castNotResolved(String message) {
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.CAST_NOT_RESOLVED, message,
                Collections.<String, Object>emptyMap());
    }

    /**
     * Builds the error for a UUID or ULID that is null, malformed or of the wrong size.
     *
     * @param message the description
     * @return the error with the code {@code INVALID_BINARY_ID}
     */
    public static DiwanDatabaseException invalidBinaryId(String message) {
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.INVALID_BINARY_ID, message,
                Collections.<String, Object>emptyMap());
    }

    /**
     * Builds the error for a raw value that cannot be read as a number, boolean or moment.
     *
     * @param message the description, naming the value's type and never the value
     * @return the error with the code {@code VALUE_NOT_CONVERTIBLE}
     */
    public static DiwanDatabaseException valueNotConvertible(String message) {
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.VALUE_NOT_CONVERTIBLE, message,
                Collections.<String, Object>emptyMap());
    }

    /**
     * Builds the error for a raw value that cannot be read as a number, boolean or moment, with its
     * cause.
     *
     * @param message the description, naming the value's type and never the value
     * @param cause the failure that led to this one, or {@code null} for none
     * @return the error with the code {@code VALUE_NOT_CONVERTIBLE}
     */
    public static DiwanDatabaseException valueNotConvertible(String message, Throwable cause) {
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.VALUE_NOT_CONVERTIBLE, message,
                Collections.<String, Object>emptyMap(), cause);
    }

    /**
     * Builds the error for a column map that is empty or names an empty column.
     *
     * @param message the description
     * @return the error with the code {@code INVALID_CAST_COLUMNS}
     */
    public static DiwanDatabaseException invalidCastColumns(String message) {
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.INVALID_CAST_COLUMNS, message,
                Collections.<String, Object>emptyMap());
    }
}
