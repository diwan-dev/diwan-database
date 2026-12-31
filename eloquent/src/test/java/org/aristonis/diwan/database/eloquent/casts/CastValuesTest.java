// --- about start ---
// desc: Tests the value conversions used by the casts: numbers, booleans and moments.
// --- about end ---
package org.aristonis.diwan.database.eloquent.casts;

import static org.aristonis.diwan.database.eloquent.ErrorAsserts.assertCode;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.Test;
import org.aristonis.diwan.database.eloquent.exception.EloquentErrorCode;

class CastValuesTest {

    private static final String FORMAT = "yyyy-MM-dd HH:mm:ss";
    private static final Instant NOON = Instant.parse("2026-01-02T12:00:00Z");

    @Test
    void decimalReadsNumbersAndTextExactly() {
        assertEquals(new BigDecimal("0.1"), CastValues.decimal(0.1d));
        assertEquals(new BigDecimal("0.1"), CastValues.decimal(0.1f));
        assertEquals(new BigDecimal("7"), CastValues.decimal(7));
        assertEquals(new BigDecimal("12345678901234567890"),
                CastValues.decimal(new BigInteger("12345678901234567890")));
        assertEquals(new BigDecimal("1.50"), CastValues.decimal("1.50"));
    }

    @Test
    void decimalIsNullForNaNInfinityAndNonNumericText() {
        assertNull(CastValues.decimal(Double.NaN));
        assertNull(CastValues.decimal(Float.POSITIVE_INFINITY));
        assertNull(CastValues.decimal("abc"));
    }

    @Test
    void toLongReadsWholeNumbers() {
        assertEquals(5L, CastValues.toLong(5));
        assertEquals(5L, CastValues.toLong("5"));
        assertEquals(5L, CastValues.toLong(5.0d));
        assertEquals(5L, CastValues.toLong(new BigDecimal("5.00")));
        assertEquals(Long.MAX_VALUE, CastValues.toLong(BigInteger.valueOf(Long.MAX_VALUE)));
    }

    @Test
    void toLongRejectsFractionsOverflowAndOtherTypes() {
        assertCode(EloquentErrorCode.VALUE_NOT_CONVERTIBLE, () -> CastValues.toLong(1.5d));
        assertCode(EloquentErrorCode.VALUE_NOT_CONVERTIBLE, () -> CastValues.toLong("x"));
        assertCode(EloquentErrorCode.VALUE_NOT_CONVERTIBLE, () -> CastValues.toLong("99999999999999999999"));
        assertCode(EloquentErrorCode.VALUE_NOT_CONVERTIBLE,
                () -> CastValues.toLong(BigInteger.valueOf(Long.MAX_VALUE).add(BigInteger.ONE)));
        assertCode(EloquentErrorCode.VALUE_NOT_CONVERTIBLE, () -> CastValues.toLong(Boolean.TRUE));
    }

    @Test
    void toLongMessageNamesOnlyTheType() {
        DiwanDatabaseException e = assertThrows(DiwanDatabaseException.class, () -> CastValues.toLong("secret"));

        assertEquals(EloquentErrorCode.VALUE_NOT_CONVERTIBLE, e.errorCode());
        assertEquals("diwan.database.VALUE_NOT_CONVERTIBLE: Not a whole number: a String", e.getMessage());
    }

    @Test
    void toBigDecimalReadsNumbersAndRejectsTheRest() {
        assertEquals(new BigDecimal("2.5"), CastValues.toBigDecimal("2.5"));
        assertEquals(new BigDecimal("3"), CastValues.toBigDecimal(3L));
        assertCode(EloquentErrorCode.VALUE_NOT_CONVERTIBLE, () -> CastValues.toBigDecimal(Double.NaN));
        assertCode(EloquentErrorCode.VALUE_NOT_CONVERTIBLE, () -> CastValues.toBigDecimal("x"));
        assertCode(EloquentErrorCode.VALUE_NOT_CONVERTIBLE, () -> CastValues.toBigDecimal(Boolean.TRUE));
    }

    @Test
    void toBooleanReadsFlagsAndNumbers() {
        assertTrue(CastValues.toBoolean(Boolean.TRUE));
        assertTrue(CastValues.toBoolean(2));
        assertTrue(CastValues.toBoolean("1"));
        assertTrue(CastValues.toBoolean("TRUE"));
        assertFalse(CastValues.toBoolean(0.0d));
        assertFalse(CastValues.toBoolean("0"));
        assertFalse(CastValues.toBoolean("False"));
        assertFalse(CastValues.toBoolean(""));
    }

    @Test
    void toBooleanRejectsOtherText() {
        assertCode(EloquentErrorCode.VALUE_NOT_CONVERTIBLE, () -> CastValues.toBoolean("yes"));
    }

    @Test
    void toInstantReadsEveryStoredForm() {
        assertEquals(NOON, CastValues.toInstant(LocalDateTime.of(2026, 1, 2, 12, 0), FORMAT));
        assertEquals(NOON, CastValues.toInstant(NOON, FORMAT));
        assertEquals(NOON,
                CastValues.toInstant(OffsetDateTime.of(2026, 1, 2, 14, 0, 0, 0, ZoneOffset.ofHours(2)), FORMAT));
        assertEquals(Instant.EPOCH.plusNanos(1_000L), CastValues.toInstant(1L, FORMAT));
        assertEquals(NOON, CastValues.toInstant("2026-01-02 12:00:00", FORMAT));
    }

    @Test
    void toInstantRejectsOtherTypes() {
        assertCode(EloquentErrorCode.VALUE_NOT_CONVERTIBLE, () -> CastValues.toInstant(1.5d, FORMAT));
    }

    @Test
    void parseInstantFallsBackToIsoForms() {
        assertEquals(NOON, CastValues.parseInstant("2026-01-02T14:00:00+02:00", FORMAT));
        assertEquals(NOON, CastValues.parseInstant("2026-01-02T12:00:00", FORMAT));
        assertEquals(NOON, CastValues.parseInstant("2026-01-02T12:00:00", "not a [pattern"));
    }

    @Test
    void parseInstantRejectsText() {
        assertCode(EloquentErrorCode.VALUE_NOT_CONVERTIBLE, () -> CastValues.parseInstant("tomorrow", FORMAT));
    }

    @Test
    void toInstantReadsZoneLessValuesInTheGivenZone() {
        ZoneId dubai = ZoneId.of("Asia/Dubai");
        Instant expected = Instant.parse("2026-12-09T10:30:00Z");

        assertEquals(expected, CastValues.toInstant(LocalDateTime.of(2026, 12, 9, 14, 30), FORMAT, dubai));
        assertEquals(expected, CastValues.toInstant("2026-12-09 14:30:00", FORMAT, dubai));
        assertEquals(expected, CastValues.toInstant("2026-12-09T14:30:00", FORMAT, dubai));
    }

    @Test
    void toInstantKeepsMomentsWhateverTheZone() {
        ZoneId dubai = ZoneId.of("Asia/Dubai");

        assertEquals(NOON, CastValues.toInstant(NOON, FORMAT, dubai));
        assertEquals(Instant.parse("2026-12-09T12:30:00Z"),
                CastValues.toInstant("2026-12-09T14:30:00+02:00", FORMAT, dubai));
    }

    @Test
    void parseInstantKeepsAnOffsetTheDateFormatHolds() {
        String format = "uuuu-MM-dd HH:mm:ssxxx";

        assertEquals(NOON, CastValues.parseInstant("2026-01-02 15:00:00+03:00", format));
        assertEquals(NOON, CastValues.parseInstant("2026-01-02 15:00:00+03:00", format, ZoneId.of("Asia/Tokyo")));
    }

    @Test
    void parseInstantKeepsARegionTheDateFormatHolds() {
        assertEquals(NOON, CastValues.parseInstant("2026-01-02 21:00:00 Asia/Tokyo", "uuuu-MM-dd HH:mm:ss VV"));
    }

    @Test
    void parseInstantKeepsTheOffsetOfAnHourThatHappensTwice() {
        String format = "uuuu-MM-dd HH:mm:ssxxx";
        ZoneId berlin = ZoneId.of("Europe/Berlin");

        assertEquals(Instant.parse("2026-10-25T00:30:00Z"),
                CastValues.parseInstant("2026-10-25 02:30:00+02:00", format, berlin));
        assertEquals(Instant.parse("2026-10-25T01:30:00Z"),
                CastValues.parseInstant("2026-10-25 02:30:00+01:00", format, berlin));
    }

    @Test
    void parseInstantReadsTextInTheGivenZoneAndOffsetWins() {
        ZoneId dubai = ZoneId.of("Asia/Dubai");
        Instant expected = Instant.parse("2026-12-09T10:30:00Z");

        assertEquals(expected, CastValues.parseInstant("2026-12-09 14:30:00", FORMAT, dubai));
        assertEquals(expected, CastValues.parseInstant("2026-12-09T14:30:00", FORMAT, dubai));
        assertEquals(Instant.parse("2026-12-09T12:30:00Z"),
                CastValues.parseInstant("2026-12-09T14:30:00+02:00", FORMAT, dubai));
    }

    @Test
    void twoArgumentFormsStillReadAsUtc() {
        assertEquals(Instant.parse("2026-12-09T14:30:00Z"),
                CastValues.toInstant(LocalDateTime.of(2026, 12, 9, 14, 30), FORMAT));
        assertEquals(Instant.parse("2026-12-09T14:30:00Z"),
                CastValues.parseInstant("2026-12-09 14:30:00", FORMAT));
    }
}
