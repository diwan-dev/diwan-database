// --- about start ---
// desc: Tests how PostgreSQL SQL states become failure kinds, codes and messages, reached by
//   product name through class-path discovery and directly on the dialect's translator.
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.EnumSet;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.aristonis.diwan.database.jdbc.JdbcFailures;
import org.aristonis.diwan.database.jdbc.spi.JdbcFailureTranslator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PostgresFailureTranslatorTest {

    private static final String PRODUCT = "PostgreSQL";

    private static DriverException translate(String state, int code) {
        return JdbcFailures.translate(new SQLException("raw text with secret@x", state, code), PRODUCT);
    }

    private static DriverException translateDirect(SQLException failure) {
        return JdbcFailures.translate(failure, PostgresDialect.INSTANCE);
    }

    @Test
    void theProductNameFindsThePostgresTranslatorOnTheClassPath() {
        assertTrue(translate("40P01", 0).isConcurrencyFailure());
        assertTrue(translate("55P03", 0).kinds().contains(DriverFailureKind.LOCK_WAIT_TIMEOUT));
    }

    @Test
    void theDialectTranslatorGivesTheSameKindsAsTheProductNameLookup() {
        for (String state : Arrays.asList("23505", "40001", "40P01", "55P03", "57014", "08006", "57P03")) {
            SQLException failure = new SQLException("raw", state, 0);

            assertEquals(JdbcFailures.translate(failure, PRODUCT).kinds(), translateDirect(failure).kinds(), state);
        }
    }

    @Test
    void recognisesAUniqueViolation() {
        assertTrue(translate("23505", 0).isUniqueViolation());
    }

    @Test
    void recognisesSerializationAndDeadlockAsConcurrencyFailures() {
        assertTrue(translate("40001", 0).isConcurrencyFailure());
        assertTrue(translate("40P01", 0).isConcurrencyFailure());
    }

    @Test
    void neverTreatsALostConnectionAsAConcurrencyFailure() {
        SQLException lost = new SQLException("connection reset", "08006", 0);
        lost.setNextException(new SQLException("deadlock", "40001", 1213));

        assertFalse(JdbcFailures.translate(lost, PRODUCT).isConcurrencyFailure());
    }

    @Test
    void findsTheStateDeeperInTheChain() {
        SQLException outer = new SQLException("batch failed", null, 0);
        outer.setNextException(new SQLException("dup", "23505", 0));

        assertTrue(JdbcFailures.translate(outer, PRODUCT).isUniqueViolation());
    }

    @Test
    void survivesAChainThatLoops() {
        SQLException first = new SQLException("a", "XX000", 0);
        SQLException second = new SQLException("b", "XX000", 0);
        first.setNextException(second);
        second.setNextException(first);

        assertFalse(JdbcFailures.translate(first, PRODUCT).isUniqueViolation());
    }

    @Test
    void buildsItsMessageFromCodesOnlyAndKeepsTheOriginalAsCause() {
        SQLException original = new SQLException("Key (email)=(secret@x) already exists", "23505", 0);

        DriverException failure = JdbcFailures.translate(original, PRODUCT);

        assertFalse(failure.getMessage().contains("secret@x"));
        assertTrue(failure.getMessage().contains("23505"));
        assertSame(original, failure.getCause());
        assertEquals("23505", failure.sqlState().orElseThrow());
    }

    @Test
    void vendorCodesAreNotReadOnPostgres() {
        assertFalse(translate("HY000", 1213).isConcurrencyFailure());
        assertFalse(translate("HY000", 5).kinds().contains(DriverFailureKind.LOCK_WAIT_TIMEOUT));
        assertFalse(translate("HY000", 3).kinds().contains(DriverFailureKind.ACCESS_DENIED));
        assertFalse(translate("HY000", 20).kinds().contains(DriverFailureKind.DATA_EXCEPTION));
        assertFalse(translate("HY000", 8).kinds().contains(DriverFailureKind.READ_ONLY));
    }

    @Test
    void mapsStatementCancelToCancelledOnly() {
        DriverException failure = translate("57014", 0);

        assertTrue(failure.kinds().contains(DriverFailureKind.CANCELLED));
        assertFalse(failure.kinds().contains(DriverFailureKind.CONCURRENCY));
        assertFalse(failure.kinds().contains(DriverFailureKind.CONNECTION_LOST));
    }

    @Test
    void mapsLockNotAvailableToLockWaitAndConcurrency() {
        DriverException failure = translate("55P03", 0);

        assertTrue(failure.kinds().contains(DriverFailureKind.CONCURRENCY));
        assertTrue(failure.kinds().contains(DriverFailureKind.LOCK_WAIT_TIMEOUT));
        assertFalse(failure.kinds().contains(DriverFailureKind.CANCELLED));
        assertFalse(failure.kinds().contains(DriverFailureKind.CONNECTION_LOST));
    }

    @Test
    void stateTablesGiveTheStableCodes() {
        assertEquals("DWN-TXN-0001", translate("40001", 0).error().code());
        assertEquals("DWN-QRY-0001", translate("57014", 0).error().code());
        assertEquals("DWN-CNX-0001", translate("08006", 0).error().code());
        assertEquals("DWN-CST-0003", translate("23514", 0).error().code());
        assertEquals("DWN-CST-0004", translate("23502", 0).error().code());
        assertEquals("DWN-UNK-0000", translate("42P01", 0).error().code());
    }

    @Test
    void lockNotAvailableMessageNamesTheKindsAndNoDatabaseText() {
        DriverException failure = translate("55P03", 0);

        assertEquals(EnumSet.of(DriverFailureKind.CONCURRENCY, DriverFailureKind.LOCK_WAIT_TIMEOUT), failure.kinds());
        assertEquals("DWN-TXN-0002", failure.error().code());
        assertEquals("diwan.database.LOCK_WAIT_TIMEOUT: Database failure (SQL state 55P03, vendor code 0):"
                + " concurrency, lock wait timeout [DWN-TXN-0002 lock wait timeout]", failure.getMessage());
        assertFalse(failure.getMessage().contains("secret@x"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"40001", "40P01"})
    void serializationAndDeadlockStatesStayConcurrencyOnly(String state) {
        DriverException failure = translate(state, 0);

        assertEquals(EnumSet.of(DriverFailureKind.CONCURRENCY), failure.kinds());
        assertEquals("DWN-TXN-0001", failure.error().code());
    }

    @Test
    void aLostConnectionRemovesTheLockWaitAndConcurrencyKinds() {
        SQLException lockWait = new SQLException("lock", "55P03", 0);
        lockWait.setNextException(new SQLException("reset", "08006", 0));

        DriverException failure = JdbcFailures.translate(lockWait, PRODUCT);

        assertTrue(failure.kinds().contains(DriverFailureKind.CONNECTION_LOST));
        assertFalse(failure.kinds().contains(DriverFailureKind.LOCK_WAIT_TIMEOUT));
        assertFalse(failure.kinds().contains(DriverFailureKind.CONCURRENCY));
        assertEquals("DWN-CNX-0001", failure.error().code());
    }

    @Test
    void messageTextIsNotASourceOfLockWait() {
        SQLException failure = new SQLException("canceling statement due to lock timeout", null, 0);

        assertFalse(JdbcFailures.translate(failure, PRODUCT).kinds().contains(DriverFailureKind.LOCK_WAIT_TIMEOUT));
    }

    @Test
    void aFailureWithoutAServerMessageIsNotFromTheServer() {
        assertFalse(JdbcFailures.translate(PostgresServerFailure.raised("22P02"), PRODUCT).isFromServer());
    }

    @Test
    void aFailureWithAServerMessageIsFromTheServer() {
        assertTrue(JdbcFailures.translate(PostgresServerFailure.answered("23505"), PRODUCT).isFromServer());
    }

    @Test
    void theDirectHookTellsAServerAnswerFromAClientSideFailure() {
        JdbcFailureTranslator translator = PostgresDialect.INSTANCE.failures();

        assertTrue(translator.isServerAnswer(PostgresServerFailure.answered("22001")));
        assertFalse(translator.isServerAnswer(PostgresServerFailure.raised("22001")));
        assertFalse(translator.isServerAnswer(new SQLException("plain", "22001")));
    }

    @Test
    void theDeadlockAndLockStatesAreConcurrencyOnlyWithAProductName() {
        for (String state : Arrays.asList("40P01", "55P03")) {
            SQLException failure = new SQLException("raw", state, 0);

            assertFalse(JdbcFailures.translate(failure, (String) null).isConcurrencyFailure(), state + " unknown name");
            assertTrue(JdbcFailures.translate(failure, PRODUCT).isConcurrencyFailure(), state + " known name");
        }
    }

    @Test
    void aMarkerMessageDoesNotOverrideADifferentSqlState() {
        SQLException failure = new SQLException(
                "[SQLITE_CONSTRAINT_UNIQUE] A UNIQUE constraint failed (UNIQUE constraint failed: t.a)", "23502", 19);

        DriverException byName = JdbcFailures.translate(failure, PRODUCT);
        DriverException direct = translateDirect(failure);

        for (DriverException translated : Arrays.asList(byName, direct)) {
            assertTrue(translated.kinds().contains(DriverFailureKind.NOT_NULL_VIOLATION));
            assertFalse(translated.kinds().contains(DriverFailureKind.UNIQUE_VIOLATION));
        }
    }
}
