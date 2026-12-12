// --- about start ---
// desc: Tests that a statement PostgreSQL refuses inside a transaction fails with the
//   migration hint.
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.exception.QueryException;
import org.aristonis.diwan.database.pgsql.fixtures.PostgresServer;
import org.junit.jupiter.api.Test;

/** An index built concurrently cannot run in a transaction; the message names the migration switch. */
class PostgresConcurrentIndexHintTest {

    @Test
    void creatingAnIndexConcurrentlyInATransactionNamesWithinTransaction() {
        Connection db = PostgresServer.newDatabase();
        db.statement("create table hint_rows (id int primary key, name text)");

        QueryException failure = assertThrows(QueryException.class, () -> db.transaction(tx -> {
            tx.statement("create index concurrently hint_rows_name on hint_rows (name)");
            return null;
        }));

        assertTrue(failure.getMessage().contains("make withinTransaction() return false"), failure.getMessage());
    }
}
