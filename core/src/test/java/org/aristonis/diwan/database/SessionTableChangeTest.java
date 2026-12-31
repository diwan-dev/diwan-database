// --- about start ---
// desc: Tests that table changes reported on a session connection wait for the commit of the
//   session's own transaction.
// outline: SessionTableChangeTest
// --- about end ---
package org.aristonis.diwan.database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.aristonis.diwan.database.event.ConnectionListener;
import org.aristonis.diwan.database.event.TablesChanged;
import org.aristonis.diwan.database.event.TransactionEvent;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.Test;

/** Reports made through the session connection while its own transaction runs. */
class SessionTableChangeTest {

    private final FakeDriver driver = new FakeDriver();
    private final List<TablesChanged> events = new ArrayList<>();

    private Connection connection() {
        Connection db = Connection.builder().name("main").driver(driver).build();
        db.events().onTablesChanged(events::add);
        return db;
    }

    private List<String> tables() {
        List<String> tables = new ArrayList<>();
        for (TablesChanged event : events) {
            tables.addAll(event.tables());
        }
        return tables;
    }

    @Test
    void firesOnceAfterTheCommit() {
        connection().session(session -> {
            session.transaction(tx -> {
                session.tablesChanged("bookings");
                session.tablesChanged("bookings");
                assertTrue(events.isEmpty());
                return null;
            });
            assertEquals(1, events.size());
            return null;
        });

        assertEquals(Arrays.asList("bookings"), tables());
    }

    @Test
    void neverFiresWhenTheTransactionRollsBack() {
        Connection db = connection();

        assertThrows(IllegalStateException.class, () -> db.session(session -> session.transaction(tx -> {
            session.tablesChanged("bookings");
            throw new IllegalStateException("fails");
        })));

        assertTrue(events.isEmpty());
    }

    @Test
    void dropsAReportMadeInARolledBackSavepoint() {
        connection().session(session -> session.transaction(tx -> {
            session.tablesChanged("bookings");
            assertThrows(IllegalStateException.class, () -> tx.transaction(inner -> {
                session.tablesChanged("payments");
                throw new IllegalStateException("inner fails");
            }));
            return null;
        }));

        assertEquals(Arrays.asList("bookings"), tables());
    }

    @Test
    void firesAtOnceInsideAnExternalTransaction() {
        driver.insideExternalTransaction();

        connection().session(session -> session.transaction(tx -> {
            session.tablesChanged("bookings");
            assertEquals(1, events.size());
            return null;
        }));

        assertEquals(1, events.size());
    }

    @Test
    void aWatchedTableReportedOnTheSessionRunsItsHooksNowAndFiresAfterTheCommit() {
        Connection db = connection();
        List<String> hooked = new ArrayList<>();
        db.events().onRowsChanged((tx, change) -> hooked.add(change.table()));

        db.session(session -> {
            session.transaction(tx -> {
                session.tablesChanged("bookings");
                assertEquals(Arrays.asList("bookings"), hooked);
                assertTrue(events.isEmpty());
                return null;
            });
            assertEquals(1, events.size());
            return null;
        });

        assertEquals(Arrays.asList("bookings"), tables());
        assertTrue(driver.calls().contains("savepoint diwan_2"), driver.calls().toString());
        assertEquals(1, Collections.frequency(driver.calls(), "begin"));
    }

    @Test
    void aWatchedTableReportedOnTheSessionNeverFiresWhenTheTransactionRollsBack() {
        Connection db = connection();
        List<String> committed = new ArrayList<>();
        db.events().onRowsChanged((tx, change) -> tx.afterCommit(() -> committed.add(change.table())));

        assertThrows(IllegalStateException.class, () -> db.session(session -> session.transaction(tx -> {
            session.tablesChanged("bookings");
            throw new IllegalStateException("fails");
        })));

        assertTrue(events.isEmpty());
        assertTrue(committed.isEmpty());
    }

    @Test
    void aReportFromABeginningListenerIsDropped() {
        Connection db = connection();

        Throwable refused = reportWhileBeginning(db);

        assertNull(refused);
        assertTrue(events.isEmpty());
    }

    @Test
    void aReportOfAWatchedTableFromABeginningListenerIsRefused() {
        Connection db = connection();
        List<String> hooked = new ArrayList<>();
        db.events().onRowsChanged((tx, change) -> hooked.add(change.table()));

        Throwable refused = reportWhileBeginning(db);

        assertEquals(DiwanDatabaseErrorCode.TRANSACTION_ALREADY_ACTIVE,
                ((DiwanDatabaseException) refused).errorCode());
        assertTrue(hooked.isEmpty());
        assertTrue(events.isEmpty());
    }

    // Reports "bookings" on the session from the listener of its own begin; returns what that threw.
    private Throwable reportWhileBeginning(Connection db) {
        AtomicReference<Connection> held = new AtomicReference<>();
        AtomicReference<Throwable> thrown = new AtomicReference<>();
        db.events().addListener(new ConnectionListener() {
            @Override
            public void transactionBeginning(TransactionEvent event) {
                try {
                    held.get().tablesChanged("bookings");
                } catch (DiwanDatabaseException refused) {
                    thrown.set(refused);
                }
            }
        });
        db.session(session -> {
            held.set(session);
            return session.transaction(tx -> null);
        });
        return thrown.get();
    }

    @Test
    void firesAtOnceAgainOnceTheTransactionEnded() {
        connection().session(session -> {
            session.transaction(tx -> null);
            session.tablesChanged("bookings");
            assertEquals(1, events.size());
            return null;
        });
    }
}
