// --- about start ---
// desc: Tests that a checked exception leaves no PostgreSQL session idle in a transaction.
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.pgsql.fixtures.PostgresServer;
import org.junit.jupiter.api.Test;

/** A checked exception out of a callback ends the transaction on the server. */
class PostgresCheckedFailureTest {

    private final IOException checked = new IOException("disk");

    @Test
    void noSessionStaysIdleInTransaction() {
        Connection db = PostgresServer.newDatabase();
        db.statement("create table notes (body text)");

        IOException thrown = assertThrows(IOException.class, () -> db.transaction(tx -> {
            tx.statement("insert into notes values ('lost')");
            return sneakyThrow(checked);
        }));

        assertSame(checked, thrown);
        assertEquals(0, count(db, "select count(*) from pg_stat_activity where datname ="
                + " current_database() and state like 'idle in transaction%'"));
        assertEquals(0, count(db, "select count(*) from notes"));
    }

    private static int count(Connection db, String sql) {
        return ((Number) db.scalar(sql).orElseThrow()).intValue();
    }

    private static <T> T sneakyThrow(Throwable failure) {
        return PostgresCheckedFailureTest.<RuntimeException, T>throwAs(failure);
    }

    @SuppressWarnings("unchecked")
    private static <E extends Throwable, T> T throwAs(Throwable failure) throws E {
        throw (E) failure;
    }
}
