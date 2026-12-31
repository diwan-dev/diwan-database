// --- about start ---
// desc: Tests reading the timezone option of a connection config into a zone and refusing bad
//   values with a config error.
// --- about end ---
package org.aristonis.diwan.database.manager;

import static org.aristonis.diwan.database.fixtures.TestConfigs.assertNoValue;
import static org.aristonis.diwan.database.fixtures.TestConfigs.connection;
import static org.aristonis.diwan.database.fixtures.TestConfigs.map;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ConnectionConfigTimeZoneTest {

    private static final String ZONE_KEY = "database.connections.main.timezone";

    private static ConnectionConfig withZone(String value) {
        return connection("main", map("driver", "sqlite", "timezone", value));
    }

    private static void assertRejected(String value) {
        ConnectionConfig config = withZone(value);

        DatabaseConfigException failure =
                assertThrows(DatabaseConfigException.class, config::timeZone);

        String visible = value.trim();
        assertTrue(failure.getMessage().contains("main"), failure.getMessage());
        assertTrue(failure.getMessage().contains("timezone"), failure.getMessage());
        assertEquals(Optional.of("main"), failure.connection());
        assertEquals(Optional.of(ZONE_KEY), failure.key());
        assertTrue(failure.getMessage().contains("Config key [" + ZONE_KEY + "]"),
                failure.getMessage());
        assertNull(failure.getCause());
        if (!visible.isEmpty()) {
            assertFalse(failure.getMessage().contains(visible), failure.getMessage());
            assertNoValue(failure, visible);
        }
    }

    @Test
    void isEmptyWhenTheOptionIsAbsent() {
        ConnectionConfig config = connection("main", map("driver", "sqlite"));

        assertEquals(Optional.empty(), config.timeZone());
    }

    @Test
    void isEmptyWhenTheOptionIsStoredAsNull() {
        assertEquals(Optional.empty(), withZone(null).timeZone());
    }

    @Test
    void refusesAnEmptyValue() {
        assertRejected("");
    }

    @Test
    void refusesABlankValue() {
        assertRejected("   ");
    }

    @Test
    void readsARegionId() {
        assertEquals(Optional.of(ZoneId.of("Asia/Dubai")), withZone("Asia/Dubai").timeZone());
    }

    @Test
    void refusesSurroundingSpaces() {
        assertRejected(" Asia/Dubai ");
    }

    @Test
    void refusesATrailingLineFeed() {
        assertRejected("Asia/Dubai\n");
    }

    @Test
    void refusesATrailingCarriageReturnAndLineFeed() {
        assertRejected("Asia/Dubai\r\n");
    }

    @Test
    void refusesALeadingTab() {
        assertRejected("\tAsia/Dubai");
    }

    @Test
    void readsUtc() {
        assertEquals(Optional.of(ZoneId.of("UTC")), withZone("UTC").timeZone());
    }

    @Test
    void readsAFixedOffset() {
        assertEquals(Optional.of(ZoneOffset.ofHours(3)), withZone("+03:00").timeZone());
    }

    @ParameterizedTest
    @CsvSource({"EST, -05:00", "MST, -07:00", "HST, -10:00"})
    void readsAnAmericanShortIdAsAFixedOffsetOnEveryJdk(String id, String offset) {
        assertEquals(Optional.of(ZoneOffset.of(offset)), withZone(id).timeZone());
    }

    // The JDK owns these entries; a version that changes one fails here.
    @ParameterizedTest
    @CsvSource({
            "ACT, Australia/Darwin", "AET, Australia/Sydney",
            "AGT, America/Argentina/Buenos_Aires", "ART, Africa/Cairo",
            "AST, America/Anchorage", "BET, America/Sao_Paulo",
            "BST, Asia/Dhaka", "CAT, Africa/Harare",
            "CNT, America/St_Johns", "CST, America/Chicago",
            "CTT, Asia/Shanghai", "EAT, Africa/Addis_Ababa",
            "ECT, Europe/Paris", "IET, America/Indiana/Indianapolis",
            "IST, Asia/Kolkata", "JST, Asia/Tokyo",
            "MIT, Pacific/Apia", "NET, Asia/Yerevan",
            "NST, Pacific/Auckland", "PLT, Asia/Karachi",
            "PNT, America/Phoenix", "PRT, America/Puerto_Rico",
            "PST, America/Los_Angeles", "SST, Pacific/Guadalcanal",
            "VST, Asia/Ho_Chi_Minh"
    })
    void readsAnyOtherShortIdAsItsRegion(String id, String region) {
        assertEquals(Optional.of(ZoneId.of(region)), withZone(id).timeZone());
    }

    @Test
    void acceptsAnEtcOffsetIdAndNormalizesItToAnOffset() {
        Optional<ZoneId> zone = withZone("Etc/GMT+3").timeZone();

        assertTrue(zone.isPresent());
        assertEquals(ZoneOffset.ofHours(-3), zone.get().normalized());
    }

    @Test
    void acceptsTheZuluLetter() {
        assertEquals(Optional.of(ZoneOffset.UTC),
                withZone("Z").timeZone().map(ZoneId::normalized));
    }

    @Test
    void acceptsAnOffsetWithoutColonOrPadding() {
        assertEquals(Optional.of(ZoneOffset.ofHours(5)),
                withZone("+5").timeZone().map(ZoneId::normalized));
    }

    @Test
    void acceptsAGmtPrefixedOffset() {
        assertEquals(Optional.of(ZoneOffset.ofHours(1)),
                withZone("GMT+1").timeZone().map(ZoneId::normalized));
    }

    @Test
    void acceptsAUtcPrefixedOffset() {
        assertEquals(Optional.of(ZoneOffset.ofHours(1)),
                withZone("UTC+01:00").timeZone().map(ZoneId::normalized));
    }

    @Test
    void refusesAnUnknownRegion() {
        assertRejected("Mars/Olympus");
    }

    @Test
    void refusesAnOffsetWithSeconds() {
        assertRejected("+03:00:30");
    }

    @Test
    void refusesSqlCharacters() {
        assertRejected("UTC'; DROP TABLE users;--");
    }
}
