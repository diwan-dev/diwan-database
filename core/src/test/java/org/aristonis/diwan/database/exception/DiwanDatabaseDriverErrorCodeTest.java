// --- about start ---
// desc: Tests the driver error code enum's texts, kinds, DWN ids and its link to the DWN table.
// --- about end ---
package org.aristonis.diwan.database.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import org.aristonis.diwan.contracts.error.DiwanCoreErrorCode;
import org.aristonis.diwan.contracts.error.ErrorKind;
import org.aristonis.diwan.database.driver.DiwanErrorCodes;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.junit.jupiter.api.Test;

class DiwanDatabaseDriverErrorCodeTest {

    private static final int DRIVER_CODE_COUNT = 16;

    @Test
    void codeIsNamespaceDotName() {
        for (DiwanDatabaseDriverErrorCode code : DiwanDatabaseDriverErrorCode.values()) {
            assertEquals("diwan.database", code.namespace());
            assertEquals(code.name(), code.caseName());
            assertEquals("diwan.database." + code.name(), code.code());
            assertTrue(code.contextKeys().isEmpty());
        }
        assertEquals(DRIVER_CODE_COUNT, DiwanDatabaseDriverErrorCode.values().length);
    }

    @Test
    void codeTextsAreTheOnesTheDriverCodesAlwaysHad() {
        assertEquals("diwan.database.UNIQUE_VIOLATION", DiwanDatabaseDriverErrorCode.UNIQUE_VIOLATION.code());
        assertEquals(
                "diwan.database.FOREIGN_KEY_VIOLATION",
                DiwanDatabaseDriverErrorCode.FOREIGN_KEY_VIOLATION.code());
        assertEquals("diwan.database.CHECK_VIOLATION", DiwanDatabaseDriverErrorCode.CHECK_VIOLATION.code());
        assertEquals(
                "diwan.database.NOT_NULL_VIOLATION", DiwanDatabaseDriverErrorCode.NOT_NULL_VIOLATION.code());
        assertEquals(
                "diwan.database.CONCURRENCY_FAILURE", DiwanDatabaseDriverErrorCode.CONCURRENCY_FAILURE.code());
        assertEquals(
                "diwan.database.COMMIT_OUTCOME_UNKNOWN",
                DiwanDatabaseDriverErrorCode.COMMIT_OUTCOME_UNKNOWN.code());
        assertEquals("diwan.database.CONNECTION_LOST", DiwanDatabaseDriverErrorCode.CONNECTION_LOST.code());
        assertEquals("diwan.database.QUERY_CANCELLED", DiwanDatabaseDriverErrorCode.QUERY_CANCELLED.code());
        assertEquals("diwan.database.DATA_EXCEPTION", DiwanDatabaseDriverErrorCode.DATA_EXCEPTION.code());
        assertEquals("diwan.database.READ_ONLY", DiwanDatabaseDriverErrorCode.READ_ONLY.code());
        assertEquals(
                "diwan.database.INSUFFICIENT_RESOURCES",
                DiwanDatabaseDriverErrorCode.INSUFFICIENT_RESOURCES.code());
        assertEquals("diwan.database.LOCK_WAIT_TIMEOUT", DiwanDatabaseDriverErrorCode.LOCK_WAIT_TIMEOUT.code());
        assertEquals("diwan.database.ACCESS_DENIED", DiwanDatabaseDriverErrorCode.ACCESS_DENIED.code());
        assertEquals("diwan.database.IO_ERROR", DiwanDatabaseDriverErrorCode.IO_ERROR.code());
        assertEquals("diwan.database.CORRUPTION", DiwanDatabaseDriverErrorCode.CORRUPTION.code());
        assertEquals(
                "diwan.database.CONNECTION_UNAVAILABLE",
                DiwanDatabaseDriverErrorCode.CONNECTION_UNAVAILABLE.code());
    }

    @Test
    void kindsMatchTheTable() {
        assertEquals(ErrorKind.DATA, DiwanDatabaseDriverErrorCode.UNIQUE_VIOLATION.kind());
        assertEquals(ErrorKind.DATA, DiwanDatabaseDriverErrorCode.FOREIGN_KEY_VIOLATION.kind());
        assertEquals(ErrorKind.DATA, DiwanDatabaseDriverErrorCode.CHECK_VIOLATION.kind());
        assertEquals(ErrorKind.DATA, DiwanDatabaseDriverErrorCode.NOT_NULL_VIOLATION.kind());
        assertEquals(ErrorKind.TRANSIENT, DiwanDatabaseDriverErrorCode.CONCURRENCY_FAILURE.kind());
        assertEquals(ErrorKind.ENVIRONMENT, DiwanDatabaseDriverErrorCode.COMMIT_OUTCOME_UNKNOWN.kind());
        assertEquals(ErrorKind.TRANSIENT, DiwanDatabaseDriverErrorCode.CONNECTION_LOST.kind());
        assertEquals(ErrorKind.USAGE, DiwanDatabaseDriverErrorCode.QUERY_CANCELLED.kind());
        assertEquals(ErrorKind.DATA, DiwanDatabaseDriverErrorCode.DATA_EXCEPTION.kind());
        assertEquals(ErrorKind.ENVIRONMENT, DiwanDatabaseDriverErrorCode.READ_ONLY.kind());
        assertEquals(ErrorKind.ENVIRONMENT, DiwanDatabaseDriverErrorCode.INSUFFICIENT_RESOURCES.kind());
        assertEquals(ErrorKind.TRANSIENT, DiwanDatabaseDriverErrorCode.LOCK_WAIT_TIMEOUT.kind());
        assertEquals(ErrorKind.CONFIG, DiwanDatabaseDriverErrorCode.ACCESS_DENIED.kind());
        assertEquals(ErrorKind.ENVIRONMENT, DiwanDatabaseDriverErrorCode.IO_ERROR.kind());
        assertEquals(ErrorKind.ENVIRONMENT, DiwanDatabaseDriverErrorCode.CORRUPTION.kind());
        assertEquals(ErrorKind.TRANSIENT, DiwanDatabaseDriverErrorCode.CONNECTION_UNAVAILABLE.kind());
    }

    @Test
    void dwnCodeIsPinnedPerConstant() {
        assertEquals("DWN-CST-0001", DiwanDatabaseDriverErrorCode.UNIQUE_VIOLATION.dwnCode());
        assertEquals("DWN-CST-0002", DiwanDatabaseDriverErrorCode.FOREIGN_KEY_VIOLATION.dwnCode());
        assertEquals("DWN-CST-0003", DiwanDatabaseDriverErrorCode.CHECK_VIOLATION.dwnCode());
        assertEquals("DWN-CST-0004", DiwanDatabaseDriverErrorCode.NOT_NULL_VIOLATION.dwnCode());
        assertEquals("DWN-TXN-0001", DiwanDatabaseDriverErrorCode.CONCURRENCY_FAILURE.dwnCode());
        assertEquals("DWN-TXN-0003", DiwanDatabaseDriverErrorCode.COMMIT_OUTCOME_UNKNOWN.dwnCode());
        assertEquals("DWN-CNX-0001", DiwanDatabaseDriverErrorCode.CONNECTION_LOST.dwnCode());
        assertEquals("DWN-QRY-0001", DiwanDatabaseDriverErrorCode.QUERY_CANCELLED.dwnCode());
        assertEquals("DWN-DAT-0001", DiwanDatabaseDriverErrorCode.DATA_EXCEPTION.dwnCode());
        assertEquals("DWN-ACC-0001", DiwanDatabaseDriverErrorCode.READ_ONLY.dwnCode());
        assertEquals("DWN-RES-0001", DiwanDatabaseDriverErrorCode.INSUFFICIENT_RESOURCES.dwnCode());
        assertEquals("DWN-TXN-0002", DiwanDatabaseDriverErrorCode.LOCK_WAIT_TIMEOUT.dwnCode());
        assertEquals("DWN-ACC-0002", DiwanDatabaseDriverErrorCode.ACCESS_DENIED.dwnCode());
        assertEquals("DWN-STO-0001", DiwanDatabaseDriverErrorCode.IO_ERROR.dwnCode());
        assertEquals("DWN-STO-0002", DiwanDatabaseDriverErrorCode.CORRUPTION.dwnCode());
        assertEquals("DWN-CNX-0002", DiwanDatabaseDriverErrorCode.CONNECTION_UNAVAILABLE.dwnCode());
    }

    @Test
    void noTwoConstantsShareACodeOrADwnId() {
        Set<String> codes = new HashSet<>();
        Set<String> dwnIds = new HashSet<>();
        for (DiwanDatabaseDriverErrorCode code : DiwanDatabaseDriverErrorCode.values()) {
            assertTrue(codes.add(code.code()), code.code());
            assertTrue(dwnIds.add(code.dwnCode()), code.dwnCode());
        }
    }

    @Test
    void noCodeTextAndNoCaseNameIsInBothEnums() {
        Set<String> packageCodes = new HashSet<>();
        Set<String> packageNames = new HashSet<>();
        for (DiwanDatabaseErrorCode code : DiwanDatabaseErrorCode.values()) {
            packageCodes.add(code.code());
            packageNames.add(code.caseName());
        }

        for (DiwanDatabaseDriverErrorCode code : DiwanDatabaseDriverErrorCode.values()) {
            assertFalse(packageCodes.contains(code.code()), code.code());
            assertFalse(packageNames.contains(code.caseName()), code.caseName());
        }
    }

    @Test
    void everyDwnRowHasExactlyOneConstantAndTheReverse() {
        Set<String> rows = new HashSet<>();
        for (DriverFailureKind kind : DriverFailureKind.values()) {
            rows.add(DiwanErrorCodes.codeOf(EnumSet.of(kind)));
        }
        rows.remove(DiwanErrorCodes.UNKNOWN);

        Set<String> mapped = new HashSet<>();
        for (DiwanDatabaseDriverErrorCode code : DiwanDatabaseDriverErrorCode.values()) {
            mapped.add(code.dwnCode());
            assertTrue(DiwanErrorCodes.kindOf(code.dwnCode()).isPresent(), code.dwnCode());
        }

        assertEquals(DRIVER_CODE_COUNT, mapped.size());
        assertEquals(rows, mapped);
    }

    @Test
    void everyDriverKindMapsToItsConstant() {
        for (DriverFailureKind kind : DriverFailureKind.values()) {
            DiwanError error = DiwanError.of(EnumSet.of(kind), null, Collections.emptyList());

            DiwanDatabaseDriverErrorCode expected =
                    DiwanDatabaseDriverErrorCode.forDwnCode(error.code()).orElseThrow();
            assertSame(expected, DiwanDatabaseDriverErrorCode.driverCodeOf(error), error.code());
            assertEquals(error.code(), expected.dwnCode());
        }
    }

    @Test
    void unknownDwnIdMapsToCoreUnknown() {
        DiwanError error = DiwanError.of(EnumSet.noneOf(DriverFailureKind.class), null, Collections.emptyList());

        assertEquals(DiwanErrorCodes.UNKNOWN, error.code());
        assertSame(DiwanCoreErrorCode.UNKNOWN, DiwanDatabaseDriverErrorCode.driverCodeOf(error));
        assertFalse(DiwanDatabaseDriverErrorCode.forDwnCode(DiwanErrorCodes.UNKNOWN).isPresent());
    }

    @Test
    void lockWaitIdMapsToItsConstantAndUnknownTextToNone() {
        assertSame(DiwanDatabaseDriverErrorCode.LOCK_WAIT_TIMEOUT,
                DiwanDatabaseDriverErrorCode.forDwnCode("DWN-TXN-0002").orElseThrow());
        assertFalse(DiwanDatabaseDriverErrorCode.forDwnCode("not a code").isPresent());
    }

    @Test
    void driverCodeOfRejectsNull() {
        assertThrows(NullPointerException.class, () -> DiwanDatabaseDriverErrorCode.driverCodeOf(null));
    }

    @Test
    void contextKeysCannotBeModified() {
        Set<String> keys = DiwanDatabaseDriverErrorCode.UNIQUE_VIOLATION.contextKeys();

        assertThrows(UnsupportedOperationException.class, () -> keys.add("extra"));
    }
}
