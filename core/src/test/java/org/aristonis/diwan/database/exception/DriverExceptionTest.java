// --- about start ---
// desc: Tests the driver exception's SQL state, vendor code, failure kinds and cause.
// --- about end ---
package org.aristonis.diwan.database.exception;

import org.aristonis.diwan.database.driver.DataReason;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DriverExceptionTest {

    @Test
    void carriesSqlStateVendorCodeAndCause() {
        Exception cause = new Exception("socket closed");

        DriverException failure = new DriverException(
                "insert failed", "23505", 1062, cause, EnumSet.noneOf(DriverFailureKind.class));

        assertEquals("diwan.core.UNKNOWN: insert failed", failure.getMessage());
        assertEquals("23505", failure.sqlState().orElseThrow());
        assertEquals(1062, failure.vendorCode());
        assertSame(cause, failure.getCause());
    }

    @Test
    void reportsNoSqlStateWhenTheDriverGaveNone() {
        DriverException failure = new DriverException(
                "busy", null, 5, null, EnumSet.noneOf(DriverFailureKind.class));

        assertFalse(failure.sqlState().isPresent());
    }

    @Test
    void flagsAUniqueViolation() {
        DriverException failure = new DriverException(
                "duplicate", "23505", 0, null, EnumSet.of(DriverFailureKind.UNIQUE_VIOLATION));

        assertTrue(failure.isUniqueViolation());
        assertFalse(failure.isConcurrencyFailure());
    }

    @Test
    void flagsAConcurrencyFailure() {
        DriverException failure = new DriverException(
                "deadlock", "40001", 0, null, EnumSet.of(DriverFailureKind.CONCURRENCY));

        assertTrue(failure.isConcurrencyFailure());
        assertFalse(failure.isUniqueViolation());
    }

    @Test
    void keepsItsOwnCopyOfTheKinds() {
        EnumSet<DriverFailureKind> kinds = EnumSet.of(DriverFailureKind.CONCURRENCY);
        DriverException failure = new DriverException("deadlock", "40001", 0, null, kinds);

        kinds.clear();

        assertTrue(failure.isConcurrencyFailure());
    }

    @Test
    void refusesNullKinds() {
        assertThrows(NullPointerException.class, () -> new DriverException("x", null, 0, null, null));
    }

    @Test
    void canBeCaughtAsAnUncheckedException() {
        RuntimeException caught = assertThrows(RuntimeException.class, () -> {
            throw new DriverException("x", Collections.<DriverFailureKind>emptySet(), null);
        });

        assertTrue(caught instanceof DriverException);
    }

    @Test
    void acceptsAnEmptySetThatIsNotAnEnumSet() {
        DriverException failure = new DriverException("x", null, 0, null, new HashSet<DriverFailureKind>());

        assertTrue(failure.kinds().isEmpty());
    }

    @Test
    void exposesItsKindsAsAnUnmodifiableSet() {
        DriverException failure = new DriverException(
                "deadlock", "40001", 0, null, EnumSet.of(DriverFailureKind.CONCURRENCY));

        assertEquals(EnumSet.of(DriverFailureKind.CONCURRENCY), failure.kinds());
        assertThrows(UnsupportedOperationException.class,
                () -> failure.kinds().add(DriverFailureKind.UNIQUE_VIOLATION));
    }

    @Test
    void offersAShortConstructorForFailuresWithoutCodes() {
        Exception cause = new Exception("io");

        DriverException failure = new DriverException(
                "duplicate column label: id", EnumSet.noneOf(DriverFailureKind.class), cause);

        assertFalse(failure.sqlState().isPresent());
        assertEquals(0, failure.vendorCode());
        assertSame(cause, failure.getCause());
    }

    @Test
    void survivesSerialization() throws Exception {
        DriverException original = new DriverException(
                "dup", "23505", 1062, null, EnumSet.of(DriverFailureKind.UNIQUE_VIOLATION));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeObject(original);
        }

        DriverException copy;
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            copy = (DriverException) in.readObject();
        }

        assertEquals("23505", copy.sqlState().orElseThrow());
        assertEquals(1062, copy.vendorCode());
        assertTrue(copy.isUniqueViolation());
        assertEquals(original.kinds(), copy.kinds());
    }

    @Test
    void refusesANullKind() {
        Set<DriverFailureKind> withNull = new HashSet<>();
        withNull.add(null);

        assertThrows(NullPointerException.class, () -> new DriverException("x", null, 0, null, withNull));
    }

    @Test
    void aNullMessageBecomesTheFixedText() {
        DriverException failure = new DriverException(
                null, "23505", 0, null, EnumSet.of(DriverFailureKind.UNIQUE_VIOLATION));

        assertEquals("diwan.database.UNIQUE_VIOLATION: Database failure", failure.getMessage());
        assertEquals("Database failure", failure.detail());
    }

    @Test
    void detailIsTheMessageWithoutTheCodePrefix() {
        DriverException failure = new DriverException(
                "insert failed", "23505", 0, null, EnumSet.noneOf(DriverFailureKind.class));

        assertEquals("insert failed", failure.detail());
    }

    @Test
    void aUniqueViolationCarriesItsDriverCodeAndNoContext() {
        DriverException failure = new DriverException(
                "dup", "23505", 0, null, EnumSet.of(DriverFailureKind.UNIQUE_VIOLATION));

        assertEquals(DiwanDatabaseDriverErrorCode.UNIQUE_VIOLATION, failure.errorCode());
        assertTrue(failure.context().isEmpty());
        assertEquals("DWN-CST-0001", failure.error().code());
    }

    @Test
    void anUnknownFailureNamesTheCauseTypeInItsContext() {
        DriverException withCause = new DriverException(
                "odd", null, 0, new java.io.IOException("x"), EnumSet.noneOf(DriverFailureKind.class));
        DriverException withoutCause = new DriverException(
                "odd", null, 0, null, EnumSet.noneOf(DriverFailureKind.class));

        assertEquals(org.aristonis.diwan.contracts.error.DiwanCoreErrorCode.UNKNOWN, withCause.errorCode());
        assertEquals("java.io.IOException", withCause.context().get("causeType"));
        assertEquals(DriverException.class.getName(), withoutCause.context().get("causeType"));
    }

    @Test
    void serializationKeepsTheErrorAndTheCode() throws Exception {
        DriverException original = new DriverException(
                "dup", "23505", 1062, null, EnumSet.of(DriverFailureKind.UNIQUE_VIOLATION));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeObject(original);
        }

        DriverException copy;
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            copy = (DriverException) in.readObject();
        }

        assertEquals(original.error(), copy.error());
        assertEquals(original.errorCode(), copy.errorCode());
        assertEquals(original.getMessage(), copy.getMessage());
        assertEquals(original.detail(), copy.detail());
    }

    private static DriverException dataFailure() {
        return new DriverException("too long", "22001", 0, null, EnumSet.noneOf(DriverFailureKind.class));
    }

    @Test
    void hasNoDataReasonByDefault() {
        assertFalse(dataFailure().dataReason().isPresent());
    }

    @Test
    void reportsTheDataReasonItWasGiven() {
        DriverException failure = dataFailure().withDataReason(DataReason.VALUE_TOO_LONG);

        assertEquals(DataReason.VALUE_TOO_LONG, failure.dataReason().orElseThrow());
    }

    @Test
    void withDataReasonKeepsTheRestOfTheFailure() {
        Exception cause = new Exception("raw");
        DriverException original = new DriverException(
                "dup", "22001", 7, cause, EnumSet.of(DriverFailureKind.UNIQUE_VIOLATION));

        DriverException copy = original.withDataReason(DataReason.OTHER);

        assertSame(cause, copy.getCause());
        assertEquals(original.error(), copy.error());
        assertEquals(original.getMessage(), copy.getMessage());
        assertEquals("22001", copy.sqlState().orElseThrow());
        assertEquals(7, copy.vendorCode());
        assertEquals(original.kinds(), copy.kinds());
        assertFalse(original.dataReason().isPresent());
    }

    @Test
    void withDataReasonNullClearsTheReason() {
        DriverException failure = dataFailure().withDataReason(DataReason.OTHER).withDataReason(null);

        assertFalse(failure.dataReason().isPresent());
    }

    @Test
    void withCauseKeepsTheDataReason() {
        DriverException failure = dataFailure().withDataReason(DataReason.NUMERIC_OVERFLOW);

        DriverException copy = failure.withCause(new Exception("other"));

        assertEquals(DataReason.NUMERIC_OVERFLOW, copy.dataReason().orElseThrow());
    }

    @Test
    void dataReasonSurvivesSerialization() throws Exception {
        DriverException original = dataFailure().withDataReason(DataReason.DIVISION_BY_ZERO);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeObject(original);
        }

        DriverException copy;
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            copy = (DriverException) in.readObject();
        }

        assertEquals(DataReason.DIVISION_BY_ZERO, copy.dataReason().orElseThrow());
    }

    @Test
    void hasNoHintByDefault() {
        assertFalse(dataFailure().hint().isPresent());
    }

    @Test
    void withHintCarriesTheHintAndKeepsTheRestOfTheFailure() {
        DriverException original = dataFailure();

        DriverException copy = original.withHint(" Try again.");

        assertEquals(" Try again.", copy.hint().orElseThrow());
        assertEquals(original.getMessage(), copy.getMessage());
        assertEquals(original.sqlState(), copy.sqlState());
        assertFalse(original.hint().isPresent());
    }

    @Test
    void withCauseKeepsTheHint() {
        DriverException failure = dataFailure().withHint(" Try again.");

        DriverException copy = failure.withCause(new Exception("other"));

        assertEquals(" Try again.", copy.hint().orElseThrow());
    }
}
