// --- about start ---
// desc: Builds the errors of the small core areas: locks, configuration and stored values.
// outline: missingConfigKey, instantNotRepresentable, nonFiniteBinding,
//   refuseNonFinite, configReadFailed, dateNotRepresentable, invalidLockWait,
//   migrationLockAlreadyHeld, migrationLockFailed, migrationLockTimeout
// --- about end ---
package org.aristonis.diwan.database.exception.internal;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;

/**
 * Builds the errors of the small core areas: locks, configuration and stored values.
 *
 * <p>Each method returns the error so the caller writes {@code throw CoreErrors.x(...)}.
 */
@Internal
public final class CoreErrors {

    private CoreErrors() {
    }

    private static DiwanDatabaseException build(DiwanDatabaseErrorCode code, String message,
            Map<String, Object> context, Throwable cause) {
        return DiwanDatabaseException.of(code, message, context, cause);
    }

    private static Map<String, Object> none() {
        return Collections.<String, Object>emptyMap();
    }

    private static Map<String, Object> of(String key, Object value) {
        Map<String, Object> context = new LinkedHashMap<String, Object>();
        context.put(key, value);
        return context;
    }


    /**
     * Builds the error for a required config key that is absent.
     *
     * @param message the description of the problem
     * @param key the config key
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException missingConfigKey(String message, String key) {
        return build(DiwanDatabaseErrorCode.MISSING_CONFIG_KEY, message, of("key", key), null);
    }

    /**
     * Builds the error for an instant that cannot be stored at microsecond precision.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException instantNotRepresentable(String message) {
        return build(DiwanDatabaseErrorCode.INSTANT_NOT_REPRESENTABLE, message, none(), null);
    }

    /**
     * Builds the error for a stored value that is not an instant.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException instantDataUnreadable(String message) {
        return build(DiwanDatabaseErrorCode.INSTANT_DATA_UNREADABLE, message, none(), null);
    }

    /**
     * Builds the error for a NaN or infinity bound as a value.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException nonFiniteBinding(String message) {
        return build(DiwanDatabaseErrorCode.NON_FINITE_BINDING, message, none(), null);
    }

    /**
     * Refuses a NaN or infinite {@code Double} or {@code Float}, which no database stores faithfully.
     *
     * @param value the bound value, may be {@code null}
     * @param position the binding's position, from 1, named in the message instead of the value
     * @throws DiwanDatabaseException with code {@code NON_FINITE_BINDING} if the value is a NaN or
     *     infinite {@code Double} or {@code Float}
     */
    public static void refuseNonFinite(Object value, int position) {
        boolean isNonFinite = value instanceof Double && !Double.isFinite((Double) value)
                || value instanceof Float && !Float.isFinite((Float) value);
        if (isNonFinite) {
            throw nonFiniteBinding("Binding " + position + " is not a finite number");
        }
    }

    /**
     * Builds the error for an instant that cannot be stored at microsecond precision, keeping the cause.
     *
     * @param message the description of the problem
     * @param cause the failure that led to this one
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException instantNotRepresentable(String message, Throwable cause) {
        return build(DiwanDatabaseErrorCode.INSTANT_NOT_REPRESENTABLE, message, none(), cause);
    }

    /**
     * Builds the error for a config file, stream or resource that could not be read.
     *
     * @param message the description of the problem
     * @param cause the failure that led to this one
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException configReadFailed(String message, Throwable cause) {
        return build(DiwanDatabaseErrorCode.CONFIG_READ_FAILED, message, none(), cause);
    }

    /**
     * Builds the error for a date outside the years 0000 to 9999.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException dateNotRepresentable(String message) {
        return build(DiwanDatabaseErrorCode.DATE_NOT_REPRESENTABLE, message, none(), null);
    }

    /**
     * Builds the error for a lock wait that is out of range.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidLockWait(String message) {
        return build(DiwanDatabaseErrorCode.INVALID_LOCK_WAIT, message, none(), null);
    }

    /**
     * Builds the error for a lock object that is already held.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException migrationLockAlreadyHeld(String message) {
        return build(DiwanDatabaseErrorCode.MIGRATION_LOCK_ALREADY_HELD, message, none(), null);
    }

    /**
     * Builds the error for a lock file that could not be taken.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException migrationLockFailed(String message) {
        return build(DiwanDatabaseErrorCode.MIGRATION_LOCK_FAILED, message, none(), null);
    }

    /**
     * Builds the error for a lock file that could not be taken.
     *
     * @param message the description of the problem
     * @param cause the failure that led to this one
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException migrationLockFailed(String message, Throwable cause) {
        return build(DiwanDatabaseErrorCode.MIGRATION_LOCK_FAILED, message, none(), cause);
    }

    /**
     * Builds the error for a wait for the lock that was interrupted.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException migrationLockInterrupted(String message) {
        return build(DiwanDatabaseErrorCode.MIGRATION_LOCK_INTERRUPTED, message, none(), null);
    }

    /**
     * Builds the error for a wait for the lock that was interrupted.
     *
     * @param message the description of the problem
     * @param cause the failure that led to this one
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException migrationLockInterrupted(String message, Throwable cause) {
        return build(DiwanDatabaseErrorCode.MIGRATION_LOCK_INTERRUPTED, message, none(), cause);
    }

    /**
     * Builds the error for a lock file that could not be released.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException migrationLockReleaseFailed(String message) {
        return build(DiwanDatabaseErrorCode.MIGRATION_LOCK_RELEASE_FAILED, message, none(), null);
    }

    /**
     * Builds the error for a lock file that could not be released.
     *
     * @param message the description of the problem
     * @param cause the failure that led to this one
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException migrationLockReleaseFailed(String message, Throwable cause) {
        return build(DiwanDatabaseErrorCode.MIGRATION_LOCK_RELEASE_FAILED, message, none(), cause);
    }

    /**
     * Builds the error for another process holding the lock past the wait.
     *
     * @param message the description of the problem
     * @param waitMillis the wait that ran out, in milliseconds
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException migrationLockTimeout(String message, long waitMillis) {
        return build(DiwanDatabaseErrorCode.MIGRATION_LOCK_TIMEOUT, message, of("waitMillis", waitMillis), null);
    }

    /**
     * Builds the error for a session that no longer held the advisory lock at release.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException migrationLockLost(String message) {
        return build(DiwanDatabaseErrorCode.MIGRATION_LOCK_LOST, message, none(), null);
    }

    /**
     * Builds the error for the hint that a pool may drop the lock session.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException migrationLockPoolHint(String message) {
        return build(DiwanDatabaseErrorCode.MIGRATION_LOCK_POOL_HINT, message, none(), null);
    }
}
