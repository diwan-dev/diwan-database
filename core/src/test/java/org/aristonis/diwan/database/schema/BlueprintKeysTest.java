// --- about start ---
// desc: Tests index names, primary keys, foreign keys and drop commands built by Blueprint.
// --- about end ---
package org.aristonis.diwan.database.schema;

import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.schema.grammar.Command;
import static org.aristonis.diwan.database.schema.ErrorAsserts.assertCode;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class BlueprintKeysTest {

    private static Blueprint altering() {
        return new Blueprint("posts", "", false);
    }

    private static List<String> names(Blueprint table) {
        List<String> names = new ArrayList<>();
        for (Command command : table.commands()) {
            names.add(command.name());
        }
        return names;
    }

    @Test
    void defaultIndexNamesLowerOnlyAsciiLetters() {
        Blueprint table = new Blueprint("Posts\u212A", "", false);
        table.index("Slug");

        table.prepare(63, String::length);

        assertEquals("posts\u212A_slug_index", table.commands().get(0).string(Command.INDEX));
    }

    @Test
    void indexesGetTableColumnTypeDefaultNames() {
        Blueprint table = altering();
        table.index("user_id", "created_at");
        table.unique("slug");
        table.primary("id");

        table.prepare(63, String::length);

        assertEquals("posts_user_id_created_at_index", table.commands().get(0).string(Command.INDEX));
        assertEquals(Arrays.asList("user_id", "created_at"), table.commands().get(0).strings(Command.COLUMNS));
        assertEquals("posts_slug_unique", table.commands().get(1).string(Command.INDEX));
        assertEquals("posts_id_primary", table.commands().get(2).string(Command.INDEX));
    }

    @Test
    void chosenNamesAreKept() {
        Blueprint table = altering();
        table.index(Arrays.asList("a", "b"), "ab");
        table.unique(Arrays.asList("c"), "c_u");
        table.primary(Arrays.asList("id"), "pk");

        table.prepare(63, String::length);

        assertEquals(Arrays.asList("ab", "c_u", "pk"), Arrays.asList(table.commands().get(0).string(Command.INDEX),
                table.commands().get(1).string(Command.INDEX), table.commands().get(2).string(Command.INDEX)));
        assertFalse(table.commands().get(0).has(Command.FROM));
    }

    @Test
    void columnModifiersAddIndexesAfterExplicitCommands() {
        Blueprint table = altering();
        table.string("code").index();
        table.string("tag").index("tag_idx");
        table.dropColumn("old");

        table.prepare(63, String::length);

        assertEquals(Arrays.asList("add", "add", "dropColumn", "index", "index"), names(table));
        assertEquals("posts_code_index", table.commands().get(3).string(Command.INDEX));
        assertEquals("tag_idx", table.commands().get(4).string(Command.INDEX));
    }

    @Test
    void aColumnCanBeThePrimaryKey() {
        Blueprint table = new Blueprint("tags", "", true);
        ColumnDefinition code = table.string("code").primary();

        table.prepare(63, String::length);

        assertTrue(code.isPrimary());
        assertEquals(Arrays.asList("primary"), names(table));
        assertEquals(Arrays.asList("code"), table.commands().get(0).strings(Command.COLUMNS));
    }

    @Test
    void foreignKeysCarryTheirReferenceActionsAndPrefix() {
        Blueprint table = new Blueprint("app_posts", "app_", true);
        table.bigInteger("user_id");
        ForeignKeyDefinition key = table.foreign("user_id").references("id").on("users").cascadeOnDelete()
                .restrictOnUpdate();

        table.prepare(63, String::length);

        Command command = table.commands().get(0);
        assertEquals(Command.FOREIGN, command.name());
        assertSame(key, command.foreignKey());
        assertEquals("app_posts_user_id_foreign", key.name());
        assertEquals("app_posts_user_id_foreign", command.string(Command.INDEX));
        assertEquals("app_users", key.referencedTable());
        assertEquals(Arrays.asList("id"), key.referencedColumns());
        assertEquals(ForeignKeyAction.CASCADE, key.deleteAction().get());
        assertEquals(ForeignKeyAction.RESTRICT, key.updateAction().get());
        assertCode(DiwanDatabaseErrorCode.DEFINITION_FROZEN, key::cascadeOnUpdate);
    }

    @Test
    void everyActionHelperSetsItsAction() {
        Blueprint table = altering();
        assertEquals(ForeignKeyAction.SET_NULL, table.foreign("a").nullOnDelete().deleteAction().get());
        assertEquals(ForeignKeyAction.RESTRICT, table.foreign("b").restrictOnDelete().deleteAction().get());
        assertEquals(ForeignKeyAction.NO_ACTION, table.foreign("c").noActionOnDelete().deleteAction().get());
        assertEquals(ForeignKeyAction.CASCADE, table.foreign("d").cascadeOnUpdate().updateAction().get());
        assertEquals(ForeignKeyAction.SET_NULL, table.foreign("e").nullOnUpdate().updateAction().get());
        assertEquals(ForeignKeyAction.NO_ACTION, table.foreign("f").noActionOnUpdate().updateAction().get());
        assertEquals(ForeignKeyAction.SET_DEFAULT, table.foreign("g").onDelete(ForeignKeyAction.SET_DEFAULT)
                .deleteAction().get());
        assertEquals("set null", ForeignKeyAction.SET_NULL.sql());
        assertFalse(table.foreign("h").deleteAction().isPresent());
    }

    @Test
    void aForeignKeyNameIsOnlyKnownOnceChecked() {
        Blueprint table = altering();
        ForeignKeyDefinition key = table.foreign(Arrays.asList("user_id"), "fk_user").references("id").on("users");

        assertCode(DiwanDatabaseErrorCode.INVALID_FOREIGN_KEY_DEFINITION, key::name);
        table.prepare(63, String::length);
        assertEquals("fk_user", key.name());
    }

    @Test
    void incompleteForeignKeysAreRefused() {
        Blueprint noTable = altering();
        noTable.foreign("user_id").references("id");
        assertCode(DiwanDatabaseErrorCode.INVALID_FOREIGN_KEY_DEFINITION, () -> noTable.prepare(63, String::length));

        Blueprint mismatch = altering();
        mismatch.foreign("a", "b").references("id").on("users");
        assertCode(DiwanDatabaseErrorCode.INVALID_FOREIGN_KEY_DEFINITION, () -> mismatch.prepare(63, String::length));

        Blueprint noReference = altering();
        noReference.foreign("a").on("users");
        assertCode(DiwanDatabaseErrorCode.INVALID_FOREIGN_KEY_DEFINITION, () -> noReference.prepare(63, String::length));
    }

    @Test
    void emptyOrRepeatedColumnListsAreRefused() {
        Blueprint table = altering();
        assertCode(DiwanDatabaseErrorCode.INVALID_COLUMN_LIST, () -> table.index());
        assertCode(DiwanDatabaseErrorCode.INVALID_COLUMN_LIST, () -> table.unique("a", "A"));
        assertCode(DiwanDatabaseErrorCode.INVALID_COLUMN_LIST, () -> table.foreign("a").references());
        assertCode(DiwanDatabaseErrorCode.INVALID_COLUMN_LIST, () -> table.dropColumn());
        assertCode(DiwanDatabaseErrorCode.INVALID_COLUMN_LIST, () -> table.dropForeign(Collections.<String>emptyList()));
        assertThrows(NullPointerException.class, () -> table.index((String[]) null));
        assertCode(DiwanDatabaseErrorCode.INVALID_SCHEMA_NAME, () -> table.renameColumn("a", ""));
    }

    @Test
    void foreignIdIsAnUnsignedBigIntegerThatConstrainsByPlural() {
        Blueprint table = new Blueprint("posts", "", true);
        ForeignIdColumnDefinition user = table.foreignId("user_id");
        ForeignKeyDefinition userKey = user.nullable().constrained().nullOnDelete();
        ForeignKeyDefinition categoryKey = table.foreignId("blog_category_id").constrained();
        ForeignKeyDefinition authorKey = table.foreignId("author_id").constrained("people");
        ForeignKeyDefinition codeKey = table.foreignId("tag_code").constrained("tags", "code");
        ForeignKeyDefinition plainKey = table.foreignId("owner").references("uid").on("owners");

        table.prepare(63, String::length);

        assertEquals(ColumnType.BIG_INTEGER, user.type());
        assertTrue(user.isUnsigned());
        assertTrue(user.isNullable());
        assertEquals("users", userKey.referencedTable());
        assertEquals(Arrays.asList("id"), userKey.referencedColumns());
        assertEquals("blog_categories", categoryKey.referencedTable());
        assertEquals("people", authorKey.referencedTable());
        assertEquals(Arrays.asList("code"), codeKey.referencedColumns());
        assertEquals("owners", plainKey.referencedTable());
    }

    @Test
    void foreignIdModifiersKeepTheirType() {
        Blueprint table = altering();
        ForeignIdColumnDefinition column = table.foreignId("x_id").nullable(false).defaultValue(1).unique()
                .unique("u").index().index("i").primary().unsigned().comment("c");

        assertTrue(column.isIndexed());
        assertTrue(column.isPrimary());
        assertEquals("c", column.comment().get());
    }

    @Test
    void dropsByColumnsUseDefaultNamesAndKeepTheColumns() {
        Blueprint table = altering();
        table.dropIndex(Arrays.asList("a", "b"));
        table.dropUnique(Arrays.asList("slug"));
        table.dropForeign(Arrays.asList("user_id"));
        table.dropIndex("by_name");
        table.dropUnique("u_name");
        table.dropForeign("f_name");
        table.dropPrimary();
        table.dropPrimary("pk");

        table.prepare(63, String::length);

        List<Command> commands = table.commands();
        assertEquals("posts_a_b_index", commands.get(0).string(Command.INDEX));
        assertEquals(Arrays.asList("a", "b"), commands.get(0).strings(Command.COLUMNS));
        assertEquals("posts_slug_unique", commands.get(1).string(Command.INDEX));
        assertEquals("posts_user_id_foreign", commands.get(2).string(Command.INDEX));
        assertFalse(commands.get(5).has(Command.COLUMNS));
        assertEquals("posts_primary", commands.get(6).string(Command.INDEX));
        assertEquals("pk", commands.get(7).string(Command.INDEX));
    }

    @Test
    void dropConstrainedForeignIdDropsTheKeyThenTheColumn() {
        Blueprint table = altering();
        table.dropConstrainedForeignId("user_id");
        table.renameIndex("old", "new");
        table.renameColumn("title", "headline");

        table.prepare(63, String::length);

        assertEquals(Arrays.asList("dropForeign", "dropColumn", "renameIndex", "renameColumn"), names(table));
        assertEquals(Arrays.asList("user_id"), table.commands().get(1).strings(Command.COLUMNS));
        assertEquals("old", table.commands().get(2).string(Command.FROM));
        assertEquals("headline", table.commands().get(3).string(Command.TO));
    }

    @Test
    void aCheckedBlueprintRefusesNewCommands() {
        Blueprint table = altering();
        table.prepare(63, String::length);

        assertCode(DiwanDatabaseErrorCode.DEFINITION_FROZEN, () -> table.index("a"));
        assertCode(DiwanDatabaseErrorCode.DEFINITION_FROZEN, () -> table.foreign("a"));
        assertCode(DiwanDatabaseErrorCode.DEFINITION_FROZEN, () -> table.dropColumn("a"));
        assertCode(DiwanDatabaseErrorCode.DEFINITION_FROZEN, () -> table.dropIndex("a"));
        assertCode(DiwanDatabaseErrorCode.DEFINITION_FROZEN, () -> table.renameIndex("a", "b"));
        assertCode(DiwanDatabaseErrorCode.DEFINITION_FROZEN, () -> table.foreignId("a"));
    }

    @Test
    void longGeneratedNamesAskForAName() {
        Blueprint table = altering();
        table.index("a_long_column_name");
        DiwanDatabaseException thrown = assertCode(DiwanDatabaseErrorCode.INVALID_INDEX_DEFINITION, () -> table.prepare(10, String::length));
        assertTrue(thrown.getMessage().contains("pass a name"));

        Blueprint foreign = altering();
        foreign.foreign("a_long_column_name").references("id").on("t");
        assertCode(DiwanDatabaseErrorCode.INVALID_INDEX_DEFINITION, () -> foreign.prepare(10, String::length));
    }

    @Test
    void repeatedIndexNamesAcrossColumnsAndCommandsAreRefused() {
        Blueprint table = altering();
        table.index(Arrays.asList("a"), "same");
        table.string("b").unique("SAME");

        assertCode(DiwanDatabaseErrorCode.INVALID_INDEX_DEFINITION, () -> table.prepare(63, String::length));
    }

    @Test
    void constrainedTakesAName() {
        Blueprint table = altering();
        ForeignKeyDefinition key = table.foreignId("user_id").constrained("users", "id", "fk_posts_user");

        table.prepare(63, String::length);

        assertEquals("fk_posts_user", key.name());
        assertEquals("users", key.referencedTable());
        assertEquals(Arrays.asList("user_id"), key.columns());
    }

    @Test
    void referencesTakesAName() {
        Blueprint table = altering();
        ForeignKeyDefinition key = table.foreignId("owner").references("uid", "fk_owner").on("owners");

        table.prepare(63, String::length);

        assertEquals("fk_owner", key.name());
        assertEquals(Arrays.asList("uid"), key.referencedColumns());
    }

    @Test
    void namedKeyCanBeDropped() {
        Blueprint table = altering();
        table.foreignId("user_id").constrained("users", "id", "fk_posts_user");
        table.dropForeign("fk_posts_user");

        table.prepare(63, String::length);

        Command drop = table.commands().get(table.commands().size() - 1);
        assertEquals("dropForeign", drop.name());
        assertEquals("fk_posts_user", drop.string(Command.INDEX));
    }

    @Test
    void overlongNameIsRefused() {
        Blueprint table = altering();
        table.foreignId("user_id").constrained("users", "id", "a_name_that_is_too_long");

        assertCode(DiwanDatabaseErrorCode.INVALID_INDEX_DEFINITION, () -> table.prepare(10, String::length));
    }

    @Test
    void indexAndUniqueReturnADefinition() {
        Blueprint table = altering();

        assertTrue(table.index("a") instanceof IndexDefinition);
        assertTrue(table.unique("b") instanceof IndexDefinition);
        assertTrue(table.index(Arrays.asList("c"), "c_i") instanceof IndexDefinition);
        assertTrue(table.unique(Arrays.asList("d"), "d_u") instanceof IndexDefinition);
    }

    @Test
    void partialIndexPartsReachTheCommand() {
        Blueprint table = altering();
        table.unique("email", "name").where("deleted", false).whereNull("gone").desc("name").collate("email", "nocase");

        table.prepare(63, String::length);

        Command command = table.commands().get(0);
        assertEquals("posts_email_name_unique", command.string(Command.INDEX));
        assertEquals(2, ((List<?>) command.get(Command.WHERE).get()).size());
        assertEquals("desc", ((java.util.Map<?, ?>) command.get(Command.ORDERS).get()).get("name"));
        assertEquals("nocase", ((java.util.Map<?, ?>) command.get(Command.COLLATIONS).get()).get("email"));
    }

    @Test
    void plainIndexHasNoPartAttributes() {
        Blueprint table = altering();
        table.index("a");

        table.prepare(63, String::length);

        Command command = table.commands().get(0);
        assertFalse(command.has(Command.WHERE));
        assertFalse(command.has(Command.ORDERS));
        assertFalse(command.has(Command.COLLATIONS));
    }

    @Test
    void whereRefusesATypeOutsideTheAllowedValues() {
        IndexDefinition index = altering().index("a");

        assertCode(DiwanDatabaseErrorCode.INVALID_INDEX_DEFINITION, () -> index.where("a", java.time.LocalDate.of(2026, 1, 1)));
    }

    @Test
    void whereRefusesNotFiniteNumbers() {
        IndexDefinition index = altering().index("a");

        assertCode(DiwanDatabaseErrorCode.INVALID_INDEX_DEFINITION, () -> index.where("a", Double.NaN));
        assertCode(DiwanDatabaseErrorCode.INVALID_INDEX_DEFINITION, () -> index.where("a", Float.POSITIVE_INFINITY));
    }

    @Test
    void whereWithNullMeansWhereNull() {
        Blueprint table = altering();
        table.index("a").where("b", null);

        table.prepare(63, String::length);

        assertEquals(1, ((List<?>) table.commands().get(0).get(Command.WHERE).get()).size());
    }

    @Test
    void orderAndCollationNeedAnIndexedColumn() {
        IndexDefinition index = altering().index("a");

        assertCode(DiwanDatabaseErrorCode.INVALID_INDEX_DEFINITION, () -> index.desc("other"));
        assertCode(DiwanDatabaseErrorCode.INVALID_INDEX_DEFINITION, () -> index.asc("other"));
        assertCode(DiwanDatabaseErrorCode.INVALID_INDEX_DEFINITION, () -> index.collate("other", "nocase"));
    }

    @Test
    void orderAndCollationDoNotChangeTheDefaultName() {
        Blueprint table = altering();
        table.index("a", "b").desc("a").collate("b", "nocase");

        table.prepare(63, String::length);

        assertEquals("posts_a_b_index", table.commands().get(0).string(Command.INDEX));
    }

    @Test
    void definitionRefusesChangesAfterTheBlueprintIsPrepared() {
        Blueprint table = altering();
        IndexDefinition index = table.index("a");
        table.prepare(63, String::length);

        assertCode(DiwanDatabaseErrorCode.DEFINITION_FROZEN, () -> index.where("a", 1));
        assertCode(DiwanDatabaseErrorCode.DEFINITION_FROZEN, () -> index.desc("a"));
    }
}
