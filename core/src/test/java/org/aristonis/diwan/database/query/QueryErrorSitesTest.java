// --- about start ---
// desc: Tests query error sites that other tests reach only by accident.
// --- about end ---
package org.aristonis.diwan.database.query;

import static org.aristonis.diwan.database.query.ErrorAsserts.assertCode;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.EnumSet;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.driver.DriverCapability;
import org.aristonis.diwan.database.driver.DriverInfo;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.Test;

/** Error sites of the query package that other tests reach only by accident: factory, cursor and order checks. */
class QueryErrorSitesTest {

    private static Connection connectionTo(String databaseName) {
        return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                new Class<?>[] {Connection.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getDriverInfo")) {
                        return new DriverInfo(databaseName, "1", EnumSet.noneOf(DriverCapability.class));
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
    }

    @Test
    void aFactoryRefusesAConnectionToAnotherDatabase() {
        QueryFactory factory = new RecordingConnection().db();

        DiwanDatabaseException failure =
                assertCode(DiwanDatabaseErrorCode.DRIVER_MISMATCH, () -> factory.on(connectionTo("other")));

        assertEquals("recording", failure.context().get("expected"));
        assertEquals("other", failure.context().get("actual"));
    }

    @Test
    void aCursorWithNoParametersIsRefused() {
        assertCode(DiwanDatabaseErrorCode.EMPTY_CURSOR,
                () -> new Cursor(Collections.<String, Object>emptyMap(), true));
    }

    @Test
    void cursorPaginationNeedsAnOrderByAColumn() {
        Builder query = new RecordingConnection().db().table("users").orderByRaw("lower(name)");

        DiwanDatabaseException failure =
                assertCode(DiwanDatabaseErrorCode.CURSOR_ORDER_REQUIRED, () -> query.cursorPaginate(2));

        assertTrue(failure.getMessage().startsWith("diwan.database.CURSOR_ORDER_REQUIRED: "));
    }
}
