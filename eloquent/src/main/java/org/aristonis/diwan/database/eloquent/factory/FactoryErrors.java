// --- about start ---
// desc: Builds the errors that the model factories throw.
// --- about end ---
package org.aristonis.diwan.database.eloquent.factory;

import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Builds the errors of the model factories.
 *
 * <p>Every method returns the exception, and the caller throws it.
 */
final class FactoryErrors {

    private FactoryErrors() {
    }

    /**
     * Builds the error for a factory save stopped by a hook or one that stored no row.
     *
     * @param message the description, without row values or user data
     * @param model the model class name
     * @return the error, ready to throw
     */
    static DiwanDatabaseException factorySaveFailed(String message, String model) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("model", model);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.FACTORY_SAVE_FAILED, message, context);
    }

    /**
     * Builds the error for a factory call that used a relation of the wrong kind.
     *
     * @param message the description, without row values or user data
     * @param model the model class name
     * @param relation the relation name
     * @return the error, ready to throw
     */
    static DiwanDatabaseException relationTypeMismatch(String message, String model, String relation) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("model", model);
        context.put("relation", relation);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.RELATION_TYPE_MISMATCH, message, context);
    }

    /**
     * Builds the error for raw() used where a related model must be created.
     *
     * @param message the description, without row values or user data
     * @return the error, ready to throw
     */
    static DiwanDatabaseException rawCannotCreateRelated(String message) {
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.RAW_CANNOT_CREATE_RELATED, message, new LinkedHashMap<>());
    }

    /**
     * Builds the error for an attribute value function that did not accept the attribute map.
     *
     * @param message the description, without row values or user data
     * @param model the model class name
     * @param attribute the attribute name
     * @param cause the failure from the value function, or {@code null} for none
     * @return the error, ready to throw
     */
    static DiwanDatabaseException invalidFactoryAttribute(
            String message, String model, String attribute, Throwable cause) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("model", model);
        context.put("attribute", attribute);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.INVALID_FACTORY_ATTRIBUTE, message, context, cause);
    }

    /**
     * Builds the error for factories that create each other beyond the depth limit.
     *
     * @param message the description, without row values or user data
     * @param limit the depth limit
     * @return the error, ready to throw
     */
    static DiwanDatabaseException factoryRecursionLimit(String message, Integer limit) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("limit", limit);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.FACTORY_RECURSION_LIMIT, message, context);
    }

    /**
     * Builds the error for a factory helper given an empty list or sequence.
     *
     * @param message the description, without row values or user data
     * @return the error, ready to throw
     */
    static DiwanDatabaseException emptyFactoryInput(String message) {
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.EMPTY_FACTORY_INPUT, message, new LinkedHashMap<>());
    }

    /**
     * Builds the error for a crossJoin result larger than the largest sequence.
     *
     * @param message the description, without row values or user data
     * @param cause the arithmetic failure that showed the overflow, or {@code null} for none
     * @return the error, ready to throw
     */
    static DiwanDatabaseException sequenceTooLarge(String message, Throwable cause) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.SEQUENCE_TOO_LARGE, message, new LinkedHashMap<>(), cause);
    }
}
