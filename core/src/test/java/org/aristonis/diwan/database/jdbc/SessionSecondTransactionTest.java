// --- about start ---
// desc: Tests that a session connection refuses a second transaction while one of its own runs,
//   and allows the next one as soon as that one has ended.
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.event.ConnectionListener;
import org.aristonis.diwan.database.event.TransactionEvent;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.query.Processor;
import org.aristonis.diwan.database.query.QueryFactory;
import org.aristonis.diwan.database.query.QueryGrammar;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SessionSecondTransactionTest {

    private static final int SQLITE_BUSY = 5;

    @TempDir
    Path folder;

    private RecordingSqliteSource source;
    private Connection db;

    @BeforeEach
    void createTable() throws SQLException {
        source = new RecordingSqliteSource(folder.resolve("session.db"));
        try (java.sql.Statement setup = source.independentConnection().createStatement()) {
            setup.execute("create table t (id integer primary key, v)");
        }
        db = Connection.builder().name("held").dataSource(source).build();
    }

    @AfterEach
    void closeSource() throws SQLException {
        source.close();
    }

    private static void insert(Connection connection, int id) {
        connection.insert("insert into t (id, v) values (" + id + ", 'a')");
    }

    private int count() {
        return ((Number) db.scalar("select count(*) from t").orElseThrow()).intValue();
    }

    private static void assertRefused(Connection session) {
        DiwanDatabaseException refused = assertThrows(DiwanDatabaseException.class,
                () -> session.transaction(tx -> {
                    insert(tx, 100);
                    return null;
                }));
        assertSame(DiwanDatabaseErrorCode.TRANSACTION_ALREADY_ACTIVE, refused.errorCode());
    }

    private static void insertInNewTransaction(Connection session, int id) {
        session.transaction(tx -> {
            insert(tx, id);
            return null;
        });
    }

    @Test
    void aFailureAfterTheRefusedCallLeavesNoRowOfTheOuterTransaction() {
        assertThrows(IllegalStateException.class, () -> db.session(s -> s.transaction(outer -> {
            insert(outer, 1);
            assertRefused(s);
            throw new IllegalStateException("outer fails");
        })));

        assertEquals(0, count());
    }

    @Test
    void theRefusalLeavingTheOuterCallbackRollsTheOuterTransactionBack() {
        DiwanDatabaseException refused = assertThrows(DiwanDatabaseException.class,
                () -> db.session(s -> s.transaction(outer -> {
                    insert(outer, 1);
                    insertInNewTransaction(s, 2);
                    return null;
                })));

        assertSame(DiwanDatabaseErrorCode.TRANSACTION_ALREADY_ACTIVE, refused.errorCode());
        assertEquals(0, count());
    }

    @Test
    void aCaughtRefusalLetsTheOuterTransactionCommit() {
        db.session(s -> s.transaction(outer -> {
            insert(outer, 1);
            assertRefused(s);
            insert(outer, 2);
            return null;
        }));

        assertEquals(2, count());
    }

    @Test
    void theCallWithAttemptsIsRefusedToo() {
        db.session(s -> s.transaction(outer -> {
            DiwanDatabaseException refused = assertThrows(DiwanDatabaseException.class,
                    () -> s.transaction(tx -> null, 3));
            assertSame(DiwanDatabaseErrorCode.TRANSACTION_ALREADY_ACTIVE, refused.errorCode());
            return null;
        }));
    }

    @Test
    void aSecondTransactionRunsAfterTheFirstCommitted() {
        db.session(s -> {
            insertInNewTransaction(s, 1);
            insertInNewTransaction(s, 2);
            return null;
        });

        assertEquals(2, count());
    }

    @Test
    void aSecondTransactionRunsAfterTheFirstRolledBack() {
        db.session(s -> {
            assertThrows(IllegalStateException.class, () -> s.transaction(tx -> {
                throw new IllegalStateException("first fails");
            }));
            insertInNewTransaction(s, 1);
            return null;
        });

        assertEquals(1, count());
    }

    @Test
    void aRetriedAttemptRunsAndStillRefusesASecondTransaction() {
        source.failNext("insert into t (id, v) values (1, 'a')", 1,
                new SQLException("database is locked", "", SQLITE_BUSY));
        AtomicInteger runs = new AtomicInteger();

        db.session(s -> s.transaction(tx -> {
            runs.incrementAndGet();
            assertRefused(s);
            insert(tx, 1);
            return null;
        }, 2));

        assertEquals(2, runs.get());
        assertEquals(1, count());
    }

    @Test
    void theCallbackConnectionStillNestsThroughASavepoint() {
        db.session(s -> s.transaction(outer -> {
            insert(outer, 1);
            outer.transaction(inner -> {
                insert(inner, 2);
                return null;
            });
            return null;
        }));

        assertEquals(2, count());
    }

    @Test
    void aCommittedListenerMayStartANewTransactionOnTheSession() {
        AtomicBoolean isStarted = new AtomicBoolean();

        db.session(s -> {
            db.events().addListener(new ConnectionListener() {
                @Override
                public void transactionCommitted(TransactionEvent event) {
                    if (isStarted.compareAndSet(false, true)) {
                        insertInNewTransaction(s, 2);
                    }
                }
            });
            insertInNewTransaction(s, 1);
            return null;
        });

        assertEquals(2, count());
    }

    @Test
    void aRolledBackListenerMayStartANewTransactionOnTheSession() {
        AtomicBoolean isStarted = new AtomicBoolean();

        db.session(s -> {
            db.events().addListener(new ConnectionListener() {
                @Override
                public void transactionRolledBack(TransactionEvent event) {
                    if (isStarted.compareAndSet(false, true)) {
                        insertInNewTransaction(s, 2);
                    }
                }
            });
            assertThrows(IllegalStateException.class, () -> s.transaction(tx -> {
                throw new IllegalStateException("fails");
            }));
            return null;
        });

        assertEquals(1, count());
    }

    @Test
    void anAfterCommitCallbackMayStartANewTransactionOnTheSession() {
        db.session(s -> s.transaction(tx -> {
            insert(tx, 1);
            tx.afterCommit(() -> insertInNewTransaction(s, 2));
            return null;
        }));

        assertEquals(2, count());
    }

    @Test
    void anAfterRollbackCallbackMayStartANewTransactionOnTheSession() {
        db.session(s -> {
            assertThrows(IllegalStateException.class, () -> s.transaction(tx -> {
                tx.afterRollback(() -> insertInNewTransaction(s, 2));
                throw new IllegalStateException("fails");
            }));
            return null;
        });

        assertEquals(1, count());
    }

    @Test
    void aWatchedWriteThroughTheSessionInsideItsTransactionIsRefused() {
        db.events().onRowsChanged((tx, change) -> { });
        db.insert("insert into t (id, v) values (1, 'a')");

        db.session(s -> s.transaction(tx -> {
            DiwanDatabaseException refused = assertThrows(DiwanDatabaseException.class,
                    () -> QueryFactory.of(s, new PlainGrammar(), new Processor()).table("t")
                            .where("id", 1).update(Collections.singletonMap("v", "changed")));
            assertSame(DiwanDatabaseErrorCode.TRANSACTION_ALREADY_ACTIVE, refused.errorCode());
            return null;
        }));

        assertEquals("a", db.scalar("select v from t").orElseThrow());
    }

    /** The base grammar; the refused write never gets as far as compiling. */
    private static final class PlainGrammar extends QueryGrammar {

        PlainGrammar() {
            super("");
        }

        @Override
        public int eagerKeyChunkSize() {
            return 900;
        }

        @Override
        public int inlineKeyChunkSize() {
            return 20_000;
        }
    }
}
