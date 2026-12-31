// --- about start ---
// desc: Tests that root calls inside a session transaction are refused on a real database, table
//   rebuild migrations included.
// outline: SQLiteSessionRootCallsTest
// --- about end ---
package org.aristonis.diwan.database.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.event.ConnectionListener;
import org.aristonis.diwan.database.event.QueryExecuted;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.exception.ListenerFailedException;
import org.aristonis.diwan.database.migrations.Migration;
import org.aristonis.diwan.database.migrations.MigrationFailedException;
import org.aristonis.diwan.database.migrations.Migrator;
import org.aristonis.diwan.database.schema.Schema;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

class SQLiteSessionRootCallsTest {

    @TempDir
    Path folder;

    private Connection db;
    private Schema schema;

    @BeforeEach
    void createTables() {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + folder.resolve("root.db"));
        dataSource.setEnforceForeignKeys(true);
        db = Connection.builder().name("sqlite").dataSource(dataSource).build();
        schema = SQLiteSchema.of(db);
        schema.create("users", table -> table.id());
        schema.create("posts", table -> {
            table.id();
            table.foreignId("user_id").constrained().cascadeOnDelete();
        });
        schema.create("comments", table -> {
            table.id();
            table.foreignId("post_id").constrained().cascadeOnDelete();
        });
    }

    private long count(String table) {
        return ((Number) db.scalar("select count(*) from " + table).orElseThrow()).longValue();
    }

    @Test
    void aRootInsertInsideASessionTransactionLeavesNoRow() {
        DiwanDatabaseException refused = assertThrows(DiwanDatabaseException.class,
                () -> db.session(session -> session.transaction(tx -> {
                    db.insert("insert into users (id) values (1)");
                    throw new IllegalStateException("unreachable when the insert is refused");
                })));

        assertEquals(DiwanDatabaseErrorCode.ROOT_CONNECTION_IN_TRANSACTION, refused.errorCode());
        assertEquals(0L, count("users"));
    }

    @Test
    void aListenerReadingThroughTheRootFailsARebuildAndNothingChanges() {
        db.events().addListener(new ConnectionListener() {
            @Override
            public void queryExecuted(QueryExecuted event) {
                db.select("select id from users");
            }
        });

        ListenerFailedException failed = assertThrows(ListenerFailedException.class,
                () -> schema.table("posts", table -> table.dropForeign(Arrays.asList("user_id"))));

        DiwanDatabaseException cause = (DiwanDatabaseException) failed.getCause();
        assertEquals(DiwanDatabaseErrorCode.ROOT_CONNECTION_IN_TRANSACTION, cause.errorCode());
        assertEquals(1, schema.foreignKeys("posts").size());
    }

    @Test
    void aRebuildMigrationThatReadsThroughTheRootIsRefused() {
        Migration dropKey = new Migration() {
            @Override
            public String name() {
                return "2026_01_drop_post_user_key";
            }

            @Override
            public void up(Schema target) {
                db.select("select id from users");
                target.table("posts", table -> table.dropForeign(Arrays.asList("user_id")));
            }
        };
        Migrator migrator = Migrator.builder(schema).migrations(Collections.singletonList(dropKey)).build();

        MigrationFailedException failed = assertThrows(MigrationFailedException.class, migrator::run);

        DiwanDatabaseException cause = (DiwanDatabaseException) failed.getCause();
        assertEquals(DiwanDatabaseErrorCode.ROOT_CONNECTION_IN_TRANSACTION, cause.errorCode());
    }
}
