// --- about start ---
// desc: Tests that a redacted failed-query event gives away no bound value, and leaves the
//   original event and exception as they were.
// --- about end ---
package org.aristonis.diwan.database;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import org.aristonis.diwan.database.driver.DataReason;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.event.ConnectionListener;
import org.aristonis.diwan.database.event.QueryFailed;
import org.aristonis.diwan.database.exception.DriverException;
import org.aristonis.diwan.database.exception.ForeignKeyViolationException;
import org.aristonis.diwan.database.exception.QueryException;
import org.aristonis.diwan.database.exception.UniqueConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** What {@link QueryFailed#redacted()} hands on: the same failure, with no way back to a bound value. */
class QueryFailedRedactionTest {

    private static final String SECRET = "x@y.test";
    private static final String DATABASE_TEXT = "Detail: Key (email)=(" + SECRET + ") already exists";
    private static final String SQL = "insert into users (email) values (?)";
    private static final String SELECT = "select * from users where email = ?";
    private static final String STATE = "23505";
    private static final String HINT = " Try another.";
    private static final int VENDOR_CODE = 7;

    private RecordingListener listener = new RecordingListener();

    private Connection connection(FakeDriver driver, boolean isShown, boolean isSanitized) {
        return Connection.builder().name("main").driver(driver).listener(listener)
                .showBindingsInErrors(isShown).sanitizeDriverCause(isSanitized).build();
    }

    private static SQLException rawFailure() {
        SQLException raw = new SQLException(DATABASE_TEXT, STATE, VENDOR_CODE);
        raw.setNextException(new SQLException("next: " + DATABASE_TEXT, STATE, VENDOR_CODE));
        return raw;
    }

    private static DriverException driverFailure(String state, DriverFailureKind... kinds) {
        EnumSet<DriverFailureKind> set = EnumSet.noneOf(DriverFailureKind.class);
        Collections.addAll(set, kinds);
        return new DriverException("driver failure " + state, state, VENDOR_CODE, DATABASE_TEXT, rawFailure(), set);
    }

    // Suppressed values at two levels, as a failing cleanup inside a failing cleanup leaves them.
    private static DriverException driverFailureWithSuppressed(DriverFailureKind... kinds) {
        DriverException failure = driverFailure(STATE, kinds)
                .withDataReason(DataReason.INVALID_VALUE).withHint(HINT);
        RuntimeException outer = new IllegalStateException("cleanup of " + SECRET);
        outer.addSuppressed(new QueryException("other", SELECT, Arrays.<Object>asList(SECRET),
                driverFailure(STATE), true));
        failure.addSuppressed(outer);
        failure.addSuppressed(new SQLException("close: " + DATABASE_TEXT, STATE, VENDOR_CODE));
        return failure;
    }

    private QueryFailed failInsert(DriverException failure, boolean isShown, boolean isSanitized) {
        FakeDriver driver = new FakeDriver().failsOn(SQL, failure);
        listener = new RecordingListener();
        assertThrows(QueryException.class, () -> connection(driver, isShown, isSanitized).insert(SQL, SECRET));
        return listener.failed().get(0);
    }

    /** The content of a failure, without object identities. */
    private static List<String> content(Throwable failure) {
        List<String> lines = new ArrayList<>();
        for (Throwable link : ReachableValues.throwables(failure)) {
            String line = link.getClass().getName() + " | " + link.getMessage() + " | "
                    + Arrays.toString(link.getStackTrace());
            if (link instanceof SQLException) {
                line += " | " + ((SQLException) link).getSQLState() + " " + ((SQLException) link).getErrorCode();
            }
            lines.add(line);
        }
        return lines;
    }

    @ParameterizedTest
    @CsvSource({"false,false", "false,true", "true,false", "true,true"})
    void noBoundValueCanBeReachedForAnyTypeOfFailure(boolean isShown, boolean isSanitized) {
        DriverFailureKind[][] types = {
                {}, {DriverFailureKind.UNIQUE_VIOLATION}, {DriverFailureKind.FOREIGN_KEY_VIOLATION}};
        for (DriverFailureKind[] kinds : types) {
            QueryFailed event = failInsert(driverFailureWithSuppressed(kinds), isShown, isSanitized);

            QueryFailed redacted = event.redacted();

            assertEquals(Collections.emptyList(), ReachableValues.find(redacted, SECRET));
            assertSame(event.exception().getClass(), redacted.exception().getClass());
        }
    }

    @Test
    void keepsTheExceptionTypeOfAConstraintViolation() {
        QueryException unique = failInsert(driverFailure(STATE, DriverFailureKind.UNIQUE_VIOLATION), false, false)
                .redacted().exception();
        QueryException foreignKey = failInsert(
                driverFailure(STATE, DriverFailureKind.FOREIGN_KEY_VIOLATION), false, false).redacted().exception();

        assertSame(UniqueConstraintViolationException.class, unique.getClass());
        assertSame(ForeignKeyViolationException.class, foreignKey.getClass());
    }

    @ParameterizedTest
    @CsvSource({"false", "true"})
    void keepsEverythingThatHoldsNoValue(boolean isSanitized) {
        QueryFailed event = failInsert(
                driverFailureWithSuppressed(DriverFailureKind.DATA_EXCEPTION), false, isSanitized);
        QueryException original = event.exception();

        QueryException copy = event.redacted().exception();

        assertNotSame(original, copy);
        assertEquals(original.getMessage(), copy.getMessage());
        assertEquals(original.errorCode(), copy.errorCode());
        assertEquals(original.context(), copy.context());
        assertEquals(original.error(), copy.error());
        assertEquals(original.sqlState(), copy.sqlState());
        assertEquals(original.vendorCode(), copy.vendorCode());
        assertEquals(original.dataReason(), copy.dataReason());
        assertEquals("main", copy.getConnectionName());
        assertEquals(SQL, copy.getSql());
        assertEquals(Arrays.<Object>asList("?"), copy.getBindings());
        assertArrayEquals(original.getStackTrace(), copy.getStackTrace());
        DriverException before = (DriverException) original.getCause();
        DriverException after = (DriverException) copy.getCause();
        assertEquals(before.getMessage(), after.getMessage());
        assertEquals(before.context(), after.context());
        assertEquals(before.hint(), after.hint());
        assertEquals(before.isFromServer(), after.isFromServer());
        assertFalse(after.databaseMessage().isPresent());
        assertArrayEquals(before.getStackTrace(), after.getStackTrace());
    }

    @Test
    void copiesTheCausesAndSuppressedExceptionsWithTheirClassNameStateAndVendorCode() {
        QueryException copy = failInsert(driverFailureWithSuppressed(), false, false).redacted().exception();

        SQLException raw = (SQLException) copy.getCause().getCause();
        Throwable[] suppressed = copy.getCause().getSuppressed();

        assertEquals(SQLException.class.getName(), raw.getMessage());
        assertEquals(STATE, raw.getSQLState());
        assertEquals(VENDOR_CODE, raw.getErrorCode());
        assertEquals(SQLException.class.getName(), raw.getNextException().getMessage());
        assertEquals(IllegalStateException.class.getName(), suppressed[0].getMessage());
        SQLException nested = (SQLException) suppressed[0].getSuppressed()[0];
        assertEquals(QueryException.class.getName(), nested.getMessage());
        assertEquals(STATE, nested.getSQLState());
        assertEquals(VENDOR_CODE, nested.getErrorCode());
    }

    @ParameterizedTest
    @CsvSource({"false", "true"})
    void anUnknownFailureKeepsItsCauseType(boolean isSanitized) {
        QueryFailed event = failInsert(driverFailure(STATE), false, isSanitized);

        QueryException copy = event.redacted().exception();

        assertEquals(SQLException.class.getName(), copy.context().get("causeType"));
        assertEquals(SQLException.class.getName(), ((DriverException) copy.getCause()).context().get("causeType"));
    }

    @Test
    void redactingTwiceGivesTheSameContent() {
        QueryFailed once = failInsert(driverFailureWithSuppressed(), true, false).redacted();

        QueryFailed twice = once.redacted();

        assertEquals(content(once.exception()), content(twice.exception()));
        assertEquals(once.bindings(), twice.bindings());
    }

    @Test
    void leavesTheOriginalEventAndExceptionAsTheyWere() {
        DriverException failure = driverFailureWithSuppressed(DriverFailureKind.UNIQUE_VIOLATION);
        QueryFailed event = failInsert(failure, true, false);
        QueryException original = event.exception();
        List<String> before = content(original);

        event.redacted();

        assertEquals(before, content(original));
        assertSame(failure, original.getCause());
        assertEquals(Arrays.<Object>asList(SECRET), event.bindings());
        assertEquals(Arrays.<Object>asList(SECRET), original.getBindings());
        assertEquals(DATABASE_TEXT, failure.databaseMessage().orElse(null));
        assertTrue(original.getMessage().contains(SECRET));
    }

    @Test
    void aFailedCursorIsRedacted() {
        FakeDriver driver = new FakeDriver().failsOn(SELECT, driverFailure(STATE));
        assertThrows(QueryException.class, () -> connection(driver, true, false).cursor(SELECT, SECRET));

        QueryFailed redacted = listener.failed().get(0).redacted();

        assertEquals(QueryKind.CURSOR, redacted.kind());
        assertEquals(Collections.emptyList(), ReachableValues.find(redacted, SECRET));
    }

    @ParameterizedTest
    @CsvSource({"false", "true"})
    void theFirstFailureOfALostConnectionRetryIsRedactedToo(boolean isSanitized) {
        FakeDriver driver = new FakeDriver()
                .failsTimes(SELECT, driverFailure("08006", DriverFailureKind.CONNECTION_LOST), 2);
        assertThrows(QueryException.class, () -> connection(driver, true, isSanitized).select(SELECT, SECRET));
        QueryFailed event = listener.failed().get(0);
        assertEquals(1, event.exception().getSuppressed().length);

        QueryFailed redacted = event.redacted();

        assertEquals(1, redacted.exception().getSuppressed().length);
        assertEquals(Collections.emptyList(), ReachableValues.find(redacted, SECRET));
    }

    @Test
    void aListenerExceptionThatCarriesTheValueIsRedacted() {
        ConnectionListener failing = new ConnectionListener() {
            @Override
            public void queryFailed(QueryFailed event) {
                throw new IllegalStateException("could not report " + SECRET);
            }
        };
        FakeDriver driver = new FakeDriver().failsOn(SQL, driverFailure(STATE));
        Connection db = Connection.builder().name("main").driver(driver)
                .listener(failing).listener(listener).build();
        assertThrows(QueryException.class, () -> db.insert(SQL, SECRET));

        QueryFailed redacted = listener.failed().get(0).redacted();

        assertEquals(1, redacted.exception().getSuppressed().length);
        assertEquals(Collections.emptyList(), ReachableValues.find(redacted, SECRET));
    }
}
