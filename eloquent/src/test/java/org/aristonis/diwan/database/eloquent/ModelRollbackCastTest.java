// --- about start ---
// desc: Tests that keeping the state for a rollback runs no cast, and that values held by a cast
//   are still written after one.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.aristonis.diwan.database.eloquent.FakeDb.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.aristonis.diwan.database.eloquent.casts.Cast;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A list cast refuses the colour {@code bad}, so a held list can be made unencodable. */
class ModelRollbackCastTest extends ModelRollbackTestBase {

    private static final class ColorsCast implements Cast<List<String>> {
        @Override
        public List<String> get(Model model, String key, Object raw, Map<String, Object> attributes) {
            return new ArrayList<>(Arrays.asList(raw.toString().split(",")));
        }

        @Override
        public Object set(Model model, String key, List<String> value, Map<String, Object> attributes) {
            if (value.contains("bad")) {
                throw new IllegalArgumentException("bad colour");
            }
            return String.join(",", value);
        }
    }

    abstract static class Colored extends Model {
        Runnable onSaving;

        @Override
        protected String table() {
            return "palettes";
        }

        @Override
        protected Map<String, Cast<?>> casts() {
            return Map.of("colors", new ColorsCast());
        }

        @Override
        protected List<String> guarded() {
            return Collections.emptyList();
        }

        @Override
        protected boolean timestamps() {
            return false;
        }

        @Override
        protected boolean saving() {
            if (onSaving != null) {
                onSaving.run();
            }
            return true;
        }
    }

    static final class Palette extends Colored {
        static final ModelQuery<Palette> QUERY = ModelQuery.of(Palette.class, Palette::new);
    }

    static final class SoftPalette extends Colored {
        static final ModelQuery<SoftPalette> QUERY =
                ModelQuery.of(SoftPalette.class, SoftPalette::new);

        @Override
        protected boolean softDeletes() {
            return true;
        }
    }

    @BeforeEach
    void createPalettes() {
        connection.statement("create table palettes (id integer primary key,"
                + " colors varchar(255), deleted_at timestamp)");
    }

    private Palette savedPalette() {
        return Palette.QUERY.on(db).create(row("colors", new ArrayList<>(List.of("red"))));
    }

    @SuppressWarnings("unchecked")
    private static List<String> colors(Model model) {
        return (List<String>) model.getAttribute("colors");
    }

    private Object storedColors() {
        return connection.scalar("select colors from palettes").orElseThrow();
    }

    @Test
    void aDeleteWithAnUnencodableHeldValueWorksAsOutsideATransaction() {
        Palette palette = savedPalette();
        colors(palette).add("bad");

        rollsBack(() -> assertTrue(palette.delete()));

        assertTrue(palette.exists());
        commits(() -> assertTrue(palette.delete()));
        assertEquals(0, count("palettes"));
    }

    @Test
    void aForceDeleteWithAnUnencodableHeldValueWorksAsOutsideATransaction() {
        SoftPalette palette = SoftPalette.QUERY.on(db)
                .create(row("colors", new ArrayList<>(List.of("red"))));
        colors(palette).add("bad");

        commits(() -> assertTrue(palette.forceDelete()));

        assertEquals(0, count("palettes"));
    }

    @Test
    void aSavingHookCanStillRepairAHeldValue() {
        Palette palette = savedPalette();
        colors(palette).addAll(List.of("blue", "bad"));
        palette.onSaving = () -> colors(palette).remove("bad");

        commits(() -> assertTrue(palette.save()));

        assertEquals("red,blue", storedColors());
    }

    @Test
    void aMutationSavedAndRolledBackIsWrittenByTheNextSave() {
        Palette palette = savedPalette();
        List<String> held = colors(palette);
        held.add("blue");

        rollsBack(palette::save);

        assertEquals("red", storedColors());
        assertSame(held, colors(palette));
        assertTrue(palette.isDirty("colors"));
        held.add("green");
        assertTrue(palette.save());
        assertEquals("red,blue,green", storedColors());
        assertFalse(palette.isDirty("colors"));
    }
}
