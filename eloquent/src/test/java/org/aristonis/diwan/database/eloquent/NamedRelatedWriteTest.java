// --- about start ---
// desc: Related models that name a connection are written through their parent's resolver.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.aristonis.diwan.database.eloquent.FakeDb.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Writes of a related model that names a connection, from a parent of a second resolver. */
class NamedRelatedWriteTest extends NamedRelatedTestBase {

    private static List<String> lines(String... lines) {
        return Arrays.asList(lines);
    }

    @Test
    void createSaveAndSaveManyWriteThroughTheParentsResolver() {
        Author author = author();

        author.namedMany().create(row("label", "created"));
        author.namedMany().save(labelled(new Named(), "saved"));
        author.namedMany().saveMany(Collections.singletonList(labelled(new Named(), "many")));

        assertDefaultUntouched();
        assertEquals(lines("bNamed", "created", "saved", "many"), stored("bNamed", "named"));
    }

    @Test
    void aLoadedRelatedModelIsChangedAndDeletedOnTheParentsResolver() {
        Named named = author().named().getResults();

        labelled(named, "renamed").save();
        assertEquals(lines("renamed"), stored("bNamed", "named"));
        named.delete();

        assertDefaultUntouched();
        assertEquals(Collections.emptyList(), stored("bNamed", "named"));
    }

    @Test
    void aTouchReachesTheOwnerOnTheParentsResolver() {
        Post post = author().posts().get().get(0);

        labelled(post, "edited").save();

        assertDefaultUntouched();
        assertNotNull(manager.connection("bNamed")
                .select("select updated_at from named").toMaps().get(0).get("updated_at"));
    }

    @Test
    void anAttachWritesItsNamedPivotOnTheParentsResolver() {
        author().roles().attach(2, row("note", "attached"));

        assertDefaultUntouched();
        assertEquals(lines("bNamed", "attached"), stored("bNamed", "author_role"));
    }

    @Test
    void saveAndSaveManyInsideATransactionUseTheParentsResolver() {
        manager.connection("bMain").transaction(c -> {
            Author author = Author.QUERY.using(b).on(c).query().findOrFail(1);
            author.namedMany().save(labelled(new Named(), "saved"));
            author.namedMany().saveMany(
                    Collections.singletonList(labelled(new Named(), "many")));
            return null;
        });

        assertDefaultUntouched();
        assertEquals(lines("bNamed", "saved", "many"), stored("bNamed", "named"));
    }

    @Test
    void aVetoedChildStaysUnbound() {
        Named child = labelled(new Named(), "veto");

        author().namedMany().save(child);

        assertFalse(child.exists());
        assertSame(manager.query("aNamed"), child.getQueryFactory());
        assertDefaultUntouched();
    }
}
