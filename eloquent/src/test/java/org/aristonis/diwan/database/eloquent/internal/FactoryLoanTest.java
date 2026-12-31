// --- about start ---
// desc: Tests what a factory loan holds after its transaction ends.
// --- about end ---
package org.aristonis.diwan.database.eloquent.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.aristonis.diwan.database.manager.DatabaseConfig;
import org.aristonis.diwan.database.manager.DatabaseManager;
import org.aristonis.diwan.database.query.QueryFactory;
import org.aristonis.diwan.database.sqlite.jdbc.SQLiteConnector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A loan releases its factory on commit and keeps it on rollback. */
class FactoryLoanTest {

    @TempDir
    Path dir;

    private DatabaseManager manager;

    @BeforeEach
    void open() {
        String path = dir.resolve("main.db").toString();
        DatabaseConfig config = TestConfigs.connections("main", Map.of(
                "main", TestConfigs.map("driver", "sqlite", "database", path)));
        manager = DatabaseManager.builder().config(config)
                .connector(new SQLiteConnector()).build();
    }

    @AfterEach
    void close() {
        manager.close();
    }

    @Test
    void aCommitReleasesTheFactoryAndTheConnections() {
        QueryFactory root = manager.query("main");
        List<Connection> callbacks = new ArrayList<>();

        FactoryLoan loan = root.connection().transaction(c -> {
            callbacks.add(c);
            return lentTo(c, root);
        });

        assertThrows(IllegalStateException.class, loan::factory);
        assertFalse(loan.covers(root.connection()));
        assertFalse(loan.covers(callbacks.get(0)));
        assertNull(loan.live());
        assertNull(loan.rolledBack());
    }

    @Test
    void aRollbackAfterTheWorkReturnedMarksTheLoanAndKeepsItsFactory() {
        QueryFactory root = manager.query("main");
        List<FactoryLoan> loans = new ArrayList<>();

        assertThrows(IllegalStateException.class, () -> root.connection().transaction(c -> {
            loans.add(lentTo(c, root));
            throw new IllegalStateException("roll back");
        }));

        FactoryLoan loan = loans.get(0);
        assertSame(loan, loan.rolledBack());
        assertEquals("main", loan.factory().connection().getName());
    }

    private static FactoryLoan lentTo(Connection callback, QueryFactory root) {
        QueryFactory inside = QueryFactory.of(callback, root.grammar(), root.processor());
        FactoryLoan loan = new FactoryLoan(inside, root.connection(), null, null).tiedTo(callback);
        loan.settleAfter(() -> null);
        return loan;
    }
}
