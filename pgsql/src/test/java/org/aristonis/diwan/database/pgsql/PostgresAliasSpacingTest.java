// --- about start ---
// desc: Tests how the PostgreSQL grammar reads a table alias, also with long runs of spaces.
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.lang.reflect.Proxy;
import java.time.Duration;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.query.Builder;
import org.junit.jupiter.api.Test;

class PostgresAliasSpacingTest {

    private static Builder table(String from) {
        Connection connection = (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(), new Class<?>[] {Connection.class},
                (proxy, method, args) -> {
                    if ("getTablePrefix".equals(method.getName())) {
                        return "";
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
        return PostgresQuery.of(connection).table(from);
    }

    @Test
    void theAliasIsReadThroughSpacesTabsAndAnyCase() {
        Builder query = table("users\t AS \tu").limit(1);

        assertEquals("delete from \"users\" as \"u\" where \"ctid\" in (select \"u\".\"ctid\""
                + " from \"users\" as \"u\" limit 1)", query.getGrammar().compileDelete(query));
    }

    @Test
    void aLongRunOfSpacesIsReadInLinearTime() {
        String name = "a" + " ".repeat(200_000) + "b";

        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
            Builder query = table(name).limit(1);
            query.getGrammar().compileDelete(query);
        });
    }
}
