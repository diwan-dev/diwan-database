// --- about start ---
// desc: Tests the error code enum's naming, uniqueness, kinds and context keys.
// --- about end ---
package org.aristonis.diwan.database.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.aristonis.diwan.contracts.error.DiwanCoreErrorCode;
import org.aristonis.diwan.contracts.error.ErrorKind;
import org.aristonis.diwan.database.driver.DiwanErrorCodes;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.junit.jupiter.api.Test;

class DiwanDatabaseErrorCodeTest {

    private static final int CODE_COUNT = 276;
    private static final int DRIVER_CODE_COUNT = 8;

    @Test
    void codeIsNamespaceDotName() {
        for (DiwanDatabaseErrorCode code : DiwanDatabaseErrorCode.values()) {
            assertEquals("diwan.database", code.namespace());
            assertEquals(code.name(), code.caseName());
            assertEquals("diwan.database." + code.name(), code.code());
        }
        assertEquals(CODE_COUNT, DiwanDatabaseErrorCode.values().length);
    }

    @Test
    void noTwoConstantsShareACode() {
        Set<String> codes = new HashSet<>();
        for (DiwanDatabaseErrorCode code : DiwanDatabaseErrorCode.values()) {
            assertTrue(codes.add(code.code()), code.code());
        }
    }

    @Test
    void kindsMatchTheTable() {
        assertEquals(ErrorKind.CONFIG, DiwanDatabaseErrorCode.INVALID_CONFIG.kind());
        assertEquals(ErrorKind.ENVIRONMENT, DiwanDatabaseErrorCode.MIGRATION_FAILED.kind());
        assertEquals(ErrorKind.DATA, DiwanDatabaseErrorCode.MODEL_NOT_FOUND.kind());
        assertEquals(ErrorKind.USAGE, DiwanDatabaseErrorCode.CAST_FAILED.kind());
        assertEquals(ErrorKind.DATA, DiwanDatabaseErrorCode.CAST_DATA_UNREADABLE.kind());
        assertEquals(ErrorKind.DATA, DiwanDatabaseErrorCode.UNIQUE_VIOLATION.kind());
        assertEquals(ErrorKind.TRANSIENT, DiwanDatabaseErrorCode.CONCURRENCY_FAILURE.kind());
        assertEquals(ErrorKind.ENVIRONMENT, DiwanDatabaseErrorCode.COMMIT_OUTCOME_UNKNOWN.kind());
        assertEquals(ErrorKind.TRANSIENT, DiwanDatabaseErrorCode.CONNECTION_LOST.kind());
        assertEquals(ErrorKind.USAGE, DiwanDatabaseErrorCode.QUERY_CANCELLED.kind());
    }

    @Test
    void contextKeysKeepTheDeclaredOrder() {
        assertEquals(
                Arrays.asList("migration", "direction", "phase"),
                new ArrayList<>(DiwanDatabaseErrorCode.MIGRATION_FAILED.contextKeys()));
        assertEquals(
                Arrays.asList("table", "referencedTable", "rowCount"),
                new ArrayList<>(DiwanDatabaseErrorCode.FOREIGN_KEY_CHECK_FAILED.contextKeys()));
        assertEquals(
                Collections.singletonList("model"),
                new ArrayList<>(DiwanDatabaseErrorCode.INVALID_RELATION.contextKeys()));
        assertTrue(DiwanDatabaseErrorCode.UNIQUE_VIOLATION.contextKeys().isEmpty());
    }

    @Test
    void contextKeysCannotBeModified() {
        Set<String> keys = DiwanDatabaseErrorCode.MODEL_NOT_FOUND.contextKeys();

        assertThrows(UnsupportedOperationException.class, () -> keys.add("extra"));
    }

    @Test
    void driverCodeIsPresentExactlyForTheDriverConstants() {
        List<DiwanDatabaseErrorCode> withDriverCode = new ArrayList<>();
        for (DiwanDatabaseErrorCode code : DiwanDatabaseErrorCode.values()) {
            if (code.driverCode().isPresent()) {
                withDriverCode.add(code);
            }
        }

        assertEquals(
                Arrays.asList(
                        DiwanDatabaseErrorCode.UNIQUE_VIOLATION,
                        DiwanDatabaseErrorCode.FOREIGN_KEY_VIOLATION,
                        DiwanDatabaseErrorCode.CHECK_VIOLATION,
                        DiwanDatabaseErrorCode.NOT_NULL_VIOLATION,
                        DiwanDatabaseErrorCode.CONCURRENCY_FAILURE,
                        DiwanDatabaseErrorCode.COMMIT_OUTCOME_UNKNOWN,
                        DiwanDatabaseErrorCode.CONNECTION_LOST,
                        DiwanDatabaseErrorCode.QUERY_CANCELLED),
                withDriverCode);
        assertEquals("DWN-CST-0001", DiwanDatabaseErrorCode.UNIQUE_VIOLATION.driverCode().orElseThrow());
        assertEquals("DWN-QRY-0001", DiwanDatabaseErrorCode.QUERY_CANCELLED.driverCode().orElseThrow());
        assertFalse(DiwanDatabaseErrorCode.INVALID_CONFIG.driverCode().isPresent());
    }

    @Test
    void driverCodesEqualTheCodesOfDiwanErrorCodes() {
        Set<String> known = new HashSet<>();
        for (DriverFailureKind kind : DriverFailureKind.values()) {
            known.add(DiwanErrorCodes.codeOf(EnumSet.of(kind)));
        }
        known.remove(DiwanErrorCodes.UNKNOWN);
        known.remove(DiwanErrorCodes.LOCK_WAIT_RESERVED);

        Set<String> mapped = new HashSet<>();
        for (DiwanDatabaseErrorCode code : DiwanDatabaseErrorCode.values()) {
            code.driverCode().ifPresent(mapped::add);
        }

        assertEquals(DRIVER_CODE_COUNT, mapped.size());
        assertEquals(known, mapped);
    }

    @Test
    void everyDriverKindMapsToItsConstant() {
        for (DriverFailureKind kind : DriverFailureKind.values()) {
            DiwanError error = DiwanError.of(EnumSet.of(kind), null, Collections.emptyList());

            assertSame(
                    DiwanDatabaseErrorCode.forDriverCode(error.code()).orElseThrow(),
                    DiwanDatabaseErrorCode.driverCodeOf(error),
                    error.code());
            assertEquals(error.code(), DiwanDatabaseErrorCode.forDriverCode(error.code()).orElseThrow()
                    .driverCode().orElseThrow());
        }
    }

    @Test
    void unknownDriverCodeMapsToCoreUnknown() {
        DiwanError error = DiwanError.of(EnumSet.noneOf(DriverFailureKind.class), null, Collections.emptyList());

        assertEquals(DiwanErrorCodes.UNKNOWN, error.code());
        assertSame(DiwanCoreErrorCode.UNKNOWN, DiwanDatabaseErrorCode.driverCodeOf(error));
        assertFalse(DiwanDatabaseErrorCode.forDriverCode(DiwanErrorCodes.UNKNOWN).isPresent());
        assertFalse(DiwanDatabaseErrorCode.forDriverCode(DiwanErrorCodes.LOCK_WAIT_RESERVED).isPresent());
    }

    @Test
    void driverCodeOfRejectsNull() {
        assertThrows(NullPointerException.class, () -> DiwanDatabaseErrorCode.driverCodeOf(null));
    }
}
