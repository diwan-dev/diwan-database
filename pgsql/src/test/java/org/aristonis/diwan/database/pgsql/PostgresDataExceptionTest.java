// --- about start ---
// desc: Tests the Diwan error and reason that PostgreSQL data exceptions raise on a live server.
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.driver.DataReason;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.aristonis.diwan.database.exception.QueryException;
import org.aristonis.diwan.database.pgsql.fixtures.PostgresServer;
import org.junit.jupiter.api.Test;

class PostgresDataExceptionTest {

    private static void assertData(QueryException failure, DataReason reason) {
        DriverException driver = (DriverException) failure.getCause();
        assertTrue(driver.kinds().contains(DriverFailureKind.DATA_EXCEPTION));
        assertEquals("DWN-DAT-0001", driver.error().code());
        assertEquals(Optional.of(reason), driver.dataReason());
        assertEquals(Optional.of(reason), failure.dataReason());
    }

    @Test
    void aValueThatIsTooLongIsRefused() {
        Connection db = PostgresServer.newDatabase();
        db.statement("create table names (name varchar(3))");

        QueryException failure = assertThrows(QueryException.class,
                () -> db.insert("insert into names (name) values (?)", "abcdef"));

        assertData(failure, DataReason.VALUE_TOO_LONG);
    }

    @Test
    void aDivisionByZeroIsRefused() {
        Connection db = PostgresServer.newDatabase();

        QueryException failure = assertThrows(QueryException.class, () -> db.select("select 1 / 0"));

        assertData(failure, DataReason.DIVISION_BY_ZERO);
    }

    @Test
    void aNumericOverflowIsRefused() {
        Connection db = PostgresServer.newDatabase();
        db.statement("create table amounts (amount numeric(3,0))");

        QueryException failure = assertThrows(QueryException.class,
                () -> db.insert("insert into amounts (amount) values (?)", 12345));

        assertData(failure, DataReason.NUMERIC_OVERFLOW);
    }
}
