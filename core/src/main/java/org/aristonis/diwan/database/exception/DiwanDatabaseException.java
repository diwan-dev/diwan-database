package org.aristonis.diwan.database.exception;

import java.util.Map;
import org.aristonis.diwan.contracts.error.DiwanException;

/**
 * The root of every package error of diwan-database.
 *
 * <p>Catch {@link DiwanException} for every Diwan error, this class for the errors of the database
 * package, and {@link DiwanDatabaseDriverException} for driver failures. Each subclass carries one
 * {@link DiwanDatabaseErrorCode}.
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
    protected DiwanDatabaseException(DiwanDatabaseErrorCode code, String message, Map<String, Object> context) {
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
            DiwanDatabaseErrorCode code, String message, Map<String, Object> context, Throwable cause) {
        super(code, message, context, cause);
    }
}
