// --- about start ---
// desc: Tests how the SQLite writes read a table alias, also with long runs of spaces.
// --- about end ---
package org.aristonis.diwan.database.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.nio.file.Path;
import java.time.Duration;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.query.Builder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

class SQLiteAliasSpacingTest {

    @TempDir
    Path folder;

    private Builder table(String from) {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + folder.resolve("alias.db"));
        Connection connection = Connection.builder().name("sqlite").dataSource(dataSource).build();
        return SQLiteQuery.of(connection).table(from);
    }

    @Test
    void theTableAndItsAliasAreReadThroughSpacesTabsAndAnyCase() {
        Builder query = table("users\t AS \tu");

        assertEquals("users", SQLiteRowKeys.tableOf(query));
        assertEquals("\"u\"", SQLiteRowKeys.referTo(query));
        assertEquals("delete from \"users\" as \"u\" where \"rowid\" in (select \"u\".\"rowid\""
                + " from \"users\" as \"u\" limit 1)",
                query.getGrammar().compileDelete(query.limit(1)));
    }

    @Test
    void aLongRunOfSpacesIsReadInLinearTime() {
        String name = "a" + " ".repeat(200_000) + "b";

        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
            Builder query = table(name);
            assertEquals(name, SQLiteRowKeys.tableOf(query));
            query.getGrammar().compileDelete(query.limit(1));
        });
    }
}
