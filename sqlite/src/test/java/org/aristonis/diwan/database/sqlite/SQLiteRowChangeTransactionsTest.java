// --- about start ---
// desc: Tests that a watched write and what its hook writes commit or roll back together on a
//   real SQLite file, in every kind of transaction.
// outline: aFailureCaughtInsideATransactionUndoesOnlyThatWrite, aWatchedWriteWaitsForAnotherWriter
// --- about end ---
package org.aristonis.diwan.database.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.TransactionScope;
import org.aristonis.diwan.database.event.ConnectionListener;
import org.aristonis.diwan.database.event.RowChangeKind;
import org.aristonis.diwan.database.event.RowsChanged;
import org.aristonis.diwan.database.event.TableChangeKind;
import org.aristonis.diwan.database.event.TablesChanged;
import org.aristonis.diwan.database.event.TransactionEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

/**
 * The hook writes one row of {@code outbox} for every change, on the connection it is given; the
 * tests count what stays of the data and of the outbox.
 */
class SQLiteRowChangeTransactionsTest {

    @TempDir
    Path folder;

    private final List<RowsChanged> changes = new ArrayList<>();
    private final List<TablesChanged> tableEvents = new ArrayList<>();
    private final AtomicBoolean isFailing = new AtomicBoolean();
    private final List<String> order = new ArrayList<>();
    private Connection db;

    private Connection open(boolean isBound, boolean isStrict) {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + folder.resolve("tx.db"));
        db = Connection.builder().name("sqlite").dataSource(dataSource)
                .threadBoundTransactions(isBound).strictTransactions(isStrict).build();
        db.statement("create table if not exists orders (id integer primary key, status text)");
        db.statement("create table if not exists outbox (id integer primary key, topic text)");
        db.events().onRowsChanged((tx, change) -> {
            changes.add(change);
            SQLiteQuery.of(tx).table("outbox")
                    .insert(Collections.singletonMap("topic", change.table()));
            tx.afterCommit(() -> order.add("hook after commit"));
            if (isFailing.get()) {
                throw new IllegalStateException("no log");
            }
        });
        db.events().onTablesChanged(tableEvents::add);
        return db;
    }

    private Connection open() {
        return open(true, true);
    }

    private static void place(Connection connection) {
        SQLiteQuery.of(connection).table("orders")
                .insert(Collections.singletonMap("status", "new"));
    }

    private long count(String table) {
        return ((Number) db.scalar("select count(*) from " + table).orElseThrow()).longValue();
    }

    private void assertKept(long orders, long outbox) {
        assertEquals(orders, count("orders"), "orders");
        assertEquals(outbox, count("outbox"), "outbox");
    }

    @Test
    void aWriteOutsideATransactionCommitsItsRowAndTheOutboxTogether() {
        open();

        place(db);

        assertKept(1, 1);
        assertEquals(1, changes.size());
    }

    @Test
    void aFailingHookOutsideATransactionKeepsNeitherAndAnnouncesNothing() {
        open();
        isFailing.set(true);

        assertThrows(IllegalStateException.class, () -> place(db));

        assertKept(0, 0);
        assertTrue(tableEvents.isEmpty());
        assertTrue(order.isEmpty());
    }

    @Test
    void aFailureCaughtInsideATransactionUndoesOnlyThatWrite() {
        open();

        db.transaction(tx -> {
            place(tx);
            isFailing.set(true);
            assertThrows(IllegalStateException.class, () -> place(tx));
            return null;
        });

        assertKept(1, 1);
    }

    @Test
    void aRolledBackTransactionTakesTheOutboxWithIt() {
        open();

        assertThrows(IllegalStateException.class, () -> db.transaction(tx -> {
            place(tx);
            throw new IllegalStateException("rule");
        }));

        assertKept(0, 0);
    }

    @Test
    void aRolledBackSavepointTakesOnlyItsOwnOutboxRows() {
        open();

        db.transaction(tx -> {
            place(tx);
            assertThrows(IllegalStateException.class, () -> tx.transaction(inner -> {
                place(inner);
                throw new IllegalStateException("rule");
            }));
            return null;
        });

        assertKept(1, 1);
    }

    @Test
    void aTransactionScopeThatCatchesAHookFailureCommitsTheRest() {
        open();

        try (TransactionScope scope = db.beginTransaction()) {
            place(scope);
            isFailing.set(true);
            assertThrows(IllegalStateException.class, () -> place(scope));
            scope.commit();
        }

        assertKept(1, 1);
        assertEquals(Collections.singletonList("hook after commit"), order);
    }

    @Test
    void aJoinedTransactionTakesTheRootWriteAndUndoesAFailedOne() {
        open();

        try (TransactionScope scope = db.beginJoinedTransaction()) {
            isFailing.set(true);
            assertThrows(IllegalStateException.class, () -> place(db));
            scope.commit();
        }

        assertKept(0, 0);
        assertTrue(tableEvents.isEmpty());
        assertTrue(order.isEmpty());
    }

    @Test
    void aCursorTheFailedHookLeftOpenDoesNotKeepTheTableBusy() {
        open();
        db.events().onRowsChanged((tx, change) -> {
            tx.cursor("select id from orders").iterator().next();
            throw new IllegalStateException("no log");
        });

        db.transaction(tx -> {
            assertThrows(IllegalStateException.class, () -> place(tx));
            tx.statement("drop table orders");
            return null;
        });
    }

    @Test
    void aSessionAndAnUnboundConnectionKeepWriteAndOutboxTogether() {
        for (boolean isStrict : Arrays.asList(true, false)) {
            open(false, isStrict);
            long before = count("orders");

            db.transaction(tx -> {
                place(tx);
                return null;
            });
            db.session(held -> {
                place(held);
                return null;
            });
            place(db);

            assertKept(before + 3, before + 3);
        }
    }

    @Test
    void aHookThatWritesThroughTheRootDoesNotCallItself() {
        open();
        db.events().onRowsChanged((tx, change) -> SQLiteQuery.of(db).table("outbox")
                .insert(Collections.singletonMap("topic", "root")));

        place(db);

        assertKept(1, 2);
        assertEquals(1, changes.size());
    }

    @Test
    void aWriteMadeByATableChangeListenerReachesTheHook() {
        open();
        AtomicBoolean isDone = new AtomicBoolean();
        db.events().onTablesChanged(event -> {
            if (!isDone.getAndSet(true)) {
                place(db);
            }
        });

        place(db);

        assertEquals(2, changes.size());
        assertKept(2, 2);
    }

    @Test
    void aWriteOfACommittingListenerReachesTheHookAndItsFailureUndoesIt() {
        open();
        AtomicBoolean isDone = new AtomicBoolean();
        db.events().addListener(new ConnectionListener() {
            @Override
            public void transactionCommitting(TransactionEvent event) {
                if (!isDone.getAndSet(true)) {
                    isFailing.set(true);
                    place(db);
                }
            }
        });

        assertThrows(RuntimeException.class, () -> db.transaction(tx -> null));

        assertEquals(1, changes.size());
        assertKept(0, 0);
    }

    @Test
    void aCommittingListenerThatThrowsUndoesTheWrite() {
        open();
        db.events().addListener(new ConnectionListener() {
            @Override
            public void transactionCommitting(TransactionEvent event) {
                throw new IllegalStateException("committing");
            }
        });

        assertThrows(RuntimeException.class, () -> place(db));

        assertKept(0, 0);
    }

    @Test
    void aCommittedListenerThatThrowsDoesNotUndoTheWrite() {
        open();
        db.events().addListener(new ConnectionListener() {
            @Override
            public void transactionCommitted(TransactionEvent event) {
                throw new IllegalStateException("committed");
            }
        });

        assertThrows(RuntimeException.class, () -> place(db));

        assertKept(1, 1);
    }

    @Test
    void aWatchedWriteWaitsForAnotherWriter() throws Exception {
        Connection holder = open();
        Connection waiter = open();
        CountDownLatch isStarted = new CountDownLatch(1);
        ExecutorService other = Executors.newSingleThreadExecutor();
        try (TransactionScope scope = holder.beginTransaction()) {
            scope.insert("insert into orders (status) values ('held')");
            Future<?> waiting = other.submit(() -> {
                isStarted.countDown();
                place(waiter);
            });
            assertTrue(isStarted.await(5, TimeUnit.SECONDS));
            // Time for the write to reach the lock while it is still held.
            Thread.sleep(300);
            scope.commit();
            waiting.get(10, TimeUnit.SECONDS);
        } finally {
            other.shutdownNow();
        }

        assertKept(2, 1);
    }

    @Test
    void aCursorTheHookLeftOpenIsClosedWithItsWriteOnATransactionScope() {
        open();
        db.events().onRowsChanged((tx, change) ->
                tx.cursor("select id from orders").iterator().next());

        try (TransactionScope scope = db.beginTransaction()) {
            place(scope);
            place(scope);
            scope.commit();
        }

        assertKept(2, 2);
    }

    @Test
    void aSkippedTableIgnoresCaseAndEachHookGetsItsOwnTables() {
        open();
        List<String> others = new ArrayList<>();
        db.events().onRowsChangedExcept(Collections.singletonList("ORDERS"),
                (tx, change) -> others.add(change.table()));

        place(db);
        SQLiteQuery.of(db).table("outbox").insert(Collections.singletonMap("topic", "direct"));

        assertEquals(Collections.singletonList("outbox"), others);
        assertEquals(Arrays.asList("orders", "outbox"), Arrays.asList(changes.get(0).table(),
                changes.get(1).table()));
    }

    @Test
    void switchedOffHooksStillLeaveTableChangesAndComeBackAfterAFailure() {
        open();

        Runnable failing = () -> {
            db.events().withoutRowChanges(() -> place(db));
            place(db);
            throw new IllegalStateException("rule");
        };

        assertThrows(IllegalStateException.class,
                () -> db.events().withoutRowChanges(failing));
        place(db);

        assertEquals(1, changes.size());
        assertEquals(3, tableEvents.size());
        assertKept(3, 1);
    }

    @Test
    void aRawSqlReportReachesTheHookAfterTheCommitWithoutKeys() {
        open();

        db.transaction(tx -> {
            tx.insert("insert into orders (status) values ('raw')");
            tx.tablesChanged("orders");
            return null;
        });

        assertEquals(RowChangeKind.AFFECTED, changes.get(0).kind());
        assertTrue(changes.get(0).keys().isEmpty());
        assertEquals(1, tableEvents.size());
        assertTrue(tableEvents.get(0).kinds("orders").contains(TableChangeKind.DELETED));
        assertKept(1, 1);
    }
}
