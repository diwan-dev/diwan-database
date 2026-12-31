// --- about start ---
// desc: Tests collation names, the portable mapping and refusals for unmapped collations.
// --- about end ---
package org.aristonis.diwan.database.schema;

import static org.aristonis.diwan.database.schema.ErrorAsserts.assertCode;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.schema.grammar.SchemaGrammar;
import org.junit.jupiter.api.Test;

class CollationTest {

    private static final class BaseGrammar extends SchemaGrammar {
        @Override
        public int maxIdentifierLength() {
            return 63;
        }

        @Override
        public int identifierLength(String name) {
            return name.length();
        }

        String nameOf(Collation collation) {
            return collationName(collation);
        }
    }

    @Test
    void namedNeverEqualsPortable() {
        assertNotEquals(Collation.BINARY, Collation.of("binary"));
        assertNotEquals(Collation.BINARY, Collation.of("C"));
        assertNotEquals(Collation.of("binary"), Collation.BINARY);
        assertEquals(Collation.of("NOCASE"), Collation.of("NOCASE"));
        assertEquals(Collation.of("NOCASE").hashCode(), Collation.of("NOCASE").hashCode());
        assertTrue(Collation.BINARY.isPortable());
        assertFalse(Collation.of("NOCASE").isPortable());
        assertEquals("binary", Collation.BINARY.name());
        assertEquals("NOCASE", Collation.of("NOCASE").name());
    }

    @Test
    void badCollationNameIsRefused() {
        assertCode(DiwanDatabaseErrorCode.INVALID_SCHEMA_NAME, () -> Collation.of(""));
        assertCode(DiwanDatabaseErrorCode.INVALID_SCHEMA_NAME, () -> Collation.of("no'case"));
        assertCode(DiwanDatabaseErrorCode.INVALID_SCHEMA_NAME, () -> Collation.of("no\"case"));
        assertCode(DiwanDatabaseErrorCode.INVALID_SCHEMA_NAME, () -> Collation.of("no\ncase"));
        assertThrows(NullPointerException.class, () -> Collation.of(null));
    }

    @Test
    void unmappedPortableThrows() {
        BaseGrammar grammar = new BaseGrammar();

        DiwanDatabaseException thrown = assertCode(DiwanDatabaseErrorCode.UNSUPPORTED_BY_DRIVER,
                () -> grammar.nameOf(Collation.BINARY));
        assertTrue(thrown.getMessage().contains("no name for the portable collation binary"));
        assertEquals("NOCASE", grammar.nameOf(Collation.of("NOCASE")));
    }

    @Test
    void rawColumnRefusesCollation() {
        Blueprint table = new Blueprint("t", "", false);
        ColumnDefinition raw = table.rawColumn("flags", "integer default 0");

        assertCode(DiwanDatabaseErrorCode.INVALID_COLUMN_DEFINITION, () -> raw.collation("NOCASE"));
        assertCode(DiwanDatabaseErrorCode.INVALID_COLUMN_DEFINITION, () -> raw.collation(Collation.BINARY));
    }
}
