// --- about start ---
// desc: Reports that a listener failed after its statement had already succeeded.
// --- about end ---
package org.aristonis.diwan.database.exception;

import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.database.Internal;

/**
 * Reports that a listener failed after its statement had already succeeded.
 *
 * <p>The statement's effects are not undone; inside a transaction the caller decides whether to
 * roll back. The {@linkplain #getCause() cause} is the first exception a listener threw, and any
 * later listener failures are suppressed onto it.
 *
 * <p>The code is {@code diwan.database.LISTENER_FAILED}, kind USAGE, with the context key
 * {@code causeType}, the class name of the cause.
 *
 * <p>Instances are immutable after construction and safe to share between threads.
 */
public final class ListenerFailedException extends DiwanDatabaseException {

    private static final long serialVersionUID = 2L;

    /**
     * Creates the exception.
     *
     * @param message the detail message, never {@code null}
     * @param cause the listener's exception, never {@code null}
     */
    @Internal
    public ListenerFailedException(String message, Throwable cause) {
        super(DiwanDatabaseErrorCode.LISTENER_FAILED, message, contextOf(cause), cause);
    }

    private static Map<String, Object> contextOf(Throwable cause) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("causeType", cause != null ? cause.getClass().getName() : ListenerFailedException.class.getName());
        return context;
    }
}
