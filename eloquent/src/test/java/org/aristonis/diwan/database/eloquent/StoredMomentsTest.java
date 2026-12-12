// --- about start ---
// desc: Tests that a moment bound against a model date column becomes the form the column stores,
//   with exactness, operator rewrite, ranges, lists, writes and lazy lookup.
// outline: StoredMomentsTest
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.aristonis.diwan.database.eloquent.ErrorAsserts.assertCode;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.AbstractCollection;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.aristonis.diwan.database.eloquent.StoredMoments.Between;
import org.aristonis.diwan.database.eloquent.StoredMoments.Comparison;
import org.aristonis.diwan.database.eloquent.casts.Cast;
import org.aristonis.diwan.database.eloquent.casts.Casts;
import org.aristonis.diwan.contracts.error.ErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.query.Builder;
import org.junit.jupiter.api.Test;
import org.aristonis.diwan.database.eloquent.exception.EloquentErrorCode;

/** A model query turns a moment into the form its date column stores, and refuses what it cannot. */
class StoredMomentsTest {

    private static final ZoneId DUBAI = ZoneId.of("Asia/Dubai");
    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");
    private static final Instant NOON = Instant.parse("2026-12-09T06:00:00Z");
    private static final String NOON_TEXT = "2026-12-09 10:00:00";
    private static final String CREATED = "created_at";
    private static final ErrorCode NOT_STORABLE = EloquentErrorCode.DATE_VALUE_NOT_STORABLE;

    /** A model whose zone, pattern, timestamps and casts a test sets. */
    static final class Cfg extends Model {
        private ZoneId zone = DUBAI;
        private String format = "yyyy-MM-dd HH:mm:ss";
        private boolean hasTimestamps = true;
        private boolean isInstantFormat;
        private String tableName = "bookings";
        private String createdName = "created_at";
        private String updatedName = "updated_at";

        Cfg createdColumn(String value) {
            createdName = value;
            return this;
        }

        Cfg updatedColumn(String value) {
            updatedName = value;
            return this;
        }

        Cfg zone(ZoneId value) {
            zone = value;
            return this;
        }

        Cfg format(String value) {
            format = value;
            return this;
        }

        Cfg noTimestamps() {
            hasTimestamps = false;
            return this;
        }

        Cfg instantFormat() {
            isInstantFormat = true;
            return this;
        }

        Cfg table(String value) {
            tableName = value;
            return this;
        }

        Cfg cast(String key, String cast) {
            mergeCasts(Map.of(key, Casts.of(cast)));
            return this;
        }

        @Override
        protected String table() {
            return tableName;
        }

        @Override
        protected String createdAtColumn() {
            return createdName;
        }

        @Override
        protected String updatedAtColumn() {
            return updatedName;
        }

        @Override
        protected boolean timestamps() {
            return hasTimestamps;
        }

        @Override
        protected ZoneId timeZone() {
            return zone;
        }

        @Override
        protected String dateFormat() {
            return format;
        }

        @Override
        protected TimestampFormat timestampFormat() {
            return isInstantFormat ? TimestampFormat.INSTANT : TimestampFormat.TEXT;
        }
    }

    /** A model whose casts and zone cannot be read. */
    static final class Broken extends Model {
        @Override
        protected ZoneId timeZone() {
            throw new IllegalStateException("zone lookup");
        }

        @Override
        protected Map<String, Cast<?>> casts() {
            throw new IllegalStateException("cast lookup");
        }
    }

    /** A model whose casts are fine and whose zone cannot be read. */
    static final class NoZone extends Model {
        @Override
        protected ZoneId timeZone() {
            throw new IllegalStateException("zone lookup");
        }
    }

    private static Cfg dubai() {
        return new Cfg();
    }

    private static Instant plusMillis(int millis) {
        return NOON.plusMillis(millis);
    }

    // ---- value types (equality) ----

    @Test
    void instantBecomesWallTextInTheModelZone() {
        assertEquals(NOON_TEXT, StoredMoments.equality(dubai(), CREATED, NOON));
    }

    @Test
    void offsetAndZonedDateTimesConvertThroughTheirInstant() {
        Object fromOffset = StoredMoments.equality(dubai(), CREATED, OffsetDateTime.parse("2026-12-09T11:00:00+05:00"));
        Object fromZoned = StoredMoments.equality(dubai(), CREATED, ZonedDateTime.of(2026, 12, 9, 7, 0, 0, 0, BERLIN));

        assertEquals(NOON_TEXT, fromOffset);
        assertEquals(NOON_TEXT, fromZoned);
    }

    @Test
    void localDateTimeIsConvertedLikeSaveEvenInABerlinGap() {
        Cfg model = new Cfg().zone(BERLIN);
        LocalDateTime gap = LocalDateTime.of(2026, 3, 29, 2, 30);

        Object form = StoredMoments.equality(model, CREATED, gap);

        assertEquals(model.fromDateTime(gap.atZone(BERLIN).toInstant()), form);
        assertEquals("2026-03-29 03:30:00", form);
    }

    @Test
    void localDateOnADatetimeColumnIsStartOfDayInTheModelZone() {
        assertEquals("2026-12-09 00:00:00", StoredMoments.equality(dubai(), CREATED, LocalDate.of(2026, 12, 9)));
    }

    @Test
    void aLongOnATimestampCastIsEpochSeconds() {
        Cfg model = dubai().cast("ts", "timestamp");

        assertEquals(NOON_TEXT, StoredMoments.equality(model, "ts", NOON.getEpochSecond()));
    }

    @Test
    void integerOnATimestampCastIsEpochSeconds() {
        Cfg model = dubai().cast("ts", "timestamp");

        assertEquals("1970-01-01 04:00:00", StoredMoments.equality(model, "ts", Integer.valueOf(0)));
    }

    @Test
    void numbersOtherThanWholeEpochSecondsOnAMomentColumnAreRefused() {
        Cfg model = dubai().cast("at", "datetime").cast("ts", "timestamp");

        assertCode(NOT_STORABLE, () -> StoredMoments.equality(model, "at", 5L));
        assertCode(NOT_STORABLE, () -> StoredMoments.equality(model, CREATED, 1.5d));
        assertCode(NOT_STORABLE, () -> StoredMoments.equality(model, CREATED, new BigDecimal("1")));
        assertCode(NOT_STORABLE, () -> StoredMoments.equality(model, "ts", (short) 5));
    }

    @Test
    void stringNullBooleanAndOtherObjectsStayRawWithoutReadingTheModel() {
        Broken model = new Broken();
        Object other = new Object();
        Date legacy = new Date(0);

        assertEquals("2026-12-09 10:00:00", StoredMoments.equality(model, CREATED, "2026-12-09 10:00:00"));
        assertNull(StoredMoments.equality(model, CREATED, null));
        assertEquals(Boolean.TRUE, StoredMoments.equality(model, CREATED, true));
        assertSame(other, StoredMoments.equality(model, CREATED, other));
        assertSame(legacy, StoredMoments.equality(model, CREATED, legacy));
    }

    // ---- precision and operator rewrite ----

    @Test
    void exactValueKeepsItsOperator() {
        Comparison result = StoredMoments.comparison(dubai(), CREATED, "=", NOON);

        assertEquals("=", result.operator());
        assertEquals(NOON_TEXT, result.value());
    }

    @Test
    void lowerBoundsFinerThanTheColumnBecomeStrictlyGreater() {
        Comparison atLeast = StoredMoments.comparison(dubai(), CREATED, ">=", plusMillis(700));
        Comparison greater = StoredMoments.comparison(dubai(), CREATED, ">", plusMillis(700));

        assertEquals(">", atLeast.operator());
        assertEquals(NOON_TEXT, atLeast.value());
        assertEquals(">", greater.operator());
    }

    @Test
    void upperBoundsFinerThanTheColumnBecomeAtMost() {
        Comparison less = StoredMoments.comparison(dubai(), CREATED, "<", plusMillis(700));
        Comparison atMost = StoredMoments.comparison(dubai(), CREATED, "<=", plusMillis(700));

        assertEquals("<=", less.operator());
        assertEquals("<=", atMost.operator());
        assertEquals(NOON_TEXT, less.value());
    }

    @Test
    void equalityOperatorsOnAFinerValueAreRefused() {
        for (String operator : Arrays.asList("=", "<>", "!=")) {
            assertCode(NOT_STORABLE, () -> StoredMoments.comparison(dubai(), CREATED, operator, plusMillis(700)));
        }
        assertCode(NOT_STORABLE, () -> StoredMoments.equality(dubai(), CREATED, plusMillis(700)));
    }

    @Test
    void operatorWithSpacesPassesThroughUnconvertedAsWritten() {
        Instant finer = plusMillis(700);

        Comparison exact = StoredMoments.comparison(dubai(), CREATED, " >= ", NOON);
        Comparison beyondColumn = StoredMoments.comparison(dubai(), CREATED, " >= ", finer);

        assertEquals(" >= ", exact.operator());
        assertSame(NOON, exact.value());
        assertEquals(" >= ", beyondColumn.operator());
        assertSame(finer, beyondColumn.value());
    }

    @Test
    void otherOperatorsAndNullOperatorPassThroughUnchanged() {
        Comparison like = StoredMoments.comparison(dubai(), CREATED, "like", NOON);
        Comparison none = StoredMoments.comparison(dubai(), CREATED, null, NOON);

        assertEquals("like", like.operator());
        assertSame(NOON, like.value());
        assertNull(none.operator());
        assertSame(NOON, none.value());
    }

    @Test
    void aCoarsePatternFloorsAndRefusesLikeTheDefault() {
        Cfg minutes = dubai().format("yyyy-MM-dd HH:mm");
        Instant halfMinute = NOON.plusSeconds(30);

        assertEquals("2026-12-09 10:00", StoredMoments.equality(minutes, CREATED, NOON));
        assertEquals(">", StoredMoments.comparison(minutes, CREATED, ">=", halfMinute).operator());
        assertCode(NOT_STORABLE, () -> StoredMoments.equality(minutes, CREATED, halfMinute));
    }

    @Test
    void aMillisecondPatternFloorsNanosForRangesAndRefusesEquality() {
        Cfg millis = dubai().format("yyyy-MM-dd HH:mm:ss.SSS");
        Instant nanos = NOON.plusNanos(1_500_000);

        Comparison result = StoredMoments.comparison(millis, CREATED, ">=", nanos);

        assertEquals(">", result.operator());
        assertEquals("2026-12-09 10:00:00.001", result.value());
        assertCode(NOT_STORABLE, () -> StoredMoments.equality(millis, CREATED, nanos));
    }

    @Test
    void instantFormatKeepsMicrosAndRefusesNanos() {
        Cfg model = dubai().instantFormat();
        Instant micros = NOON.plusNanos(1000);

        assertEquals(micros, StoredMoments.equality(model, CREATED, micros));
        assertEquals("<=", StoredMoments.comparison(model, CREATED, "<", NOON.plusNanos(1)).operator());
        assertCode(NOT_STORABLE, () -> StoredMoments.equality(model, CREATED, NOON.plusNanos(1)));
    }

    // ---- DST overlap ----

    @Test
    void secondHourOfAnOverlapIsRefusedAndTheFirstHourMatches() {
        Cfg model = new Cfg().zone(BERLIN);
        Instant firstHour = Instant.parse("2026-10-25T00:30:00Z");
        Instant secondHour = Instant.parse("2026-10-25T01:30:00Z");

        assertEquals("2026-10-25 02:30:00", StoredMoments.equality(model, CREATED, firstHour));
        assertCode(NOT_STORABLE, () -> StoredMoments.equality(model, CREATED, secondHour));
    }

    // ---- sortable patterns ----

    @Test
    void aNonSortablePatternAllowsEqualityAndRefusesRanges() {
        Cfg model = dubai().format("dd/MM/yyyy HH:mm");
        Instant first = Instant.parse("2026-12-09T06:00:00Z");

        assertEquals("09/12/2026 10:00", StoredMoments.equality(model, CREATED, first));
        assertCode(NOT_STORABLE, () -> StoredMoments.comparison(model, CREATED, ">=", first));
        assertCode(NOT_STORABLE, () -> StoredMoments.between(model, CREATED, Arrays.asList(first, first)));
    }

    @Test
    void aNonSortablePatternStillAllowsAStringRange() {
        Cfg model = dubai().format("dd/MM/yyyy HH:mm");

        Comparison result = StoredMoments.comparison(model, CREATED, ">=", "01/01/2026 00:00");

        assertEquals(">=", result.operator());
    }

    @Test
    void sortableRulesAcceptYearFirstFixedWidthFieldsInOrder() {
        for (String pattern : Arrays.asList("yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd'T'HH:mm:ss", "yyyy-MM-dd HH:mm",
                "yyyy-MM-dd HH:mm:ss.SSS", "yyyy-MM-dd", "uuuu-MM-dd HH:mm", "yyyyMMddHHmmss", "yyyy/MM/dd HH:mm")) {
            assertTrue(MomentForms.isSortable(pattern), pattern);
        }
    }

    @Test
    void sortableRulesRefuseOtherOrdersWidthsAndLetters() {
        for (String pattern : Arrays.asList("dd/MM/yyyy HH:mm", "MM-dd-yyyy", "yy-MM-dd", "yyyy-M-d",
                "yyyy-MM-dd hh:mm a", "yyyy-MM-dd HH:mm:ss z", "'x'yyyy-MM-dd", " yyyy-MM-dd", "HH:mm", "",
                "yyyy-MM-dd'T")) {
            assertFalse(MomentForms.isSortable(pattern), pattern);
        }
    }

    // ---- lists ----

    @Test
    void listConvertsEachElementKeepingOrderDuplicatesAndNulls() {
        List<Object> input = Arrays.asList(NOON, null, NOON, "raw");

        List<Object> result = StoredMoments.list(dubai(), CREATED, input);

        assertEquals(Arrays.asList(NOON_TEXT, null, NOON_TEXT, "raw"), result);
        assertEquals(Arrays.asList(NOON, null, NOON, "raw"), input);
    }

    @Test
    void listReturnsANewListAndLeavesAnImmutableInputAlone() {
        List<Instant> input = List.of(NOON);

        List<Object> result = StoredMoments.list(dubai(), CREATED, input);

        result.add("more");
        assertEquals(List.of(NOON), input);
        assertNotSame(input, result);
    }

    @Test
    void emptyListGivesAnEmptyNewList() {
        assertTrue(StoredMoments.list(dubai(), CREATED, Collections.emptyList()).isEmpty());
    }

    @Test
    void listRefusesAFinerElement() {
        assertCode(NOT_STORABLE, () -> StoredMoments.list(dubai(), CREATED, List.of(NOON, plusMillis(700))));
    }

    @Test
    void aCollectionIsReadOnceIntoASnapshot() {
        CountingCollection source = new CountingCollection(NOON, NOON.plusSeconds(1));

        List<Object> result = StoredMoments.list(dubai(), CREATED, source);

        assertEquals(1, source.reads);
        assertEquals(2, result.size());
    }

    /** A collection that counts reads and grows after each one. */
    static final class CountingCollection extends AbstractCollection<Instant> {
        private final List<Instant> items = new ArrayList<>();
        int reads;

        CountingCollection(Instant... values) {
            items.addAll(Arrays.asList(values));
        }

        @Override
        public Iterator<Instant> iterator() {
            reads++;
            List<Instant> copy = new ArrayList<>(items);
            items.add(NOON.plusSeconds(99));
            return copy.iterator();
        }

        @Override
        public int size() {
            return items.size();
        }
    }

    // ---- between ----

    @Test
    void exactBoundsKeepThePlainBetween() {
        Between result = StoredMoments.between(dubai(), CREATED, List.of(NOON, NOON.plusSeconds(60)));

        assertTrue(result.isPlain());
        assertEquals(Arrays.asList(NOON_TEXT, "2026-12-09 10:01:00"), result.values());
    }

    @Test
    void aFinerLowBoundGivesAGroupWithStrictlyGreaterAndAtMost() {
        Between result = StoredMoments.between(dubai(), CREATED, List.of(plusMillis(700), NOON.plusSeconds(60)));

        assertFalse(result.isPlain());
        assertNotNull(result.group());
        String sql = sqlOf(result);
        assertTrue(sql.contains("\"created_at\" > ?"), sql);
        assertTrue(sql.contains("\"created_at\" <= ?"), sql);
    }

    @Test
    void aFinerHighBoundWithAnExactLowBoundKeepsAtLeast() {
        Between result = StoredMoments.between(dubai(), CREATED, List.of(NOON, plusMillis(700)));

        assertFalse(result.isPlain());
        assertTrue(sqlOf(result).contains("\"created_at\" >= ?"));
    }

    @Test
    void betweenDoesNotChangeTheCallersRange() {
        List<Object> range = new ArrayList<>(List.of(plusMillis(700), NOON));
        List<Object> before = new ArrayList<>(range);

        StoredMoments.between(dubai(), CREATED, range);

        assertEquals(before, range);
    }

    @Test
    void aRangeOfAnotherSizeIsPlainWithCopiedValues() {
        List<Object> range = Arrays.asList(NOON, NOON, NOON);

        Between result = StoredMoments.between(dubai(), CREATED, range);

        assertTrue(result.isPlain());
        assertEquals(range, result.values());
        assertNotSame(range, result.values());
    }

    @Test
    void betweenOnANonDateColumnIsPlainAndRaw() {
        Between result = StoredMoments.between(dubai(), "name", List.of(NOON, NOON));

        assertTrue(result.isPlain());
        assertEquals(List.of(NOON, NOON), result.values());
    }

    private static String sqlOf(Between between) {
        Builder builder = new FakeDb().db.table("bookings");
        between.group().accept(builder);
        return builder.toSql();
    }

    // ---- date parts ----

    @Test
    void datePartTakesTheWallTimeInTheModelZone() {
        Object value = StoredMoments.datePart(dubai(), CREATED, Instant.parse("2026-12-09T23:30:00Z"));

        assertEquals(LocalDateTime.of(2026, 12, 10, 3, 30), value);
    }

    @Test
    void datePartConvertsOffsetAndZonedValuesOnAnyDateKind() {
        Cfg model = dubai().cast("d", "date").cast("i", "instant");

        assertEquals(LocalDateTime.of(2026, 12, 9, 10, 0), StoredMoments.datePart(model, "d", NOON.atOffset(ZoneOffset.UTC)));
        assertEquals(LocalDateTime.of(2026, 12, 9, 10, 0), StoredMoments.datePart(model, "i", NOON.atZone(BERLIN)));
    }

    @Test
    void datePartLeavesOtherValuesAndColumnsRaw() {
        LocalDateTime local = LocalDateTime.of(2026, 1, 1, 0, 0);

        assertSame(local, StoredMoments.datePart(dubai(), CREATED, local));
        assertEquals("2026-12-09", StoredMoments.datePart(dubai(), CREATED, "2026-12-09"));
        assertSame(NOON, StoredMoments.datePart(dubai(), "name", NOON));
    }

    // ---- row values ----

    @Test
    void rowValuesConvertEachPositionAgainstItsColumn() {
        List<Object> input = Arrays.asList(NOON, "x");

        List<Object> result = StoredMoments.rowValues(dubai(), List.of(CREATED, "name"), "=", input);

        assertEquals(Arrays.asList(NOON_TEXT, "x"), result);
        assertNotSame(input, result);
        assertSame(NOON, input.get(0));
    }

    @Test
    void rowValuesRefuseAFinerMomentAndRangeOnANonSortablePattern() {
        assertCode(NOT_STORABLE, () -> StoredMoments.rowValues(dubai(), List.of(CREATED), "=", List.of(plusMillis(700))));
        Cfg odd = dubai().format("dd/MM/yyyy HH:mm");
        assertCode(NOT_STORABLE, () -> StoredMoments.rowValues(odd, List.of(CREATED), ">", List.of(NOON)));
    }

    @Test
    void rowValuesOfAnotherSizeComeBackAsACopy() {
        List<Object> input = Arrays.asList(NOON, NOON);

        List<Object> result = StoredMoments.rowValues(dubai(), List.of(CREATED), "=", input);

        assertEquals(input, result);
        assertNotSame(input, result);
    }

    // ---- column names ----

    @Test
    void bareAndTablePrefixedNamesConvert() {
        assertEquals(NOON_TEXT, StoredMoments.equality(dubai(), CREATED, NOON));
        assertEquals(NOON_TEXT, StoredMoments.equality(dubai(), "bookings.created_at", NOON));
        assertEquals(NOON_TEXT, StoredMoments.equality(dubai(), "bookings.updated_at", NOON));
    }

    @Test
    void anAliasTableNameQualifiesAndTheRealNameDoesNot() {
        Cfg aliased = dubai().table("laravel_reserved_1");

        assertEquals(NOON_TEXT, StoredMoments.equality(aliased, "laravel_reserved_1.created_at", NOON));
        assertSame(NOON, StoredMoments.equality(aliased, "bookings.created_at", NOON));
    }

    @Test
    void otherTablesSchemasCasesAndJsonPathsStayRaw() {
        for (String column : Arrays.asList("meta.created_at", "main.bookings.created_at", "CREATED_AT", "meta->at",
                "bookings.CREATED_AT", "created_at as c", null)) {
            assertSame(NOON, StoredMoments.equality(dubai(), column, NOON), String.valueOf(column));
        }
    }

    // ---- kind order ----

    @Test
    void aDeclaredDateCastOnCreatedAtWinsOverTheTimestampColumn() {
        Cfg model = dubai().cast(CREATED, "date");

        assertEquals("2026-12-09", StoredMoments.equality(model, CREATED, Instant.parse("2026-12-08T20:00:00Z")));
    }

    @Test
    void dateKindStoresTheIsoDateAndRefusesAPartOfADay() {
        Cfg model = dubai().cast("d", "date");

        assertEquals("2026-12-10", StoredMoments.equality(model, "d", Instant.parse("2026-12-09T20:00:00Z")));
        assertEquals("2026-12-10", StoredMoments.equality(model, "d", LocalDateTime.of(2026, 12, 10, 0, 0)));
        assertCode(NOT_STORABLE, () -> StoredMoments.equality(model, "d", NOON));
        assertCode(NOT_STORABLE, () -> StoredMoments.equality(model, "d", 5));
        assertEquals(">", StoredMoments.comparison(model, "d", ">=", NOON).operator());
        LocalDate day = LocalDate.of(2026, 12, 9);
        assertSame(day, StoredMoments.equality(model, "d", day));
    }

    @Test
    void anInstantCastKeepsTheInstantAndNumbersStayRaw() {
        Cfg model = dubai().cast("i", "instant");
        Instant nanos = NOON.plusNanos(1);

        assertEquals(NOON, StoredMoments.equality(model, "i", NOON));
        assertEquals(NOON, StoredMoments.comparison(model, "i", ">=", nanos).value());
        assertEquals(Long.valueOf(5), StoredMoments.equality(model, "i", 5L));
    }

    @Test
    void anInstantFormatModelKeepsTheInstantOnTimestampColumns() {
        Cfg model = dubai().instantFormat();

        assertEquals(NOON, StoredMoments.equality(model, CREATED, NOON));
        assertEquals(Long.valueOf(7), StoredMoments.equality(model, CREATED, 7L));
    }

    @Test
    void aCustomCastColumnStaysRaw() {
        Cfg model = dubai().cast("n", "int");

        assertSame(NOON, StoredMoments.equality(model, "n", NOON));
    }

    @Test
    void aMergedCastOverlayChangesTheKind() {
        Cfg model = dubai();
        assertSame(NOON, StoredMoments.equality(model, "seen", NOON));

        model.mergeCasts(Map.of("seen", "datetime"));

        assertEquals(NOON_TEXT, StoredMoments.equality(model, "seen", NOON));
    }

    @Test
    void timestampsOffLeaveCreatedAtRawUnlessCast() {
        Cfg model = dubai().noTimestamps();

        assertSame(NOON, StoredMoments.equality(model, CREATED, NOON));
        assertEquals(NOON_TEXT, StoredMoments.equality(model.cast(CREATED, "datetime"), CREATED, NOON));
    }

    // ---- laziness ----

    @Test
    void nonCandidateValuesNeverReadTheCastsOrTheZone() {
        Broken model = new Broken();

        assertEquals("x", StoredMoments.comparison(model, "name", "=", "x").value());
        assertEquals(List.of("x"), StoredMoments.list(model, "name", List.of("x")));
        assertEquals(List.of("a", "b"), StoredMoments.between(model, "n", List.of("a", "b")).values());
        assertEquals("x", StoredMoments.datePart(model, "name", "x"));
        assertEquals(List.of("x"), StoredMoments.rowValues(model, List.of("name"), "=", List.of("x")));
        assertEquals("x", StoredMoments.forWrite(model, "name", "x"));
    }

    @Test
    void aMomentOnANonDateColumnNeverReadsTheZone() {
        NoZone model = new NoZone();

        assertSame(NOON, StoredMoments.equality(model, "name", NOON));
        assertSame(NOON, StoredMoments.datePart(model, "name", NOON));
    }

    // ---- writes ----

    @Test
    void writeFloorsAFinerValueWithoutRefusing() {
        assertEquals(NOON_TEXT, StoredMoments.forWrite(dubai(), CREATED, plusMillis(700)));
        assertEquals(NOON, StoredMoments.forWrite(dubai().instantFormat(), CREATED, NOON.plusNanos(5)));
        assertEquals("2026-12-09", StoredMoments.forWrite(dubai().cast("d", "date"), "d", NOON));
    }

    @Test
    void writeConvertsALocalDateTimeLikeSave() {
        Cfg model = new Cfg().zone(BERLIN);
        LocalDateTime gap = LocalDateTime.of(2026, 3, 29, 2, 30);

        assertEquals(model.fromDateTime(gap.atZone(BERLIN).toInstant()), StoredMoments.forWrite(model, CREATED, gap));
    }

    @Test
    void writeKeepsStringsRawAndRefusesNumbersTheColumnCannotStore() {
        assertEquals("text", StoredMoments.forWrite(dubai(), CREATED, "text"));
        assertCode(NOT_STORABLE, () -> StoredMoments.forWrite(dubai(), CREATED, 5L));
        assertEquals("1970-01-01 04:00:00", StoredMoments.forWrite(dubai().cast("ts", "timestamp"), "ts", 0L));
    }

    @Test
    void writeMapIsANewMapInTheSameOrderAndTheInputIsUnchanged() {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("name", "n");
        input.put(CREATED, NOON);
        input.put("updated_at", null);

        Map<String, Object> result = StoredMoments.forWrite(dubai(), input);

        assertEquals(Arrays.asList("name", CREATED, "updated_at"), new ArrayList<>(result.keySet()));
        assertEquals(NOON_TEXT, result.get(CREATED));
        assertSame(NOON, input.get(CREATED));
        assertNotSame(input, result);
    }

    @Test
    void writeRowsGiveNewMapsInANewList() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put(CREATED, NOON);
        List<Map<String, Object>> rows = List.of(row);

        List<Map<String, Object>> result = StoredMoments.forWriteRows(dubai(), rows);

        assertEquals(NOON_TEXT, result.get(0).get(CREATED));
        assertNotSame(row, result.get(0));
        assertSame(NOON, row.get(CREATED));
    }

    // ---- error details and locale ----

    @Test
    void theErrorNamesTheModelAndColumnAndNeverTheValue() {
        Instant secret = Instant.parse("2031-05-06T07:08:09.123456789Z");

        DiwanDatabaseException failure = assertCode(NOT_STORABLE,
                () -> StoredMoments.equality(dubai(), CREATED, secret));

        assertEquals(Cfg.class.getName(), failure.context().get("model"));
        assertEquals(CREATED, failure.context().get("column"));
        assertFalse(failure.getMessage().contains("2031"));
        assertFalse(failure.getMessage().contains("123456789"));
        assertTrue(failure.getMessage().contains("yyyy-MM-dd HH:mm:ss"));
    }

    @Test
    void nonAsciiFoldingNamesStayRaw() {
        Locale saved = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            Cfg model = dubai().createdColumn("signed_at").table("bookings");

            Object dotless = StoredMoments.equality(model, "s\u0131gned_at", NOON);
            Object dotlessTable = StoredMoments.equality(model, "book\u0131ngs.signed_at", NOON);
            Object longS = StoredMoments.equality(model, "\u017Figned_at", NOON);
            Object plain = StoredMoments.equality(model, "signed_at", NOON);

            assertSame(NOON, dotless);
            assertSame(NOON, dotlessTable);
            assertSame(NOON, longS);
            assertEquals(NOON_TEXT, plain);
        } finally {
            Locale.setDefault(saved);
        }
    }

    @Test
    void aKelvinSignOperatorPassesThroughUnderATurkishLocale() {
        Locale saved = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));

            Comparison kelvin = StoredMoments.comparison(dubai(), CREATED, "<K", NOON);

            assertEquals("<K", kelvin.operator());
            assertSame(NOON, kelvin.value());
        } finally {
            Locale.setDefault(saved);
        }
    }

    @Test
    void customCreatedAtColumnNamesConvertAndTheDefaultsDoNot() {
        Cfg model = dubai().createdColumn("born_at");

        assertEquals(NOON_TEXT, StoredMoments.equality(model, "born_at", NOON));
        assertSame(NOON, StoredMoments.equality(model, CREATED, NOON));
    }

    @Test
    void aNullUpdatedAtColumnResolvesWithoutFailing() {
        Cfg model = dubai().updatedColumn(null);

        assertEquals(NOON_TEXT, StoredMoments.equality(model, CREATED, NOON));
        assertSame(NOON, StoredMoments.equality(model, "updated_at", NOON));
    }

    /** A list that counts reads and changes after the first one. */
    static final class ChangingList extends java.util.AbstractList<Object> {
        private final List<Object> items = new ArrayList<>();
        int reads;

        ChangingList(Object... values) {
            items.addAll(Arrays.asList(values));
        }

        @Override
        public Iterator<Object> iterator() {
            reads++;
            List<Object> copy = new ArrayList<>(items);
            items.add(NOON.plusSeconds(99));
            return copy.iterator();
        }

        @Override
        public Object get(int index) {
            reads++;
            return items.get(index);
        }

        @Override
        public int size() {
            return items.size();
        }
    }

    @Test
    void betweenAndRowValuesReadAChangingCollectionOnce() {
        ChangingList range = new ChangingList(NOON, NOON.plusSeconds(1));
        ChangingList row = new ChangingList(NOON, NOON.plusSeconds(1));

        List<Object> between = StoredMoments.between(dubai(), CREATED, range).values();
        List<Object> values = StoredMoments.rowValues(dubai(), List.of(CREATED, CREATED), "=", row);

        assertEquals(1, range.reads);
        assertEquals(1, row.reads);
        assertEquals(2, between.size());
        assertEquals(2, values.size());
    }

    @Test
    void aNumberOnANonDateColumnStaysRaw() {
        NoZone model = new NoZone();

        assertEquals(5L, StoredMoments.equality(model, "name", 5L));
        assertEquals(5L, StoredMoments.datePart(model, "name", 5L));
    }
}
