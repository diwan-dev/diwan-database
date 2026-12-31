// --- about start ---
// desc: Tests which writes reach the row hooks around withoutRowChanges, callbacks and listeners,
//   and that a hook never calls itself through its own callback.
// outline: RowHookMarksTest
// --- about end ---
package org.aristonis.diwan.database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.aristonis.diwan.database.event.ConnectionListener;
import org.aristonis.diwan.database.event.TransactionEvent;
import org.aristonis.diwan.database.internal.RowChanges;
import org.junit.jupiter.api.Test;

/** A raw table report stands for the write here, as it reaches the hooks the same way. */
class RowHookMarksTest {

    private final FakeDriver driver = new FakeDriver();
    private final List<String> seen = new ArrayList<>();
    private final Connection db = Connection.builder().name("main").driver(driver)
            .threadBoundTransactions(true).build();

    private void watch() {
        db.events().onRowsChanged((tx, change) -> seen.add(change.table()));
    }

    @Test
    void anAfterCommitWriteReachesTheHookWhenTheCommitIsInsideTheSwitch() {
        watch();

        db.events().withoutRowChanges(() -> {
            db.transaction(tx -> {
                tx.afterCommit(() -> db.tablesChanged("after_commit"));
                tx.tablesChanged("inside");
                return null;
            });
            db.tablesChanged("later");
        });

        assertEquals(Collections.singletonList("after_commit"), seen);
    }

    @Test
    void anAfterRollbackWriteReachesTheHookWhenTheRollbackIsInsideTheSwitch() {
        watch();

        db.events().withoutRowChanges(() -> {
            assertThrows(IllegalStateException.class, () -> db.transaction(tx -> {
                tx.afterRollback(() -> db.tablesChanged("after_rollback"));
                throw new IllegalStateException("no");
            }));
        });

        assertEquals(Collections.singletonList("after_rollback"), seen);
    }

    @Test
    void anAfterCommitOutsideATransactionIsNotCoveredByTheSwitch() {
        watch();

        db.events().withoutRowChanges(() -> db.afterCommit(() -> db.tablesChanged("at_once")));

        assertEquals(Collections.singletonList("at_once"), seen);
    }

    @Test
    void aTableChangeHandlerWriteReachesTheHookWhenTheCommitIsInsideTheSwitch() {
        watch();
        AtomicBoolean isWritten = new AtomicBoolean();
        db.events().onTablesChanged(event -> {
            if (!isWritten.getAndSet(true)) {
                db.tablesChanged("from_handler");
            }
        });

        db.events().withoutRowChanges(() -> {
            db.transaction(tx -> {
                tx.tablesChanged("inside");
                return null;
            });
        });

        assertEquals(Collections.singletonList("from_handler"), seen);
    }

    @Test
    void aCommittedListenerWriteReachesTheHookWhenTheCommitIsInsideTheSwitch() {
        watch();
        AtomicBoolean isWritten = new AtomicBoolean();
        db.events().addListener(new ConnectionListener() {
            @Override
            public void transactionCommitted(TransactionEvent event) {
                if (!isWritten.getAndSet(true)) {
                    db.tablesChanged("from_listener");
                }
            }
        });

        db.events().withoutRowChanges(() -> {
            db.transaction(tx -> null);
        });

        assertEquals(Collections.singletonList("from_listener"), seen);
    }

    @Test
    void theSwitchIsBackAfterACallbackThatThrows() {
        watch();

        db.events().withoutRowChanges(() -> {
            assertThrows(IllegalStateException.class, () -> db.transaction(tx -> {
                tx.afterCommit(() -> {
                    throw new IllegalStateException("callback");
                });
                return null;
            }));
            db.tablesChanged("later");
        });

        assertEquals(Collections.emptyList(), seen);
    }

    @Test
    void theSwitchIsBackAfterACallbackThatThrowsOutsideATransaction() {
        watch();

        db.events().withoutRowChanges(() -> {
            assertThrows(IllegalStateException.class, () -> db.afterCommit(() -> {
                throw new IllegalStateException("callback");
            }));
            db.tablesChanged("later");
        });

        assertEquals(Collections.emptyList(), seen);
    }

    @Test
    void aHooksOwnAfterCommitDoesNotCallTheHookAgain() {
        db.events().onRowsChanged((tx, change) -> {
            seen.add(change.table());
            tx.transaction(inner -> {
                inner.afterCommit(() -> db.tablesChanged("orders"));
                return null;
            });
        });

        db.tablesChanged("orders");

        assertEquals(Collections.singletonList("orders"), seen);
    }

    @Test
    void aCallbackRegisteredOutsideAHookStillReachesItAfterTheHookRan() {
        watch();

        db.transaction(tx -> {
            tx.tablesChanged("first");
            tx.afterCommit(() -> db.tablesChanged("second"));
            return null;
        });

        assertEquals(Arrays.asList("first", "second"), seen);
    }

    @Test
    void withoutHooksAReportOpensNoTransaction() {
        db.tablesChanged("orders");

        assertFalse(driver.calls().contains("begin"), driver.calls().toString());
    }

    @Test
    void withoutHooksAWrappedConnectionIsNotWatched() {
        Connection wrapped = (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                new Class<?>[] {Connection.class}, (proxy, method, arguments) -> null);

        assertFalse(RowChanges.isWatched(wrapped, "orders as o"));
    }
}
