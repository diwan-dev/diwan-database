// --- about start ---
// desc: Tests that schema-definition errors are usage errors with the right code and no context.
// --- about end ---
package org.aristonis.diwan.database.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.contracts.error.ErrorKind;
import org.aristonis.diwan.database.exception.internal.SchemaErrors;
import org.junit.jupiter.api.Test;

class SchemaErrorsTest {

    private static void assertError(
            DiwanDatabaseErrorCode code, Map<String, Object> context, DiwanDatabaseException error) {
        assertEquals(code, error.errorCode());
        assertEquals(context, error.context());
        assertEquals(code.namespace() + "." + code.caseName() + ": the message", error.getMessage());
    }

    @Test
    void invalidSchemaNameIsUsageWithNoContext() {
        DiwanDatabaseException error = SchemaErrors.invalidSchemaName("the message");

        assertError(DiwanDatabaseErrorCode.INVALID_SCHEMA_NAME, Collections.emptyMap(), error);
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
    }

    @Test
    void invalidColumnDefinitionHasNoContext() {
        assertError(DiwanDatabaseErrorCode.INVALID_COLUMN_DEFINITION, Collections.emptyMap(),
                SchemaErrors.invalidColumnDefinition("the message"));
    }

    @Test
    void invalidIndexDefinitionHasNoContext() {
        assertError(DiwanDatabaseErrorCode.INVALID_INDEX_DEFINITION, Collections.emptyMap(),
                SchemaErrors.invalidIndexDefinition("the message"));
    }

    @Test
    void invalidForeignKeyDefinitionHasNoContext() {
        assertError(DiwanDatabaseErrorCode.INVALID_FOREIGN_KEY_DEFINITION, Collections.emptyMap(),
                SchemaErrors.invalidForeignKeyDefinition("the message"));
    }

    @Test
    void invalidCheckDefinitionHasNoContext() {
        assertError(DiwanDatabaseErrorCode.INVALID_CHECK_DEFINITION, Collections.emptyMap(),
                SchemaErrors.invalidCheckDefinition("the message"));
    }

    @Test
    void invalidBlueprintHasNoContext() {
        assertError(DiwanDatabaseErrorCode.INVALID_BLUEPRINT, Collections.emptyMap(),
                SchemaErrors.invalidBlueprint("the message"));
    }

    @Test
    void definitionFrozenHasNoContext() {
        assertError(DiwanDatabaseErrorCode.DEFINITION_FROZEN, Collections.emptyMap(),
                SchemaErrors.definitionFrozen("the message"));
    }

    @Test
    void foreignKeysToggleInTransactionHasNoContext() {
        assertError(DiwanDatabaseErrorCode.FOREIGN_KEYS_TOGGLE_IN_TRANSACTION, Collections.emptyMap(),
                SchemaErrors.foreignKeysToggleInTransaction("the message"));
    }

    @Test
    void internalSchemaCommandIsInternalKind() {
        DiwanDatabaseException error = SchemaErrors.internalSchemaCommand("the message");

        assertError(DiwanDatabaseErrorCode.INTERNAL_SCHEMA_COMMAND, Collections.emptyMap(), error);
        assertEquals(ErrorKind.INTERNAL, error.errorCode().kind());
    }

    @Test
    void columnInUseCarriesTheColumnName() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("column", "email");

        assertError(DiwanDatabaseErrorCode.COLUMN_IN_USE, context, SchemaErrors.columnInUse("the message", "email"));
    }
}
