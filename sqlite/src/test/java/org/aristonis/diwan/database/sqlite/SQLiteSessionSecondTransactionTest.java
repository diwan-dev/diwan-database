// --- about start ---
// desc: Tests that truncate and schema changes of several statements, sent through a session
//   connection inside its own transaction, are refused.
// --- about end ---
package org.aristonis.diwan.database.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Path;
import java.util.Map;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

class SQLiteSessionSecondTransactionTest {

    @TempDir
    Path folder;

    private Connection db;

    @BeforeEach
    void open() {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + folder.resolve("session.db"));
        db = Connection.builder().name("sqlite").dataSource(dataSource).build();
        db.statement("create table notes (id integer primary key, body text)");
    }

    private long count(String table) {
        return SQLiteQuery.of(db).table(table).count();
    }

    private static void assertRefused(Runnable call) {
        DiwanDatabaseException refused = assertThrows(DiwanDatabaseException.class, call::run);
        assertSame(DiwanDatabaseErrorCode.TRANSACTION_ALREADY_ACTIVE, refused.errorCode());
    }

    // The autoincrement key makes truncate two statements: the delete and the id restart.
    private void createNumberedTable() {
        db.statement("create table items (id integer primary key autoincrement, label text)");
        SQLiteQuery.of(db).table("items").insert(Map.of("label", "a"));
    }

    @Test
    void aTruncateOfSeveralStatementsIsRefusedAndTheOuterTransactionCommits() {
        createNumberedTable();

        db.session(s -> s.transaction(tx -> {
            tx.insert("insert into notes (id, body) values (1, 'a')");
            assertRefused(() -> SQLiteQuery.of(s).table("items").truncate());
            return null;
        }));

        assertEquals(1L, count("items"));
        assertEquals(1L, count("notes"));
    }

    @Test
    void theSameTruncateRunsOnTheCallbackConnection() {
        createNumberedTable();

        db.session(s -> s.transaction(tx -> {
            SQLiteQuery.of(tx).table("items").truncate();
            return null;
        }));

        assertEquals(0L, count("items"));
    }

    @Test
    void aTruncateOfOneStatementJoinsTheOuterTransaction() {
        SQLiteQuery.of(db).table("notes").insert(Map.of("body", "kept"));

        assertThrows(IllegalStateException.class, () -> db.session(s -> s.transaction(tx -> {
            SQLiteQuery.of(s).table("notes").truncate();
            throw new IllegalStateException("outer fails");
        })));

        assertEquals(1L, count("notes"));
    }

    @Test
    void aSchemaChangeOfSeveralStatementsIsRefusedAndTheOuterTransactionCommits() {
        db.session(s -> s.transaction(tx -> {
            tx.insert("insert into notes (id, body) values (1, 'a')");
            assertRefused(() -> SQLiteSchema.of(s).create("users",
                    table -> table.string("email").unique()));
            return null;
        }));

        assertFalse(SQLiteSchema.of(db).hasTable("users"));
        assertEquals(1L, count("notes"));
    }

    @Test
    void theSameSchemaChangeRunsOnTheCallbackConnection() {
        db.session(s -> s.transaction(tx -> {
            SQLiteSchema.of(tx).create("users", table -> table.string("email").unique());
            return null;
        }));

        assertEquals(0L, count("users"));
    }
}
