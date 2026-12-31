// --- about start ---
// desc: Tests how a name with an alias is quoted, also with long runs of spaces.
// --- about end ---
package org.aristonis.diwan.database.query;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.Test;

class AliasSpacingTest {

    private static final Duration GENEROUS = Duration.ofSeconds(10);
    private static final String SPACES = " ".repeat(200_000);

    @Test
    void anAliasIsReadThroughSpacesTabsAndAnyCase() {
        String sql = TestQueries.db().table("users\t AS \tu").orderBy("u.name \t as \n n").toSql();

        assertEquals("select * from \"users\" as \"u\" order by \"u\".\"name\" as \"n\" asc", sql);
    }

    @Test
    void aSecondAsIsStillRefused() {
        assertThrows(DiwanDatabaseException.class,
                () -> TestQueries.db().table("users as u as v").toSql());
        assertThrows(DiwanDatabaseException.class,
                () -> TestQueries.db().table("users as as u").toSql());
    }

    @Test
    void aLongRunOfSpacesIsQuotedInLinearTime() {
        assertTimeoutPreemptively(GENEROUS, () -> {
            TestQueries.db().table("t").orderBy("a" + SPACES + "b").toSql();
            TestQueries.db().table("t").orderBy("a as b" + SPACES).toSql();
        });
    }
}
