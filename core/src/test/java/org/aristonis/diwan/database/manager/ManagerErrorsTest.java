// --- about start ---
// desc: Tests that each manager failure builds the matching error code, kind and message.
// --- about end ---
package org.aristonis.diwan.database.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.contracts.error.ErrorKind;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.Test;

class ManagerErrorsTest {

    private static void assertError(DiwanDatabaseException error, DiwanDatabaseErrorCode code, ErrorKind kind,
            Map<String, Object> context) {
        assertEquals(code, error.errorCode());
        assertEquals(kind, error.errorCode().kind());
        assertEquals(context, error.context());
        assertEquals("diwan.database." + code.name() + ": boom", error.getMessage());
    }

    @Test
    void noConnectorRegisteredBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("connection", "connection-value");
        DiwanDatabaseException error = ManagerErrors.noConnectorRegistered("boom", "connection-value");

        assertError(error, DiwanDatabaseErrorCode.NO_CONNECTOR_REGISTERED, ErrorKind.CONFIG, context);
    }

    @Test
    void managerClosedBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        DiwanDatabaseException error = ManagerErrors.managerClosed("boom");

        assertError(error, DiwanDatabaseErrorCode.MANAGER_CLOSED, ErrorKind.USAGE, context);
    }

    @Test
    void driverAlreadyRegisteredBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("driver", "driver-value");
        DiwanDatabaseException error = ManagerErrors.driverAlreadyRegistered("boom", "driver-value");

        assertError(error, DiwanDatabaseErrorCode.DRIVER_ALREADY_REGISTERED, ErrorKind.USAGE, context);
    }

    @Test
    void dataSourceAlreadyRegisteredBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("connection", "connection-value");
        DiwanDatabaseException error = ManagerErrors.dataSourceAlreadyRegistered("boom", "connection-value");

        assertError(error, DiwanDatabaseErrorCode.DATA_SOURCE_ALREADY_REGISTERED, ErrorKind.USAGE, context);
    }

    @Test
    void connectionRequestedWhileBuildingBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("connection", "connection-value");
        DiwanDatabaseException error = ManagerErrors.connectionRequestedWhileBuilding("boom", "connection-value");

        assertError(error, DiwanDatabaseErrorCode.CONNECTION_REQUESTED_WHILE_BUILDING, ErrorKind.USAGE, context);
    }

    @Test
    void dataSourceSupplierReturnedNullBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("connection", "connection-value");
        DiwanDatabaseException error = ManagerErrors.dataSourceSupplierReturnedNull("boom", "connection-value");

        assertError(error, DiwanDatabaseErrorCode.DATA_SOURCE_SUPPLIER_RETURNED_NULL, ErrorKind.CONFIG, context);
    }

    @Test
    void dataSourceCloseFailedWithCauseBuildsTheMatchingError() {
        Throwable cause = new RuntimeException("root");
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("connection", "connection-value");
        DiwanDatabaseException error = ManagerErrors.dataSourceCloseFailed("boom", "connection-value", cause);

        assertError(error, DiwanDatabaseErrorCode.DATA_SOURCE_CLOSE_FAILED, ErrorKind.ENVIRONMENT, context);
        assertSame(cause, error.getCause());
    }
}
