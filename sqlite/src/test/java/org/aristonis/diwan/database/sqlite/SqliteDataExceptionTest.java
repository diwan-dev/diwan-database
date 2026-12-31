// --- about start ---
// desc: Pins that SQLite raises no data failure for a division by zero or a long text.
// --- about end ---
package org.aristonis.diwan.database.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import org.aristonis.diwan.database.Connection;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

class SqliteDataExceptionTest {

    @TempDir
    Path folder;

    private Connection db;

    @BeforeEach
    void createDatabase() {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + folder.resolve("data.db"));
        db = Connection.builder().name("sqlite").dataSource(dataSource).build();
    }

    @Test
    void aDivisionByZeroIsNullNotAnError() {
        assertTrue(db.scalar("select 1 / 0").isEmpty());
    }

    @Test
    void aLongTextOnAShortColumnIsAccepted() {
        db.statement("create table names (name varchar(3))");

        db.insert("insert into names (name) values (?)", "abcdef");

        assertEquals("abcdef", db.scalar("select name from names").orElseThrow());
    }
}
