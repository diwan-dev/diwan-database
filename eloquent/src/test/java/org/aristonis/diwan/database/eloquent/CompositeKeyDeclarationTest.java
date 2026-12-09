// --- about start ---
// desc: Tests how a model declares a composite key and what its key accessors answer.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.Test;

/** How a model declares a composite key and what the key accessors answer for each declaration. */
class CompositeKeyDeclarationTest {

    /** A two-column composite key. */
    static final class Pair extends Model {
        @Override
        protected List<String> compositeKey() {
            return Arrays.asList("a", "b");
        }
    }

    /** A single-key model. */
    static final class Single extends Model {
    }

    /** A model with no key column. */
    static final class Keyless extends Model {
        @Override
        protected String primaryKey() {
            return null;
        }
    }

    /** A composite key of one column. */
    static final class OneColumn extends Model {
        @Override
        protected List<String> compositeKey() {
            return Collections.singletonList("a");
        }
    }

    /** A composite key with a blank column name. */
    static final class BlankName extends Model {
        @Override
        protected List<String> compositeKey() {
            return Arrays.asList("a", "  ");
        }
    }

    /** A composite key with a null column name. */
    static final class NullName extends Model {
        @Override
        protected List<String> compositeKey() {
            return Arrays.asList("a", null);
        }
    }

    /** A composite key that repeats a column. */
    static final class DuplicateName extends Model {
        @Override
        protected List<String> compositeKey() {
            return Arrays.asList("a", "a");
        }
    }

    /** A composite key next to a primaryKey() override. */
    static final class Conflicting extends Model {
        @Override
        protected List<String> compositeKey() {
            return Arrays.asList("a", "b");
        }

        @Override
        protected String primaryKey() {
            return "code";
        }
    }

    /** A composite key next to a primaryKey() that returns null. */
    static final class ConflictingNull extends Model {
        @Override
        protected List<String> compositeKey() {
            return Arrays.asList("a", "b");
        }

        @Override
        protected String primaryKey() {
            return null;
        }
    }

    /** A composite key whose primaryKey() override returns the default name. */
    static final class RedundantId extends Model {
        @Override
        protected List<String> compositeKey() {
            return Arrays.asList("a", "b");
        }

        @Override
        protected String primaryKey() {
            return "id";
        }
    }

    /** A composite key on a model that also asks for unique ids and an incrementing key. */
    static final class UuidFlagged extends Model {
        @Override
        protected List<String> compositeKey() {
            return Arrays.asList("a", "b");
        }

        @Override
        protected UniqueIdKind uniqueIdKind() {
            return UniqueIdKind.UUID;
        }

        @Override
        protected boolean incrementing() {
            return true;
        }
    }

    /** A composite key declaration that is invalid and used twice. */
    static final class Repeating extends Model {
        @Override
        protected List<String> compositeKey() {
            return Collections.singletonList("a");
        }
    }

    @Test
    void compositeKeyModelReturnsDeclaredColumns() {
        assertEquals(Arrays.asList("a", "b"), new Pair().getKeyNames());
    }

    @Test
    void singleKeyModelReturnsId() {
        assertEquals(Collections.singletonList("id"), new Single().getKeyNames());
    }

    @Test
    void noKeyModelReturnsEmptyList() {
        assertEquals(Collections.emptyList(), new Keyless().getKeyNames());
    }

    @Test
    void oneColumnListIsRefused() {
        DiwanDatabaseException refused = assertThrows(DiwanDatabaseException.class,
                () -> new OneColumn().getKeyNames());
        assertEquals(DiwanDatabaseErrorCode.INVALID_KEY_DECLARATION, refused.errorCode());

        assertEquals("diwan.database.INVALID_KEY_DECLARATION: Model [" + OneColumn.class.getName() + "] declares composite key [a]: compositeKey() needs"
                + " at least 2 distinct, non-blank column names", refused.getMessage());
    }

    @Test
    void blankNameIsRefused() {
        DiwanDatabaseException refused = assertThrows(DiwanDatabaseException.class,
                () -> new BlankName().getKeyNames());
        assertEquals(DiwanDatabaseErrorCode.INVALID_KEY_DECLARATION, refused.errorCode());

        assertTrue(refused.getMessage().contains(BlankName.class.getName()));
    }

    @Test
    void nullNameIsRefused() {
        DiwanDatabaseException refused = assertThrows(DiwanDatabaseException.class,
                () -> new NullName().getKeyNames());
        assertEquals(DiwanDatabaseErrorCode.INVALID_KEY_DECLARATION, refused.errorCode());

        assertTrue(refused.getMessage().contains(NullName.class.getName()));
    }

    @Test
    void duplicateNameIsRefused() {
        DiwanDatabaseException refused = assertThrows(DiwanDatabaseException.class,
                () -> new DuplicateName().getKeyNames());
        assertEquals(DiwanDatabaseErrorCode.INVALID_KEY_DECLARATION, refused.errorCode());

        assertTrue(refused.getMessage().contains(DuplicateName.class.getName()));
    }

    @Test
    void primaryKeyOverrideWithCompositeIsRefused() {
        DiwanDatabaseException refused = assertThrows(DiwanDatabaseException.class,
                () -> new Conflicting().getKeyNames());
        assertEquals(DiwanDatabaseErrorCode.INVALID_KEY_DECLARATION, refused.errorCode());

        assertEquals("diwan.database.INVALID_KEY_DECLARATION: Model [" + Conflicting.class.getName() + "] overrides primaryKey() and compositeKey();"
                + " declare only compositeKey() for a composite key", refused.getMessage());
    }

    @Test
    void primaryKeyOverrideReturningNullWithCompositeIsRefused() {
        DiwanDatabaseException refused = assertThrows(DiwanDatabaseException.class,
                () -> new ConflictingNull().getKeyNames());
        assertEquals(DiwanDatabaseErrorCode.INVALID_KEY_DECLARATION, refused.errorCode());

        assertTrue(refused.getMessage().contains("primaryKey()"));
        assertTrue(refused.getMessage().contains("compositeKey()"));
    }

    @Test
    void primaryKeyOverrideReturningIdIsAccepted() {
        assertEquals(Arrays.asList("a", "b"), new RedundantId().getKeyNames());
    }

    @Test
    void keyNamesListIsUnmodifiable() {
        List<String> names = new Pair().getKeyNames();

        assertThrows(UnsupportedOperationException.class, () -> names.add("c"));
    }

    @Test
    void isCompositeKeyTrueWhenNonEmpty() {
        assertTrue(new Pair().isCompositeKey());
        assertFalse(new Single().isCompositeKey());
        assertFalse(new Keyless().isCompositeKey());
    }

    @Test
    void isCompositeKeyDoesNotValidate() {
        assertTrue(new OneColumn().isCompositeKey());
        assertTrue(new Conflicting().isCompositeKey());
    }

    @Test
    void getKeyNameThrowsOnCompositeModel() {
        DiwanDatabaseException refused = assertThrows(DiwanDatabaseException.class, () -> new Pair().getKeyName());
        assertEquals(DiwanDatabaseErrorCode.MODEL_HAS_COMPOSITE_KEY, refused.errorCode());

        assertEquals("diwan.database.MODEL_HAS_COMPOSITE_KEY: Model [" + Pair.class.getName()
                + "] has a composite key; use getKeyNames()",
                refused.getMessage());
    }

    @Test
    void getQualifiedKeyNameThrowsOnCompositeModel() {
        DiwanDatabaseException refused = assertThrows(DiwanDatabaseException.class,
                () -> new Pair().getQualifiedKeyName());

        assertEquals(DiwanDatabaseErrorCode.MODEL_HAS_COMPOSITE_KEY, refused.errorCode());
        assertTrue(refused.getMessage().contains(Pair.class.getName()));
        assertTrue(refused.getMessage().contains("getKeyNames()"));
    }

    @Test
    void getForeignKeyThrowsOnCompositeModel() {
        DiwanDatabaseException refused = assertThrows(DiwanDatabaseException.class, () -> new Pair().getForeignKey());

        assertEquals(DiwanDatabaseErrorCode.MODEL_HAS_COMPOSITE_KEY, refused.errorCode());
        assertTrue(refused.getMessage().contains(Pair.class.getName()));
        assertTrue(refused.getMessage().contains("getKeyNames()"));
    }

    @Test
    void failedDeclarationThrowsAgainOnSecondUse() {
        Repeating model = new Repeating();

        DiwanDatabaseException first = assertThrows(DiwanDatabaseException.class, model::getKeyNames);
        DiwanDatabaseException second = assertThrows(DiwanDatabaseException.class, model::getKeyNames);
        DiwanDatabaseException fresh = assertThrows(DiwanDatabaseException.class, () -> new Repeating().getKeyNames());

        assertEquals(DiwanDatabaseErrorCode.INVALID_KEY_DECLARATION, first.errorCode());
        assertEquals(DiwanDatabaseErrorCode.INVALID_KEY_DECLARATION, second.errorCode());
        assertEquals(DiwanDatabaseErrorCode.INVALID_KEY_DECLARATION, fresh.errorCode());
    }

    @Test
    void getIncrementingFalseAndUniqueIdKindNoneForCompositeModel() {
        UuidFlagged model = new UuidFlagged();

        assertFalse(model.getIncrementing());
        assertEquals(UniqueIdKind.NONE, model.getUniqueIdKind());
    }
}
