// --- about start ---
// desc: Tests that an insert returning no row or the wrong column is refused.
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.Row;
import org.aristonis.diwan.database.Rows;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.query.Builder;
import org.junit.jupiter.api.Test;

class PostgresProcessorTest {

    private static final String INSERT = "insert into \"t\" (\"a\") values (?) returning \"id\"";

    private static Builder queryReturning(Optional<Row> answer) {
        Connection connection = (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                new Class<?>[] {Connection.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getTablePrefix":
                            return "";
                        case "selectOne":
                            return answer;
                        case "hashCode":
                            return System.identityHashCode(proxy);
                        case "equals":
                            return proxy == args[0];
                        case "toString":
                            return "stub connection";
                        default:
                            throw new UnsupportedOperationException(method.getName());
                    }
                });
        return PostgresQuery.of(connection).table("t");
    }

    @Test
    void anInsertThatReturnsNoRowIsRefused() {
        Builder query = queryReturning(Optional.empty());

        DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                () -> new PostgresProcessor().processInsertGetId(query, INSERT, List.of(1), "id"));

        assertEquals(DiwanDatabaseErrorCode.INSERT_RETURNING_MISSING, error.errorCode());
        assertTrue(error.getMessage().contains("no row"), error.getMessage());
    }

    @Test
    void anInsertThatReturnsAnotherColumnIsRefused() {
        Row other = Rows.of(List.<Map<String, Object>>of(Map.of("other", 7L))).iterator().next();
        Builder query = queryReturning(Optional.of(other));

        DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                () -> new PostgresProcessor().processInsertGetId(query, INSERT, List.of(1), "id"));

        assertEquals(DiwanDatabaseErrorCode.INSERT_RETURNING_MISSING, error.errorCode());
        assertTrue(error.getMessage().contains("id"), error.getMessage());
    }
}
