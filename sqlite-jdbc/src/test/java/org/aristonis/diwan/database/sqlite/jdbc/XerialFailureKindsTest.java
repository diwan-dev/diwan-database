// --- about start ---
// desc: Tests the failure kinds, codes, data reasons and messages the xerial rules give for
//   SQLite result codes, on built and real driver failures, and that message text alone never
//   decides a kind.
// --- about end ---
package org.aristonis.diwan.database.sqlite.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Optional;
import org.aristonis.diwan.database.driver.DataReason;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.aristonis.diwan.database.jdbc.JdbcFailures;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.sqlite.SQLiteErrorCode;
import org.sqlite.SQLiteException;

class XerialFailureKindsTest {

    private static final String ACCESS_DENIED_CODE = "DWN-ACC-0002";
    private static final String CORRUPTION_CODE = "DWN-STO-0002";
    private static final String READ_ONLY_CODE = "DWN-ACC-0001";
    private static final String IO_ERROR_CODE = "DWN-STO-0001";
    private static final String RESOURCES_CODE = "DWN-RES-0001";
    private static final int EXTENDED_BYTE = 1 << 8;

    private static DriverException failure(String message, String state, int code) {
        return JdbcFailures.translate(new SQLException(message, state, code), XerialDialect.INSTANCE);
    }

    private static DriverException failure(int code) {
        return failure("raw text with secret@x", null, code);
    }

    private static boolean has(DriverException failure, DriverFailureKind kind) {
        return failure.kinds().contains(kind);
    }

    private static void assertKind(DriverFailureKind kind, int... codes) {
        for (int code : codes) {
            assertTrue(has(failure(code), kind), "code " + code);
        }
    }

    private static void assertNoKind(DriverFailureKind kind, int... codes) {
        for (int code : codes) {
            assertFalse(has(failure(code), kind), "code " + code);
        }
    }

    @Test
    void theUniqueViolationAndConcurrencyCodesAreRecognised() {
        assertTrue(failure(2067).isUniqueViolation());
        assertTrue(failure(5).isConcurrencyFailure());
        assertTrue(failure(6).isConcurrencyFailure());
        assertFalse(failure(1).isUniqueViolation());
    }

    @Test
    void theBareConstraintCodeReadsTheLeadTokenOfTheMessage() {
        assertTrue(failure("[SQLITE_CONSTRAINT_UNIQUE] A UNIQUE constraint failed", null, 19)
                .isUniqueViolation());
        assertFalse(failure("[SQLITE_CONSTRAINT_NOTNULL]", null, 19).isUniqueViolation());
    }

    @Test
    void checkAndNotNullAreReadFromTheLeadTokenWithTheirDetails() {
        DriverException check = failure(
                "[SQLITE_CONSTRAINT_CHECK] A CHECK constraint failed (CHECK constraint failed: positive)",
                null, 19);
        DriverException notNull = failure("[SQLITE_CONSTRAINT_NOTNULL] A NOT NULL constraint failed "
                + "(NOT NULL constraint failed: t.a)", null, 19);

        assertTrue(has(check, DriverFailureKind.CHECK_VIOLATION));
        assertEquals("positive", check.error().key().orElseThrow());
        assertTrue(has(notNull, DriverFailureKind.NOT_NULL_VIOLATION));
        assertEquals(Arrays.asList("a"), notNull.error().columns());
        assertTrue(notNull.getMessage().endsWith(" [DWN-CST-0004 not null violation (a)]"));
    }

    @Test
    void busyIsALockWaitAndConcurrencyWithItsMessage() {
        DriverException busy = failure(5);

        assertEquals(EnumSet.of(DriverFailureKind.CONCURRENCY, DriverFailureKind.LOCK_WAIT_TIMEOUT),
                busy.kinds());
        assertEquals("DWN-TXN-0002", busy.error().code());
        assertEquals("diwan.database.LOCK_WAIT_TIMEOUT: Database failure (SQL state unknown, vendor code 5):"
                + " concurrency, lock wait timeout, SQLITE_BUSY [DWN-TXN-0002 lock wait timeout]",
                busy.getMessage());
    }

    @Test
    void theBusyTimeoutExtendedCodeIsALockWaitAndConcurrency() {
        DriverException busy = failure(773);

        assertEquals(EnumSet.of(DriverFailureKind.CONCURRENCY, DriverFailureKind.LOCK_WAIT_TIMEOUT),
                busy.kinds());
        assertEquals("DWN-TXN-0002", busy.error().code());
        assertTrue(busy.isConcurrencyFailure());
    }

    private static void assertConcurrencyOnly(DriverException failure) {
        assertEquals(EnumSet.of(DriverFailureKind.CONCURRENCY), failure.kinds());
        assertEquals("DWN-TXN-0001", failure.error().code());
        assertTrue(failure.getMessage().startsWith("diwan.database.CONCURRENCY_FAILURE: "));
    }

    @ParameterizedTest
    @ValueSource(ints = {6, 262})
    void lockedCodesStayConcurrencyOnly(int code) {
        assertConcurrencyOnly(failure(code));
    }

    // The driver exception holds only the primary code as its vendor code.
    @ParameterizedTest
    @EnumSource(value = SQLiteErrorCode.class,
            names = {"SQLITE_BUSY_RECOVERY", "SQLITE_BUSY_SNAPSHOT", "SQLITE_LOCKED_SHAREDCACHE"})
    void anExtendedBusyCodeOfADriverExceptionIsNotALockWait(SQLiteErrorCode code) {
        SQLException busy = new SQLiteException("raw", code);

        assertConcurrencyOnly(JdbcFailures.translate(busy, XerialDialect.INSTANCE));
    }

    @Test
    void aDriverExceptionWithoutAKnownResultCodeIsReadFromItsVendorCode() {
        SQLException unknown = new SQLiteException("raw", SQLiteErrorCode.UNKNOWN_ERROR) {
            @Override
            public int getErrorCode() {
                return 5;
            }
        };

        assertTrue(has(JdbcFailures.translate(unknown, XerialDialect.INSTANCE),
                DriverFailureKind.LOCK_WAIT_TIMEOUT));
    }

    @Test
    void aWriteOnAStaleWalSnapshotIsNotALockWait(@TempDir Path folder) throws SQLException {
        String url = "jdbc:sqlite:" + folder.resolve("snapshot.db");
        try (Connection reader = DriverManager.getConnection(url);
                Connection writer = DriverManager.getConnection(url);
                Statement read = reader.createStatement();
                Statement write = writer.createStatement()) {
            read.execute("pragma journal_mode=wal");
            read.execute("create table t (n integer)");
            reader.setAutoCommit(false);
            read.executeQuery("select * from t").close();
            write.execute("insert into t values (1)");

            SQLException stale = assertThrows(SQLException.class,
                    () -> read.execute("insert into t values (2)"));

            assertConcurrencyOnly(JdbcFailures.translate(stale, XerialDialect.INSTANCE));
        }
    }

    @Test
    void theMessageHoldsNoDatabaseText() {
        DriverException failure = failure("database is locked, value secret-value-42", null, 5);

        assertFalse(failure.getMessage().contains("secret-value-42"));
        assertFalse(failure.getMessage().contains("database is locked"));
    }

    @Test
    void permAndAuthGiveTheAccessDeniedKindInPrimaryAndExtendedForm() {
        for (int code : new int[] {3, 23}) {
            assertTrue(has(failure(code), DriverFailureKind.ACCESS_DENIED), "code " + code);
            assertEquals(ACCESS_DENIED_CODE, failure(code).error().code());
        }
        assertKind(DriverFailureKind.ACCESS_DENIED, 3 | EXTENDED_BYTE, 23 | EXTENDED_BYTE);
        assertNoKind(DriverFailureKind.ACCESS_DENIED, 0, 1, 5, 8, 22, 24);
    }

    @Test
    void corruptAndNotADatabaseGiveTheCorruptionKindInPrimaryAndExtendedForm() {
        for (int code : new int[] {11, 26, 267, 523, 779}) {
            assertTrue(has(failure(code), DriverFailureKind.CORRUPTION), "code " + code);
            assertEquals(CORRUPTION_CODE, failure(code).error().code());
        }
        assertNoKind(DriverFailureKind.CORRUPTION, 0, 10, 12, 25, 27, 8202, 8458, 3082);
    }

    @Test
    void everyReadOnlyCodeGivesTheReadOnlyKindAndCode() {
        for (int code : new int[] {8, 264, 520, 776, 1032, 1288, 1544}) {
            assertTrue(has(failure(code), DriverFailureKind.READ_ONLY), "code " + code);
            assertEquals(READ_ONLY_CODE, failure(code).error().code());
        }
        assertNoKind(DriverFailureKind.READ_ONLY, 0, 5, 7, 9, 10, 19, 1033);
    }

    @ParameterizedTest
    @ValueSource(ints = {10, 266, 778, 3082, 8202, 8458})
    void diskFailuresAreIoErrorsInPrimaryAndExtendedForm(int code) {
        DriverException failure = failure(code);

        assertTrue(has(failure, DriverFailureKind.IO_ERROR));
        assertEquals(IO_ERROR_CODE, failure.error().code());
    }

    @Test
    void ioErrNomemStaysAnIoErrorAndNotAResourceFailure() {
        DriverException failure = failure(3082);

        assertTrue(has(failure, DriverFailureKind.IO_ERROR));
        assertFalse(has(failure, DriverFailureKind.INSUFFICIENT_RESOURCES));
        assertNoKind(DriverFailureKind.IO_ERROR, 0, 11, 13);
    }

    @ParameterizedTest
    @ValueSource(ints = {7, 13, 7 + 256, 13 + 256})
    void memoryAndDiskLimitsAreInsufficientResources(int code) {
        DriverException failure = failure(code);

        assertTrue(has(failure, DriverFailureKind.INSUFFICIENT_RESOURCES));
        assertEquals(RESOURCES_CODE, failure.error().code());
    }

    @Test
    void otherCodesAreNotResourceFailures() {
        assertNoKind(DriverFailureKind.INSUFFICIENT_RESOURCES, 0, 8, 3082);
    }

    @Test
    void tooBigAndMismatchGiveTheirDataReasons() {
        DriverException tooBig = failure(18);
        DriverException mismatch = failure(20);

        assertTrue(has(tooBig, DriverFailureKind.DATA_EXCEPTION));
        assertEquals("DWN-DAT-0001", tooBig.error().code());
        assertEquals(Optional.of(DataReason.VALUE_TOO_LONG), tooBig.dataReason());
        assertEquals(Optional.of(DataReason.INVALID_VALUE), mismatch.dataReason());
    }

    @Test
    void otherCodesAndSqlStatesAreNotDataExceptions() {
        for (DriverException other : new DriverException[] {failure(2067), failure(19), failure(0),
                failure("raw text", "22001", 0)}) {
            assertFalse(has(other, DriverFailureKind.DATA_EXCEPTION));
            assertTrue(other.dataReason().isEmpty());
        }
    }

    @Test
    void messageTextAloneGivesNoKind() {
        String[] texts = {"access permission denied: authorization denied", "database disk image is malformed",
            "file is not a database", "attempt to write a readonly database", "disk I/O error, could not write file",
            "database or disk is full, out of memory", "database is locked, lock timeout"};

        for (String text : texts) {
            assertTrue(failure(text, null, 0).kinds().isEmpty(), text);
        }
    }

    @Test
    void aSqlStateAlonePutsNoSqliteKindOnTheFailure() {
        assertFalse(has(failure("raw", "42501", 0), DriverFailureKind.ACCESS_DENIED));
        assertFalse(has(failure("raw", "XX001", 0), DriverFailureKind.CORRUPTION));
        assertFalse(has(failure("raw", "25006", 0), DriverFailureKind.READ_ONLY));
    }

    @Test
    void aClassZeroEightStateIsALostConnection() {
        assertEquals("DWN-CNX-0001", failure("raw", "08006", 0).error().code());
    }

    @Test
    void aLostConnectionIsNeverAConcurrencyFailure() {
        SQLException lost = new SQLException("connection reset", "08006", 0);
        lost.setNextException(new SQLException("deadlock", "40001", 1213));

        assertFalse(JdbcFailures.translate(lost, XerialDialect.INSTANCE).isConcurrencyFailure());
    }

    @Test
    void aStateFoundDeeperInTheChainIsReadAndALoopIsSurvived() {
        SQLException outer = new SQLException("batch failed", null, 0);
        outer.setNextException(new SQLException("lost", "08006", 0));
        SQLException first = new SQLException("a", "XX000", 0);
        SQLException second = new SQLException("b", "XX000", 0);
        first.setNextException(second);
        second.setNextException(first);

        assertTrue(JdbcFailures.translate(outer, XerialDialect.INSTANCE).kinds()
                .contains(DriverFailureKind.CONNECTION_LOST));
        assertFalse(JdbcFailures.translate(first, XerialDialect.INSTANCE).isUniqueViolation());
    }

    @Test
    void aFailureWithAServerStateIsFromTheServer() {
        assertTrue(failure("raw", "23505", 0).isFromServer());
    }

    @Test
    void messageTextEchoingAMarkerDoesNotOverrideTheCodeOrTheToken() {
        DriverException notNull = failure(
                "[SQLITE_ERROR] SQL error (no such column: NOT NULL constraint failed: t.a)", null, 1);
        DriverException check = failure(
                "[SQLITE_ERROR] SQL error (no such table: CHECK constraint failed: x)", null, 1);
        DriverException token = failure("[SQLITE_CONSTRAINT_UNIQUE] A UNIQUE constraint failed "
                + "(UNIQUE constraint failed: t.CHECK constraint failed)", null, 19);

        assertFalse(has(notNull, DriverFailureKind.NOT_NULL_VIOLATION));
        assertTrue(notNull.error().columns().isEmpty());
        assertFalse(has(check, DriverFailureKind.CHECK_VIOLATION));
        assertFalse(check.error().key().isPresent());
        assertEquals(EnumSet.of(DriverFailureKind.UNIQUE_VIOLATION), token.kinds());
    }

    @Test
    void anExactExtendedCodeDecidesWithoutText() {
        assertEquals(EnumSet.of(DriverFailureKind.CHECK_VIOLATION), failure("", null, 275).kinds());
        assertEquals(EnumSet.of(DriverFailureKind.NOT_NULL_VIOLATION),
                failure("other text", null, 1299).kinds());
        assertEquals(EnumSet.of(DriverFailureKind.CHECK_VIOLATION),
                failure("NOT NULL constraint failed: t.a", null, 275).kinds());
    }

    @Test
    void aBareConstraintCodeWithoutALeadTokenReadsTheTextOnlyAtItsStart() {
        DriverException start = failure("CHECK constraint failed: UNIQUE constraint failed", null, 19);
        DriverException echoed = failure("failed: UNIQUE constraint failed", null, 19);

        assertEquals(EnumSet.of(DriverFailureKind.CHECK_VIOLATION), start.kinds());
        assertTrue(echoed.kinds().isEmpty());
    }

    @Test
    void normalSqliteMessagesGiveTheirKindsAndDetails() {
        DriverException unique = failure(
                "[SQLITE_CONSTRAINT_UNIQUE] A UNIQUE constraint failed (UNIQUE constraint failed: u.email)",
                null, 19);
        DriverException foreign = failure("[SQLITE_CONSTRAINT_FOREIGNKEY] A foreign key constraint failed "
                + "(FOREIGN KEY constraint failed)", null, 19);

        assertTrue(has(unique, DriverFailureKind.UNIQUE_VIOLATION));
        assertEquals(Arrays.asList("email"), unique.error().columns());
        assertTrue(has(foreign, DriverFailureKind.FOREIGN_KEY_VIOLATION));
        assertTrue(foreign.error().columns().isEmpty());
    }

    @Test
    void theCodeNamesAreTheSqliteNames() {
        assertEquals(Optional.of("SQLITE_BUSY"), XerialDialect.INSTANCE.failures().codeName(517));
        assertEquals(Optional.empty(), XerialDialect.INSTANCE.failures().codeName(999999));
    }
}
