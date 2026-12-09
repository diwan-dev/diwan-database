// --- about start ---
// desc: Tests that event constructors refuse invalid transaction levels and negative times.
// --- about end ---
package org.aristonis.diwan.database.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.Arrays;
import java.util.Collections;
import org.aristonis.diwan.database.QueryKind;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.exception.DriverException;
import org.aristonis.diwan.database.exception.QueryException;
import org.junit.jupiter.api.Test;

/** The events refuse values no running connection can produce. */
class EventConstructorGuardsTest {

    @Test
    void aTransactionEventBelowLevelOneIsRefused() {
        DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                () -> new TransactionEvent("main", 0, false));

        assertEquals(DiwanDatabaseErrorCode.INVALID_TRANSACTION_LEVEL, error.errorCode());
    }

    @Test
    void aQueryExecutedEventWithANegativeLevelIsRefused() {
        DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class, () -> new QueryExecuted("main",
                QueryKind.SELECT, "select 1", Arrays.asList(), Duration.ZERO, -1));

        assertEquals(DiwanDatabaseErrorCode.INVALID_TRANSACTION_LEVEL, error.errorCode());
    }

    @Test
    void aQueryExecutedEventWithANegativeTimeIsRefused() {
        DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class, () -> new QueryExecuted("main",
                QueryKind.SELECT, "select 1", Arrays.asList(), Duration.ofMillis(-1), 0));

        assertEquals(DiwanDatabaseErrorCode.INVALID_DURATION, error.errorCode());
    }

    @Test
    void aQueryFailedEventWithANegativeLevelOrTimeIsRefused() {
        QueryException exception = new QueryException("main", "select 1", Arrays.asList(),
                new DriverException("failure", Collections.<DriverFailureKind>emptySet(), null), false);

        DiwanDatabaseException level = assertThrows(DiwanDatabaseException.class, () -> new QueryFailed("main",
                QueryKind.SELECT, "select 1", Arrays.asList(), Duration.ZERO, -1, exception));
        DiwanDatabaseException time = assertThrows(DiwanDatabaseException.class, () -> new QueryFailed("main",
                QueryKind.SELECT, "select 1", Arrays.asList(), Duration.ofMillis(-1), 0, exception));

        assertEquals(DiwanDatabaseErrorCode.INVALID_TRANSACTION_LEVEL, level.errorCode());
        assertEquals(DiwanDatabaseErrorCode.INVALID_DURATION, time.errorCode());
    }
}
