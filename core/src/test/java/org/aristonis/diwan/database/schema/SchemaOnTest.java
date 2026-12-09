// --- about start ---
// desc: Tests rebinding a schema builder to a connection of another database kind.
// --- about end ---
package org.aristonis.diwan.database.schema;

import static org.aristonis.diwan.database.schema.ErrorAsserts.assertCode;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.EnumSet;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.driver.DriverCapability;
import org.aristonis.diwan.database.driver.DriverInfo;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.Test;

/** Rebinding a schema builder to a connection of another database kind. */
class SchemaOnTest {

    private static Connection connectionTo(String databaseName) {
        return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                new Class<?>[] {Connection.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "writeSide":
                            return proxy;
                        case "getDriverInfo":
                            return new DriverInfo(databaseName, "1", EnumSet.noneOf(DriverCapability.class));
                        default:
                            throw new UnsupportedOperationException(method.getName());
                    }
                });
    }

    @Test
    void onRefusesAConnectionToAnotherDatabase() {
        Schema schema = Schema.of(connectionTo("sqlite"), new SchemaTest.TestGrammar());
        Connection other = connectionTo("postgresql");

        DiwanDatabaseException failure = assertCode(DiwanDatabaseErrorCode.DRIVER_MISMATCH, () -> schema.on(other));

        assertEquals("sqlite", failure.context().get("expected"));
        assertEquals("postgresql", failure.context().get("actual"));
    }
}
