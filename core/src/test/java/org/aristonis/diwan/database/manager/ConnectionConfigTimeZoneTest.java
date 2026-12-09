// --- about start ---
// desc: Tests reading the timezone option of a connection config into a zone and refusing bad
//   values with a config error.
// --- about end ---
package org.aristonis.diwan.database.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;
import org.aristonis.diwan.database.exception.DatabaseConfigException;
import org.junit.jupiter.api.Test;

class ConnectionConfigTimeZoneTest {

    private static ConnectionConfig withZone(String value) {
        return ConnectionConfig.builder("main").driver("sqlite").option("timezone", value).build();
    }

    private static void assertRejected(String value) {
        ConnectionConfig config = withZone(value);

        DatabaseConfigException failure = assertThrows(DatabaseConfigException.class, config::timeZone);

        assertTrue(failure.getMessage().contains("main"), failure.getMessage());
        assertTrue(failure.getMessage().contains("timezone"), failure.getMessage());
        assertFalse(failure.getMessage().contains(value), failure.getMessage());
        assertEquals(Optional.of("main"), failure.connection());
        assertEquals(Optional.of("timezone"), failure.key());
        assertNull(failure.getCause());
    }

    @Test
    void isEmptyWhenTheOptionIsAbsent() {
        ConnectionConfig config = ConnectionConfig.builder("main").driver("sqlite").build();

        assertEquals(Optional.empty(), config.timeZone());
    }

    @Test
    void isEmptyWhenTheOptionIsBlank() {
        assertEquals(Optional.empty(), withZone("   ").timeZone());
    }

    @Test
    void readsARegionId() {
        assertEquals(Optional.of(ZoneId.of("Asia/Dubai")), withZone("Asia/Dubai").timeZone());
    }

    @Test
    void trimsSurroundingWhitespace() {
        assertEquals(Optional.of(ZoneId.of("Asia/Dubai")), withZone(" Asia/Dubai ").timeZone());
    }

    @Test
    void readsUtc() {
        assertEquals(Optional.of(ZoneId.of("UTC")), withZone("UTC").timeZone());
    }

    @Test
    void readsAFixedOffset() {
        assertEquals(Optional.of(ZoneOffset.ofHours(3)), withZone("+03:00").timeZone());
    }

    @Test
    void acceptsAShortId() {
        assertEquals(Optional.of(ZoneOffset.ofHours(-5)),
                withZone("EST").timeZone().map(ZoneId::normalized));
    }

    @Test
    void acceptsAnEtcOffsetIdAndNormalizesItToAnOffset() {
        Optional<ZoneId> zone = withZone("Etc/GMT+3").timeZone();

        assertTrue(zone.isPresent());
        assertEquals(ZoneOffset.ofHours(-3), zone.get().normalized());
    }

    @Test
    void refusesAnUnknownRegion() {
        assertRejected("Mars/Olympus");
    }

    @Test
    void refusesAnOffsetWithSeconds() {
        assertRejected("+03:00:30");
    }
}
