// --- about start ---
// desc: The root of every package error of diwan-database.
// outline: of
// --- about end ---
package org.aristonis.diwan.database.exception;

import java.util.Map;
import org.aristonis.diwan.contracts.error.DiwanException;
import org.aristonis.diwan.contracts.error.ErrorCode;
import org.aristonis.diwan.database.Internal;

/**
 * The root of every package error of diwan-database.
 *
 * <p>Catch {@link DiwanException} for every Diwan error, this class for the errors of the database
 * package, and {@link DiwanDatabaseDriverException} for driver failures. Each subclass carries one
 * {@link ErrorCode} of the {@code diwan.database} namespace, from {@link DiwanDatabaseErrorCode} or from
 * the enum of the module that raises it.
 */
public class DiwanDatabaseException extends DiwanException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates an exception without a cause.
     *
     * @param code the code that names the error
     * @param message the description, without row values or user data
     * @param context the values the code declares, keyed by name
     * @throws NullPointerException if an argument, a context key or a context value is {@code null}
     * @throws IllegalArgumentException if the context keys differ from the keys of {@code code}
     */
    protected DiwanDatabaseException(ErrorCode code, String message, Map<String, Object> context) {
        super(code, message, context);
    }

    /**
     * Creates an exception with a cause.
     *
     * @param code the code that names the error
     * @param message the description, without row values or user data
     * @param context the values the code declares, keyed by name
     * @param cause the failure that led to this one, or {@code null} for none
     * @throws NullPointerException if {@code code}, {@code message}, {@code context}, a context key or
     *     a context value is {@code null}
     * @throws IllegalArgumentException if the context keys differ from the keys of {@code code}
     */
    protected DiwanDatabaseException(
            ErrorCode code, String message, Map<String, Object> context, Throwable cause) {
        super(code, message, context, cause);
    }

    /**
     * Builds a package error for a code that has no subclass of its own.
     *
     * <p>The error factories of the library call this; application code catches the result as
     * {@code DiwanDatabaseException} and reads {@link #errorCode()}.
     *
     * @param code the code that names the error
     * @param message the description, without row values or user data
     * @param context the values the code declares, keyed by name
     * @return the error, ready to throw
     * @throws NullPointerException if an argument, a context key or a context value is {@code null}
     * @throws IllegalArgumentException if the context keys differ from the keys of {@code code}
     */
    @Internal
    public static DiwanDatabaseException of(ErrorCode code, String message, Map<String, Object> context) {
        return new DiwanDatabaseException(code, message, context);
    }

    /**
     * Builds a package error with the failure that caused it, for a code that has no subclass of its
     * own.
     *
     * @param code the code that names the error
     * @param message the description, without row values or user data
     * @param context the values the code declares, keyed by name
     * @param cause the failure that led to this one, or {@code null} for none
     * @return the error, ready to throw
     * @throws NullPointerException if {@code code}, {@code message}, {@code context}, a context key or
     *     a context value is {@code null}
     * @throws IllegalArgumentException if the context keys differ from the keys of {@code code}
     */
    @Internal
    public static DiwanDatabaseException of(
            ErrorCode code, String message, Map<String, Object> context, Throwable cause) {
        return new DiwanDatabaseException(code, message, context, cause);
    }
}
