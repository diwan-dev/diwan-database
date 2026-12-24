// --- about start ---
// desc: Tests on real SQLite that a checked exception leaves no row behind and no switch changed.
// --- about end ---
package org.aristonis.diwan.database.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Path;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.schema.Schema;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

/** A checked exception out of a callback rolls back on a real database. */
class SQLiteCheckedFailureRollbackTest {

    @TempDir
    Path folder;

    private Connection connection;
    private final IOException checked = new IOException("disk");

    @BeforeEach
    void open() {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + folder.resolve("checked.db"));
        dataSource.setEnforceForeignKeys(true);
        connection = Connection.builder().name("sqlite").dataSource(dataSource).build();
        connection.statement("create table notes (body text)");
    }

    @Test
    void noRowIsLeftAfterALaterCommit() {
        IOException thrown = assertThrows(IOException.class, () -> connection.transaction(tx -> {
            tx.statement("insert into notes values ('lost')");
            return sneakyThrow(checked);
        }));
        connection.transaction(tx -> tx.statement("insert into notes values ('kept')"));

        assertSame(checked, thrown);
        assertEquals("kept", bodies());
    }

    @Test
    void aFailedSavepointIsUndoneAndTheOuterTransactionCommits() {
        connection.transaction(tx -> {
            tx.statement("insert into notes values ('outer')");
            assertThrows(IOException.class, () -> tx.transaction(inner -> {
                inner.statement("insert into notes values ('inner')");
                return sneakyThrow(checked);
            }));
            return null;
        });

        assertEquals("outer", bodies());
    }

    @Test
    void aFailedSessionLeavesNoOpenTransaction() {
        assertThrows(IOException.class, () -> connection.session(
                session -> session.transaction(tx -> {
                    tx.statement("insert into notes values ('lost')");
                    return sneakyThrow(checked);
                })));
        connection.statement("insert into notes values ('kept')");

        assertEquals("kept", bodies());
    }

    @Test
    void foreignKeysAreOnAgainInTheSameSession() {
        connection.session(session -> {
            Schema schema = SQLiteSchema.of(session);
            assertThrows(IOException.class,
                    () -> schema.withoutForeignKeyConstraints(inner -> sneakyThrow(checked)));

            Object isOn = session.scalar("pragma foreign_keys").orElseThrow();
            assertEquals(1, ((Number) isOn).intValue());
            return null;
        });
    }

    private Object bodies() {
        return connection.scalar("select group_concat(body) from notes").orElseThrow();
    }

    private static <T> T sneakyThrow(Throwable failure) {
        return SQLiteCheckedFailureRollbackTest.<RuntimeException, T>throwAs(failure);
    }

    @SuppressWarnings("unchecked")
    private static <E extends Throwable, T> T throwAs(Throwable failure) throws E {
        throw (E) failure;
    }
}
