// --- about start ---
// desc: Builds the errors that the connection manager reports.
// --- about end ---
package org.aristonis.diwan.database.manager;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;

/**
 * Builds the errors of the connection manager.
 *
 * <p>Every method returns the exception for the caller to throw. The message stays with the call
 * site; the code and the context keys come from {@link DiwanDatabaseErrorCode}.
 */
final class ManagerErrors {

    private ManagerErrors() {
    }

    /**
     * Builds the error for a connection whose driver has no registered connector.
     *
     * @param message the message, without row values or user data
     * @param connection the connection name
     * @return the error, ready to throw
     */
    static DiwanDatabaseException noConnectorRegistered(String message, String connection) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("connection", connection);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.NO_CONNECTOR_REGISTERED, message, context);
    }

    /**
     * Builds the error for a manager used after it was closed.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    static DiwanDatabaseException managerClosed(String message) {
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.MANAGER_CLOSED, message, Collections.emptyMap());
    }

    /**
     * Builds the error for a driver registered twice.
     *
     * @param message the message, without row values or user data
     * @param driver the driver name
     * @return the error, ready to throw
     */
    static DiwanDatabaseException driverAlreadyRegistered(String message, String driver) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("driver", driver);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.DRIVER_ALREADY_REGISTERED, message, context);
    }

    /**
     * Builds the error for a data source registered twice for one connection.
     *
     * @param message the message, without row values or user data
     * @param connection the connection name
     * @return the error, ready to throw
     */
    static DiwanDatabaseException dataSourceAlreadyRegistered(String message, String connection) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("connection", connection);
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.DATA_SOURCE_ALREADY_REGISTERED, message, context);
    }

    /**
     * Builds the error for a listener that asked for a connection while it was being built.
     *
     * @param message the message, without row values or user data
     * @param connection the connection name
     * @return the error, ready to throw
     */
    static DiwanDatabaseException connectionRequestedWhileBuilding(String message, String connection) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("connection", connection);
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.CONNECTION_REQUESTED_WHILE_BUILDING, message, context);
    }

    /**
     * Builds the error for a data source supplier that returned null.
     *
     * @param message the message, without row values or user data
     * @param connection the connection name
     * @return the error, ready to throw
     */
    static DiwanDatabaseException dataSourceSupplierReturnedNull(String message, String connection) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("connection", connection);
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.DATA_SOURCE_SUPPLIER_RETURNED_NULL, message, context);
    }

    /**
     * Builds the error for a data source that failed to close.
     *
     * @param message the message, without row values or user data
     * @param connection the connection name
     * @param cause the failure of the close
     * @return the error, ready to throw
     */
    static DiwanDatabaseException dataSourceCloseFailed(String message, String connection, Throwable cause) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("connection", connection);
        return DiwanDatabaseException.of(
                DiwanDatabaseErrorCode.DATA_SOURCE_CLOSE_FAILED, message, context, cause);
    }
}
