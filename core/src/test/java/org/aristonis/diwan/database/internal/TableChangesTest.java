// --- about start ---
// desc: Tests how the alias is cut from the table name a change event reports.
// --- about end ---
package org.aristonis.diwan.database.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class TableChangesTest {

    @Test
    void onlyTheTrailingAliasIsCutFromTheTableName() {
        assertEquals("users", TableChanges.withoutAlias("users"));
        assertEquals("public.users", TableChanges.withoutAlias("  public.users \t AS\n u  "));
        assertEquals("a as b", TableChanges.withoutAlias("a as b as c"));
        assertEquals("users as two words", TableChanges.withoutAlias("users as two words"));
    }

    @Test
    void aLongRunOfSpacesIsReadInLinearTime() {
        String name = "a" + " ".repeat(200_000) + "b";

        assertTimeoutPreemptively(Duration.ofSeconds(10),
                () -> assertEquals(name, TableChanges.withoutAlias(name)));
    }
}
