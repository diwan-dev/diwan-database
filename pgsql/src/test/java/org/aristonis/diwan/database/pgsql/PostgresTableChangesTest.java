// --- about start ---
// desc: Tests table-level change events against real PostgreSQL, from autocommit writes
//   through transactions to a caller-opened JDBC transaction.
// outline: insertOutsideTransactionFiresOneEventRightAfterTheWrite,
//   transactionMergesTablesIntoOneEventAfterCommit, rollbackFiresNothing,
//   insertGetIdFiresInserted, truncateFiresDeleted,
//   externalTransactionFiresBeforeTheCallerCommits
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.event.TableChangeKind;
import org.aristonis.diwan.database.event.TablesChanged;
import org.aristonis.diwan.database.jdbc.JdbcConnectionProvider;
import org.aristonis.diwan.database.pgsql.fixtures.PostgresServer;
import org.junit.jupiter.api.Test;

/** Table change events against a real PostgreSQL; skipped when it is not installed. */
class PostgresTableChangesTest {

    private static Connection database(List<TablesChanged> events) {
        Connection db = PostgresServer.newDatabase();
        db.statement("create table items (id serial primary key, name text unique)");
        db.statement("create table orders (id serial primary key, total int)");
        db.statement("create table stock (id serial primary key, qty int)");
        PostgresQuery.of(db).table("items").insert(Map.of("name", "seed"));
        PostgresQuery.of(db).table("stock").insert(Map.of("qty", 1));
        db.events().onTablesChanged(events::add);
        return db;
    }

    @Test
    void insertOutsideTransactionFiresOneEventRightAfterTheWrite() {
        List<TablesChanged> events = new ArrayList<>();
        Connection db = database(events);

        PostgresQuery.of(db).table("items").insert(Map.of("name", "a"));

        assertEquals(1, events.size());
        assertEquals(List.of("items"), new ArrayList<>(events.get(0).tables()));
        assertEquals(Set.of(TableChangeKind.INSERTED), events.get(0).kinds("items"));
    }

    @Test
    void transactionMergesTablesIntoOneEventAfterCommit() {
        List<TablesChanged> events = new ArrayList<>();
        Connection db = database(events);

        db.transaction(tx -> {
            PostgresQuery.of(tx).table("orders").insert(Map.of("total", 10));
            PostgresQuery.of(tx).table("stock").where("id", 1).update(Map.of("qty", 4));
            assertTrue(events.isEmpty());
            return null;
        });

        assertEquals(1, events.size());
        assertEquals(List.of("orders", "stock"), new ArrayList<>(events.get(0).tables()));
        assertEquals(Set.of(TableChangeKind.INSERTED), events.get(0).kinds("orders"));
        assertEquals(Set.of(TableChangeKind.UPDATED), events.get(0).kinds("stock"));
    }

    @Test
    void rollbackFiresNothing() {
        List<TablesChanged> events = new ArrayList<>();
        Connection db = database(events);

        assertThrows(IllegalStateException.class, () -> db.transaction(tx -> {
            PostgresQuery.of(tx).table("orders").insert(Map.of("total", 10));
            throw new IllegalStateException("rule");
        }));

        assertTrue(events.isEmpty());
    }

    @Test
    void insertGetIdFiresInserted() {
        List<TablesChanged> events = new ArrayList<>();
        Connection db = database(events);

        Object id = PostgresQuery.of(db).table("items").insertGetId(Map.of("name", "b"));

        assertEquals(1, events.size());
        assertEquals(Set.of(TableChangeKind.INSERTED), events.get(0).kinds("items"));
        assertNotNull(id);
    }

    @Test
    void truncateFiresDeleted() {
        List<TablesChanged> events = new ArrayList<>();
        Connection db = database(events);

        PostgresQuery.of(db).table("items").truncate();

        assertEquals(1, events.size());
        assertEquals(Set.of(TableChangeKind.DELETED), events.get(0).kinds("items"));
    }

    @Test
    void externalTransactionFiresBeforeTheCallerCommits() throws SQLException {
        List<TablesChanged> events = new ArrayList<>();
        String database = PostgresServer.newDatabaseName();
        Connection setup = Connection.builder().name("setup")
                .dataSource(PostgresServer.dataSource(database)).build();
        setup.statement("create table items (id serial primary key, name text unique)");
        java.sql.Connection outer = PostgresServer.dataSource(database).getConnection();
        outer.setAutoCommit(false);
        try (Statement begin = outer.createStatement()) {
            begin.execute("select 1");
        }
        JdbcConnectionProvider external = new JdbcConnectionProvider() {
            @Override
            public java.sql.Connection acquire() {
                return outer;
            }

            @Override
            public void release(java.sql.Connection connection) {
                // the caller keeps it
            }

            @Override
            public boolean inExternalTransaction(java.sql.Connection connection) {
                return true;
            }
        };
        Connection db = Connection.builder().name("external").connectionProvider(external).build();
        db.events().onTablesChanged(events::add);

        PostgresQuery.of(db).table("items").insert(Map.of("name", "x"));

        assertEquals(1, events.size());
        assertEquals(Set.of(TableChangeKind.INSERTED), events.get(0).kinds("items"));
        outer.rollback();
        outer.close();
    }
}
