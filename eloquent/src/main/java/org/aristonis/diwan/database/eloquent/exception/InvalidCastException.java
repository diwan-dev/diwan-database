// --- about start ---
// desc: Signals that a cast could not be parsed, applied or reversed for a model attribute.
// outline: getModelClass, getKey, getCastName
// --- about end ---
package org.aristonis.diwan.database.eloquent.exception;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;

/**
 * Signals that a cast could not be parsed, applied or reversed for a model attribute.
 *
 * <p>Carries one of two codes. {@code diwan.database.CAST_DATA_UNREADABLE} (kind DATA) names a
 * stored value the cast cannot read. {@code diwan.database.CAST_FAILED} (kind USAGE) names a bad
 * cast spec, an input of the wrong type, or a runtime failure inside a user cast. Both carry the
 * context keys {@code key} and {@code cast}; the model class stays on {@link #getModelClass()}
 * because it may be unknown. The message names the model class, the attribute key, the cast name
 * and the cause's type. It never carries attribute values or the cause's message, which may
 * contain them (ADR 0005). The cast name in the context is a cast spec, which never contains
 * attribute data.
 */
public class InvalidCastException extends DiwanDatabaseException {

    private static final long serialVersionUID = 2L;

    /** The model class, or null when not yet known. */
    private final transient Class<?> modelClass;

    /** The attribute key. */
    private final String key;

    /** The cast name or spec. */
    private final String castName;

    /**
     * Creates an exception with the code {@code CAST_FAILED} and without a cause.
     *
     * @param modelClass the model class, or null when not yet known
     * @param key the attribute key
     * @param castName the cast name or spec
     * @throws NullPointerException if {@code key} or {@code castName} is null
     */
    public InvalidCastException(Class<?> modelClass, String key, String castName) {
        this(DiwanDatabaseErrorCode.CAST_FAILED, modelClass, key, castName, null, null);
    }

    /**
     * Creates an exception with the code {@code CAST_FAILED} wrapping a cause.
     *
     * @param modelClass the model class, or null when not yet known
     * @param key the attribute key
     * @param castName the cast name or spec
     * @param cause the underlying failure, or null; only its type enters the message
     * @throws NullPointerException if {@code key} or {@code castName} is null
     */
    public InvalidCastException(Class<?> modelClass, String key, String castName, Throwable cause) {
        this(DiwanDatabaseErrorCode.CAST_FAILED, modelClass, key, castName, null, cause);
    }

    /**
     * Creates an exception with the code {@code CAST_FAILED} that states which rule the value broke.
     *
     * @param modelClass the model class, or null when not yet known
     * @param key the attribute key
     * @param castName the cast name or spec
     * @param reason a fixed sentence naming the rule broken, never the value; null for none
     * @param cause the underlying failure, or null; only its type enters the message
     * @throws NullPointerException if {@code key} or {@code castName} is null
     */
    public InvalidCastException(Class<?> modelClass, String key, String castName, String reason,
            Throwable cause) {
        this(DiwanDatabaseErrorCode.CAST_FAILED, modelClass, key, castName, reason, cause);
    }

    /**
     * Creates an exception with an explicit code and without a cause.
     *
     * @param code {@code CAST_FAILED} or {@code CAST_DATA_UNREADABLE}
     * @param modelClass the model class, or null when not yet known
     * @param key the attribute key
     * @param castName the cast name or spec
     * @throws NullPointerException if {@code code}, {@code key} or {@code castName} is null
     * @throws IllegalArgumentException if {@code code} is neither of the two cast codes
     */
    public InvalidCastException(DiwanDatabaseErrorCode code, Class<?> modelClass, String key,
            String castName) {
        this(code, modelClass, key, castName, null, null);
    }

    /**
     * Creates an exception with an explicit code wrapping a cause.
     *
     * @param code {@code CAST_FAILED} or {@code CAST_DATA_UNREADABLE}
     * @param modelClass the model class, or null when not yet known
     * @param key the attribute key
     * @param castName the cast name or spec
     * @param cause the underlying failure, or null; only its type enters the message
     * @throws NullPointerException if {@code code}, {@code key} or {@code castName} is null
     * @throws IllegalArgumentException if {@code code} is neither of the two cast codes
     */
    public InvalidCastException(DiwanDatabaseErrorCode code, Class<?> modelClass, String key,
            String castName, Throwable cause) {
        this(code, modelClass, key, castName, null, cause);
    }

    /**
     * Creates an exception with an explicit code that states which rule the value broke.
     *
     * @param code {@code CAST_FAILED} or {@code CAST_DATA_UNREADABLE}
     * @param modelClass the model class, or null when not yet known
     * @param key the attribute key
     * @param castName the cast name or spec
     * @param reason a fixed sentence naming the rule broken, never the value; null for none
     * @param cause the underlying failure, or null; only its type enters the message
     * @throws NullPointerException if {@code code}, {@code key} or {@code castName} is null
     * @throws IllegalArgumentException if {@code code} is neither of the two cast codes
     */
    public InvalidCastException(DiwanDatabaseErrorCode code, Class<?> modelClass, String key,
            String castName, String reason, Throwable cause) {
        super(checkCode(code),
                message(modelClass, Objects.requireNonNull(key, "key"),
                        Objects.requireNonNull(castName, "castName"), reason, cause),
                context(key, castName), cause);
        this.modelClass = modelClass;
        this.key = key;
        this.castName = castName;
    }

    private static DiwanDatabaseErrorCode checkCode(DiwanDatabaseErrorCode code) {
        Objects.requireNonNull(code, "code");
        if (code != DiwanDatabaseErrorCode.CAST_FAILED
                && code != DiwanDatabaseErrorCode.CAST_DATA_UNREADABLE) {
            throw new IllegalArgumentException(
                    "InvalidCastException takes CAST_FAILED or CAST_DATA_UNREADABLE, got " + code);
        }
        return code;
    }

    private static Map<String, Object> context(String key, String castName) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("key", key);
        context.put("cast", castName);
        return context;
    }

    private static String message(Class<?> modelClass, String key, String castName, String reason,
            Throwable cause) {
        String model = modelClass == null ? "unknown model" : modelClass.getName();
        String text = "Invalid cast [" + castName + "] for attribute [" + key + "] on [" + model + "]";
        if (reason != null) {
            return text + ": " + reason;
        }
        return cause == null ? text : text + ": " + cause.getClass().getName();
    }

    /**
     * Returns the model class.
     *
     * @return the model class, or null when not known
     */
    public Class<?> getModelClass() {
        return modelClass;
    }

    /**
     * Returns the attribute key.
     *
     * @return the attribute key
     */
    public String getKey() {
        return key;
    }

    /**
     * Returns the cast name.
     *
     * @return the cast name or spec
     */
    public String getCastName() {
        return castName;
    }
}
