// --- about start ---
// desc: Signals that text is not valid JSON.
// --- about end ---
package org.aristonis.diwan.database.eloquent.exception;

import java.util.Collections;
import java.util.Objects;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;

/**
 * Signals that text is not valid JSON.
 *
 * <p>Carries {@code diwan.database.JSON_DECODE_FAILED} (kind DATA). The context is empty. The
 * message carries a position and a reason, never the input text, so it is safe to log. A value
 * that cannot be written fails with a
 * {@link org.aristonis.diwan.contracts.support.DiwanContractsJsonEncodingException} instead.
 */
public class JsonException extends DiwanDatabaseException {

    private static final long serialVersionUID = 2L;

    /**
     * Creates the exception.
     *
     * @param code {@code JSON_DECODE_FAILED}
     * @param message the position and reason, never the input
     * @throws NullPointerException if {@code code} or {@code message} is null
     * @throws IllegalArgumentException if {@code code} is any other code
     */
    public JsonException(EloquentErrorCode code, String message) {
        super(checkCode(code), message, Collections.<String, Object>emptyMap());
    }

    private static EloquentErrorCode checkCode(EloquentErrorCode code) {
        Objects.requireNonNull(code, "code");
        if (code != EloquentErrorCode.JSON_DECODE_FAILED) {
            throw new IllegalArgumentException(
                    "JsonException takes JSON_DECODE_FAILED, got " + code);
        }
        return code;
    }
}
