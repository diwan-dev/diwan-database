// --- about start ---
// desc: Tests that a model is put back when a hook throws a checked exception.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** saveOrFail and a many-to-many save undo the model for a checked exception too. */
class CheckedFailureSaveTest extends KeptConnectionTestBase {

    private final IOException checked = new IOException("disk");

    @AfterEach
    void forgetListeners() {
        Role.QUERY.events().forget();
    }

    @Test
    void saveOrFailPutsTheModelBack() {
        use(Lookup.DEFAULT_RESOLVER);
        Role role = filled(new Role(), "name", "saved");
        failWhenSaved();

        IOException thrown = assertThrows(IOException.class, role::saveOrFail);

        assertSame(checked, thrown);
        assertFalse(role.exists());
        assertNull(role.getKey());
        assertMainUntouched();
    }

    @Test
    void aManyToManySavePutsTheModelBack() {
        use(Lookup.DEFAULT_RESOLVER);
        User user = User.QUERY.query().findOrFail(1);
        Role role = filled(new Role(), "name", "saved");
        failWhenSaved();

        IOException thrown = assertThrows(IOException.class, () -> user.roles().save(role));

        assertSame(checked, thrown);
        assertFalse(role.exists());
        assertNull(role.getKey());
        assertEquals(lines("1:1:main-note"), links("main"));
        assertMainUntouched();
    }

    private void failWhenSaved() {
        Role.QUERY.events().saved(
                model -> CheckedFailureSaveTest.<RuntimeException>throwAs(checked));
    }

    @SuppressWarnings("unchecked")
    private static <E extends Throwable> void throwAs(Throwable failure) throws E {
        throw (E) failure;
    }
}
