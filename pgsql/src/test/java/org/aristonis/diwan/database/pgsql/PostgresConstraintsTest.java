// --- about start ---
// desc: Tests that the constraint name, table and column are read from the driver's structured
//   server error by reflection, and that a bad name or a failing driver gives empty details.
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.Arrays;
import org.aristonis.diwan.database.driver.ConstraintDetails;
import org.aristonis.diwan.database.exception.DriverException;
import org.aristonis.diwan.database.jdbc.JdbcFailures;
import org.junit.jupiter.api.Test;
import org.postgresql.util.PSQLException;
import org.postgresql.util.ServerErrorMessage;

class PostgresConstraintsTest {

    private static final int TOO_LONG = 129;

    /** Stands in for the driver's server error message. */
    public static class FakeServerError {
        private final String constraint;
        private final String table;
        private final String column;

        FakeServerError(String constraint, String table, String column) {
            this.constraint = constraint;
            this.table = table;
            this.column = column;
        }

        public String getConstraint() {
            return constraint;
        }

        public String getColumn() {
            return column;
        }

        public String getTable() {
            return table;
        }
    }

    /** Stands in for the driver's exception. */
    public static class FakeSqlException extends Exception {
        private static final long serialVersionUID = 1L;

        private final transient FakeServerError error;

        FakeSqlException(FakeServerError error) {
            this.error = error;
        }

        public FakeServerError getServerErrorMessage() {
            return error;
        }
    }

    /** An exception whose server error accessor fails. */
    public static class BrokenSqlException extends Exception {
        private static final long serialVersionUID = 1L;

        public Object getServerErrorMessage() {
            throw new IllegalStateException("no");
        }
    }

    private static FakeSqlException usersEmail() {
        return new FakeSqlException(new FakeServerError("users_email_unique", "users", "email"));
    }

    private static String repeat(char c, int count) {
        return new String(new char[count]).replace('\0', c);
    }

    private static PSQLException realServerError(String state, String constraint, String table, String column) {
        String wire = "SERROR\0C" + state + "\0Mfailed\0n" + constraint + "\0t" + table + "\0c" + column + "\0\0";
        return new PSQLException(new ServerErrorMessage(wire));
    }

    @Test
    void readsTheServerErrorByReflection() {
        ConstraintDetails details = PostgresConstraints.read(usersEmail(), false);

        assertEquals("users_email_unique", details.key().orElseThrow());
        assertEquals(Arrays.asList("email"), details.columns());
    }

    @Test
    void readsTheTableOnBothPaths() {
        assertEquals("users", PostgresConstraints.read(usersEmail(), false).table().orElseThrow());
        assertEquals("users", PostgresConstraints.read(usersEmail(), true).table().orElseThrow());
    }

    @Test
    void aUniqueViolationGivesTheKeyOnly() {
        ConstraintDetails details = PostgresConstraints.read(usersEmail(), true);

        assertEquals("users_email_unique", details.key().orElseThrow());
        assertTrue(details.columns().isEmpty());
    }

    @Test
    void reflectionFailureGivesNothing() {
        for (Throwable failure : new Throwable[] {new BrokenSqlException(), new Exception("plain"), null}) {
            ConstraintDetails details = PostgresConstraints.read(failure, false);

            assertFalse(details.key().isPresent());
            assertFalse(details.table().isPresent());
            assertTrue(details.columns().isEmpty());
        }
    }

    @Test
    void aFailingGetterGivesEmptyDetailsAndNeverThrows() {
        ConstraintDetails details = assertDoesNotThrow(() -> PostgresConstraints.read(new BrokenSqlException(), true));

        assertFalse(details.key().isPresent());
        assertTrue(details.columns().isEmpty());
    }

    @Test
    void aConstraintNameLongerThan128CharactersIsDropped() {
        FakeSqlException failure = new FakeSqlException(new FakeServerError(repeat('x', TOO_LONG), "users", "email"));

        ConstraintDetails details = PostgresConstraints.read(failure, false);

        assertFalse(details.key().isPresent());
        assertEquals("users", details.table().orElseThrow());
        assertEquals(Arrays.asList("email"), details.columns());
    }

    @Test
    void aNameOfExactly128CharactersIsKept() {
        String name = repeat('x', TOO_LONG - 1);
        FakeSqlException failure = new FakeSqlException(new FakeServerError(name, "users", "email"));

        assertEquals(name, PostgresConstraints.read(failure, false).key().orElseThrow());
    }

    @Test
    void aNameWithAControlCharacterIsDropped() {
        FakeSqlException failure = new FakeSqlException(
                new FakeServerError("bad\u0001name", "us\ners", "em\u0007ail"));

        ConstraintDetails details = PostgresConstraints.read(failure, false);

        assertFalse(details.key().isPresent());
        assertFalse(details.table().isPresent());
        assertTrue(details.columns().isEmpty());
    }

    @Test
    void aMissingNameGivesNothingForThatPart() {
        FakeSqlException failure = new FakeSqlException(new FakeServerError(null, "users", null));

        ConstraintDetails details = PostgresConstraints.read(failure, false);

        assertFalse(details.key().isPresent());
        assertEquals("users", details.table().orElseThrow());
        assertTrue(details.columns().isEmpty());
    }

    @Test
    void aFailureWithoutAServerErrorHasNoServerError() {
        assertFalse(PostgresConstraints.hasServerError(null));
        assertFalse(PostgresConstraints.hasServerError(new Exception("plain")));
        assertFalse(PostgresConstraints.hasServerError(new BrokenSqlException()));
        assertFalse(PostgresConstraints.hasServerError(new FakeSqlException(null)));
    }

    @Test
    void aFailureWithAServerErrorHasOne() {
        assertTrue(PostgresConstraints.hasServerError(usersEmail()));
    }

    @Test
    void theRealDriverErrorGivesItsUniqueKeyAndTable() {
        SQLException failure = realServerError("23505", "users_email_key", "users", "email");

        ConstraintDetails details = PostgresConstraints.read(failure, true);

        assertEquals("users_email_key", details.key().orElseThrow());
        assertEquals("users", details.table().orElseThrow());
        assertTrue(details.columns().isEmpty());
        assertTrue(PostgresConstraints.hasServerError(failure));
    }

    @Test
    void theTranslatedFailureCarriesTheDetailsOfTheRealDriverError() {
        SQLException failure = realServerError("23502", "none", "users", "email");

        DriverException translated = JdbcFailures.translate(failure, PostgresDialect.INSTANCE);

        assertEquals("users", translated.error().table().orElseThrow());
        assertEquals(Arrays.asList("email"), translated.error().columns());
    }
}
