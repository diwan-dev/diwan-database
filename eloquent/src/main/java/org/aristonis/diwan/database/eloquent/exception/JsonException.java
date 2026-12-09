// --- about start ---
// desc: Signals that text is not valid JSON or that a value cannot be written as JSON.
// --- about end ---
package org.aristonis.diwan.database.eloquent.exception;

import java.util.Collections;
import java.util.Objects;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;

/**
 * Signals that text is not valid JSON or that a value cannot be written as JSON.
 *
 * <p>Carries {@code diwan.database.JSON_DECODE_FAILED} (kind DATA) when text cannot be read, and
 * {@code diwan.database.JSON_ENCODE_FAILED} (kind USAGE) when a value cannot be written. The
 * context is empty. The message carries a position and a reason, or the class name of an
 * unsupported value. It never carries the input text or the value itself, so it is safe to log.
 */
public class JsonException extends DiwanDatabaseException {

    private static final long serialVersionUID = 2L;

    /**
     * Creates the exception.
     *
     * @param code {@code JSON_ENCODE_FAILED} or {@code JSON_DECODE_FAILED}
     * @param message the position and reason, never the input
     * @throws NullPointerException if {@code code} or {@code message} is null
     * @throws IllegalArgumentException if {@code code} is neither of the two JSON codes
     */
    public JsonException(DiwanDatabaseErrorCode code, String message) {
        super(checkCode(code), message, Collections.<String, Object>emptyMap());
    }

    private static DiwanDatabaseErrorCode checkCode(DiwanDatabaseErrorCode code) {
        Objects.requireNonNull(code, "code");
        if (code != DiwanDatabaseErrorCode.JSON_ENCODE_FAILED
                && code != DiwanDatabaseErrorCode.JSON_DECODE_FAILED) {
            throw new IllegalArgumentException(
                    "JsonException takes JSON_ENCODE_FAILED or JSON_DECODE_FAILED, got " + code);
        }
        return code;
    }
}
