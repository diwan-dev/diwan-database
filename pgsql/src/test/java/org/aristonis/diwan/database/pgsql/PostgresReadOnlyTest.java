// --- about start ---
// desc: Tests that a write in a read-only PostgreSQL transaction fails with the read-only kind.
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.exception.QueryException;
import org.aristonis.diwan.database.pgsql.fixtures.PostgresServer;
import org.junit.jupiter.api.Test;

/** The server refuses a write inside a read-only transaction with state 25006, and Diwan reports READ_ONLY. */
class PostgresReadOnlyTest {

    @Test
    void anInsertAfterSetTransactionReadOnlyGivesTheReadOnlyKind() {
        Connection db = PostgresServer.newDatabase();
        db.statement("create table read_only_rows (id int primary key)");

        QueryException failure = assertThrows(QueryException.class, () -> db.transaction(tx -> {
            tx.statement("set transaction read only");
            return tx.insert("insert into read_only_rows values (1)");
        }));

        assertEquals("25006", failure.sqlState().orElse(null));
        assertEquals("DWN-ACC-0001", failure.error().code());
    }
}
