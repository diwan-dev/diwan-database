// --- about start ---
// desc: Tests which model and pivot writes through a session connection are refused inside that
//   session's own transaction.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.sqlite.SQLiteQuery;
import org.junit.jupiter.api.Test;

class SessionSecondTransactionTest extends KeptConnectionTestBase {

    private static final String NAMES = "select name from users";

    private static User user(Connection connection) {
        return User.QUERY.on(SQLiteQuery.of(connection)).findOrFail(1);
    }

    private static void assertRefused(Runnable call) {
        DiwanDatabaseException refused = assertThrows(DiwanDatabaseException.class, call::run);
        assertSame(DiwanDatabaseErrorCode.TRANSACTION_ALREADY_ACTIVE, refused.errorCode());
    }

    @Test
    void saveOrFailOnASessionModelIsRefusedAndTheOuterTransactionCommits() {
        manager.connection("main").session(s -> s.transaction(tx -> {
            tx.insert("insert into tags (name) values ('outer')");
            User user = filled(user(s), "name", "changed");
            assertRefused(user::saveOrFail);
            return null;
        }));

        assertEquals(lines("main-one"), stored("main", NAMES));
        assertEquals(lines("main-tag", "outer"), stored("main", "select name from tags"));
    }

    @Test
    void saveOrFailRunsOnTheCallbackConnection() {
        manager.connection("main").session(s -> s.transaction(tx -> {
            filled(user(tx), "name", "changed").saveOrFail();
            return null;
        }));

        assertEquals(lines("changed"), stored("main", NAMES));
    }

    @Test
    void syncThroughASessionModelIsRefused() {
        manager.connection("main").session(s -> s.transaction(tx -> {
            assertRefused(() -> user(s).roles().sync(List.of(2)));
            return null;
        }));

        assertEquals(lines("1:1:main-note"), links("main"));
    }

    @Test
    void syncRunsOnTheCallbackConnection() {
        manager.connection("main").session(s -> s.transaction(tx -> {
            user(tx).roles().sync(List.of(2));
            return null;
        }));

        assertEquals(lines("1:2:null"), links("main"));
    }

    @Test
    void attachOfSeveralPivotModelsThroughASessionModelIsRefused() {
        manager.connection("main").session(s -> s.transaction(tx -> {
            assertRefused(() -> user(s).memberships().attach(List.of(1, 2)));
            return null;
        }));

        assertEquals(lines("1:1:main-note"), links("main"));
    }

    // One insert needs no transaction of its own, so it is not refused.
    @Test
    void attachOfOneStatementJoinsTheOuterTransaction() {
        assertThrows(IllegalStateException.class,
                () -> manager.connection("main").session(s -> s.transaction(tx -> {
                    user(s).roles().attach(2);
                    throw new IllegalStateException("outer fails");
                })));

        assertEquals(lines("1:1:main-note"), links("main"));
    }

    @Test
    void attachRunsOnTheCallbackConnection() {
        manager.connection("main").session(s -> s.transaction(tx -> {
            user(tx).roles().attach(2);
            return null;
        }));

        assertEquals(lines("1:1:main-note", "1:2:null"), links("main"));
    }
}
