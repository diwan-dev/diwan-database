// --- about start ---
// desc: Tests conversion of moments to and from the microseconds a database stores.
// --- about end ---
package org.aristonis.diwan.database.values;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.Test;

/** Conversion of moments to and from the microseconds a database stores. */
class InstantsTest {

    @Test
    void convertsAMomentToWholeMicroseconds() {
        Instant moment = Instant.parse("1970-01-01T00:00:01.000002Z");

        assertEquals(1_000_002L, Instants.toMicros(moment));
    }

    @Test
    void refusesAMomentFinerThanAMicrosecond() {
        Instant moment = Instant.ofEpochSecond(1, 1_500);

        DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class, () -> Instants.toMicros(moment));

        assertEquals(DiwanDatabaseErrorCode.INSTANT_NOT_REPRESENTABLE, error.errorCode());
    }

    @Test
    void refusesAMomentTooFarFromTheEpochForALong() {
        DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                () -> Instants.toMicros(Instant.MAX.minusNanos(Instant.MAX.getNano())));

        assertEquals(DiwanDatabaseErrorCode.INSTANT_NOT_REPRESENTABLE, error.errorCode());
        assertInstanceOf(ArithmeticException.class, error.getCause());
    }

    @Test
    void readsMicrosecondsAZonedTimestampAndAnInstant() {
        Instant moment = Instant.parse("2026-01-02T03:04:05Z");

        assertEquals(Instant.EPOCH.plusNanos(2_000), Instants.read(2L));
        assertEquals(moment, Instants.read(OffsetDateTime.of(2026, 1, 2, 5, 4, 5, 0, ZoneOffset.ofHours(2))));
        assertEquals(moment, Instants.read(moment));
    }

    @Test
    void refusesAStoredValueOfAnotherType() {
        DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class, () -> Instants.read("2026-01-02"));

        assertEquals(DiwanDatabaseErrorCode.INSTANT_DATA_UNREADABLE, error.errorCode());
        assertTrue(error.getMessage().contains("String"), error.getMessage());
    }
}
