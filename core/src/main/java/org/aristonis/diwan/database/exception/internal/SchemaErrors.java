// --- about start ---
// desc: Builds the schema-builder errors: bad names and definitions, frozen definitions and
//   malformed commands.
// outline: invalidSchemaName, invalidColumnDefinition, invalidIndexDefinition,
//   invalidForeignKeyDefinition, invalidCheckDefinition, invalidBlueprint
// --- about end ---
package org.aristonis.diwan.database.exception.internal;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;

/**
 * Builds the schema-builder errors: bad names and definitions, frozen definitions, columns still in
 * use, and malformed schema commands.
 *
 * <p>Each method returns the error so the caller writes {@code throw SchemaErrors.x(...)}.
 */
@Internal
public final class SchemaErrors {

    private SchemaErrors() {
    }

    private static DiwanDatabaseException plain(DiwanDatabaseErrorCode code, String message) {
        return DiwanDatabaseException.of(code, message, Collections.<String, Object>emptyMap());
    }

    /**
     * Builds the error for a table, column, index, collation, check or database name that is
     * blank or has illegal characters.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidSchemaName(String message) {
        return plain(DiwanDatabaseErrorCode.INVALID_SCHEMA_NAME, message);
    }

    /**
     * Builds the error for a column with a bad type argument or an invalid modifier mix.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidColumnDefinition(String message) {
        return plain(DiwanDatabaseErrorCode.INVALID_COLUMN_DEFINITION, message);
    }

    /**
     * Builds the error for an index with a bad name, columns, expression or condition.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidIndexDefinition(String message) {
        return plain(DiwanDatabaseErrorCode.INVALID_INDEX_DEFINITION, message);
    }

    /**
     * Builds the error for a foreign key declared incompletely or inconsistently.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidForeignKeyDefinition(String message) {
        return plain(DiwanDatabaseErrorCode.INVALID_FOREIGN_KEY_DEFINITION, message);
    }

    /**
     * Builds the error for a check constraint with a bad rule or values.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidCheckDefinition(String message) {
        return plain(DiwanDatabaseErrorCode.INVALID_CHECK_DEFINITION, message);
    }

    /**
     * Builds the error for a blueprint that is invalid as a whole.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException invalidBlueprint(String message) {
        return plain(DiwanDatabaseErrorCode.INVALID_BLUEPRINT, message);
    }

    /**
     * Builds the error for a column, index, foreign key or blueprint changed after it was used.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException definitionFrozen(String message) {
        return plain(DiwanDatabaseErrorCode.DEFINITION_FROZEN, message);
    }

    /**
     * Builds the error for foreign key enforcement switched off inside a transaction.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException foreignKeysToggleInTransaction(String message) {
        return plain(DiwanDatabaseErrorCode.FOREIGN_KEYS_TOGGLE_IN_TRANSACTION, message);
    }

    /**
     * Builds the error for a schema command that reached the grammar malformed.
     *
     * @param message the description of the problem
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException internalSchemaCommand(String message) {
        return plain(DiwanDatabaseErrorCode.INTERNAL_SCHEMA_COMMAND, message);
    }

    /**
     * Builds the error for a column that a key, index or foreign key still uses.
     *
     * @param message the description of the problem
     * @param column the name of the column
     * @return the error, ready to throw
     */
    public static DiwanDatabaseException columnInUse(String message, String column) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("column", column);
        return DiwanDatabaseException.of(DiwanDatabaseErrorCode.COLUMN_IN_USE, message, context);
    }
}
