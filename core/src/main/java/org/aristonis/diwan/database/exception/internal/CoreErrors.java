// --- about start ---
// desc: Builds the errors of the small core areas: seeding, configuration and stored values.
// outline: seederCycle, missingConfigKey, instantNotRepresentable, nonFiniteBinding,
//   configReadFailed, dateNotRepresentable
// --- about end ---
package org.aristonis.diwan.database.exception.internal;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;

/**
 * Builds the errors of the small core areas: seeding, configuration and stored values.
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
     * Builds the error for seeders that call each other in a cycle.
     *
     * @param message the description of the problem
     * @param seeder the seeder class name
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException seederCycle(String message, String seeder) {
        return build(DiwanDatabaseErrorCode.SEEDER_CYCLE, message, of("seeder", seeder), null);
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
}
