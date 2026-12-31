// --- about start ---
// desc: The root of every failure reported by a database driver.
// outline: error
// --- about end ---
package org.aristonis.diwan.database.exception;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.aristonis.diwan.contracts.error.DiwanCoreErrorCode;
import org.aristonis.diwan.contracts.error.DiwanException;

/**
 * The root of every failure reported by a database driver.
 *
 * <p>The code is the {@link DiwanDatabaseDriverErrorCode} that matches the {@link DiwanError} of the
 * failure, or {@code diwan.core.UNKNOWN} when the failure has no code of its own. The context is
 * empty, except for {@code diwan.core.UNKNOWN}, which holds the class name of the cause under
 * {@code causeType}. Catch {@link DiwanException} for every Diwan error and
 * {@link DiwanDatabaseException} for the other errors of the database package.
 */
public abstract class DiwanDatabaseDriverException extends DiwanException {

    private static final long serialVersionUID = 1L;

    private static final String CAUSE_TYPE_KEY = "causeType";

    /** The error that describes the failure. */
    private final DiwanError error;

    /**
     * Creates a driver failure.
     *
     * @param error the error that describes the failure
     * @param message the description, without row values or user data
     * @param cause the failure that led to this one, or {@code null} for none
     * @param causeType the class name of the cause, used only when the failure has no code of its own
     * @throws NullPointerException if {@code error} or {@code message} is {@code null}, or if
     *     {@code causeType} is {@code null} for a failure without a code of its own
     */
    DiwanDatabaseDriverException(DiwanError error, String message, Throwable cause, String causeType) {
        super(
                DiwanDatabaseDriverErrorCode.driverCodeOf(error),
                Objects.requireNonNull(message, "message"),
                contextOf(error, causeType),
                cause);
        this.error = error;
    }

    /**
     * Returns the error that describes the failure.
     *
     * @return the error, never {@code null}
     */
    public final DiwanError error() {
        return error;
    }

    private static Map<String, Object> contextOf(DiwanError error, String causeType) {
        if (DiwanDatabaseDriverErrorCode.driverCodeOf(error) != DiwanCoreErrorCode.UNKNOWN) {
            return Collections.emptyMap();
        }
        Map<String, Object> context = new LinkedHashMap<>();
        context.put(CAUSE_TYPE_KEY, Objects.requireNonNull(causeType, CAUSE_TYPE_KEY));
        return context;
    }
}
