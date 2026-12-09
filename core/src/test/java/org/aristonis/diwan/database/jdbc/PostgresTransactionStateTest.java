// --- about start ---
// desc: Tests that a PostgreSQL SQL failure is translated with its kinds and kept as the cause.
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.junit.jupiter.api.Test;

/** How the reflective transaction-state read reports a driver that fails while it is asked. */
class PostgresTransactionStateTest {

    private static Connection failingWith(SQLException failure) {
        return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                new Class<?>[] {Connection.class}, (proxy, method, args) -> {
                    if (method.getName().equals("isWrapperFor")) {
                        throw failure;
                    }
                    return null;
                });
    }

    @Test
    void anSqlFailureIsTranslatedWithItsKindsAndKeptAsCause() {
        SQLException lost = new SQLException("connection closed", "08006");

        DriverException failure = assertThrows(DriverException.class,
                () -> PostgresTransactionState.isActive(failingWith(lost)));

        assertTrue(failure.kinds().contains(DriverFailureKind.CONNECTION_LOST), failure.kinds().toString());
        assertInstanceOf(SQLException.class, failure.getCause());
        assertEquals(lost, failure.getCause());
    }
}
