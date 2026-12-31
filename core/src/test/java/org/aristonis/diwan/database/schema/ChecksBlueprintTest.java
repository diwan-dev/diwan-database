// --- about start ---
// desc: Tests the check constraints that Blueprint adds to columns and tables.
// --- about end ---
package org.aristonis.diwan.database.schema;

import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.schema.grammar.Command;
import org.aristonis.diwan.database.schema.grammar.SchemaGrammar;
import static org.aristonis.diwan.database.schema.ErrorAsserts.assertCode;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.Arrays;
import org.aristonis.diwan.database.Connection;
import org.junit.jupiter.api.Test;

class ChecksBlueprintTest {

    private static Blueprint creating() {
        return new Blueprint("lines", "", true);
    }

    @Test
    void columnChecksAndGeneratedExpressionsAreKept() {
        Blueprint table = creating();
        ColumnDefinition amount = table.decimal("amount", 12, 2).check("amount <> 0").check("amount < 1000000");
        ColumnDefinition total = table.decimal("total", 12, 2).storedAs("qty * price");
        ColumnDefinition label = table.string("label").virtualAs("upper(name)");

        table.prepare(63, String::length);

        assertEquals(Arrays.asList("amount <> 0", "amount < 1000000"), amount.checks());
        assertEquals("qty * price", total.storedAs().get());
        assertTrue(total.isGenerated());
        assertEquals("upper(name)", label.virtualAs().get());
        assertFalse(amount.isGenerated());
    }

    @Test
    void aTableCheckAndItsDropBecomeCommands() {
        Blueprint table = new Blueprint("entries", "", false);
        table.check("entries_side_check", "side in ('debit', 'credit')");
        table.dropCheck("old_check");

        table.prepare(63, String::length);

        Command check = table.commands().get(0);
        assertEquals(Command.CHECK, check.name());
        assertEquals("entries_side_check", check.string(Command.NAME));
        assertEquals("side in ('debit', 'credit')", check.string(Command.SQL));
        assertEquals(Command.DROP_CHECK, table.commands().get(1).name());
    }

    private static Blueprint existing() {
        return new Blueprint("entries", "", false);
    }

    @Test
    void eachTypedRuleBecomesOneCheckCommandWithItsNameAndColumn() {
        Blueprint table = existing();
        table.check("amount_positive").column("amount").greaterThan(0);
        table.check("side_known").column("side").in("debit", "credit");
        table.check("note_filled").column("note").notBlank();
        table.check("pct_range").column("pct").between(0, 100);
        table.check("code_size").column("code").length(1, 64);

        table.prepare(63, String::length);

        assertEquals(5, table.commands().size());
        String[] names = {"amount_positive", "side_known", "note_filled", "pct_range", "code_size"};
        String[] columns = {"amount", "side", "note", "pct", "code"};
        for (int i = 0; i < names.length; i++) {
            Command command = table.commands().get(i);
            assertEquals(Command.CHECK, command.name());
            assertEquals(names[i], command.string(Command.NAME));
            assertEquals(java.util.Collections.singletonList(columns[i]), command.strings(Command.COLUMNS));
            assertFalse(command.has(Command.SQL));
        }
    }

    @Test
    void aTypedCheckCanBeDroppedByName() {
        Blueprint table = existing();
        table.check("amount_positive").column("amount").greaterThan(0);
        table.dropCheck("amount_positive");

        table.prepare(63, String::length);

        assertEquals(Command.CHECK, table.commands().get(0).name());
        assertEquals(Command.DROP_CHECK, table.commands().get(1).name());
        assertEquals("amount_positive", table.commands().get(1).string(Command.NAME));
    }

    @Test
    void aNullOrBlankCheckNameIsRefused() {
        Blueprint table = existing();

        assertThrows(NullPointerException.class, () -> table.check(null));
        assertCode(DiwanDatabaseErrorCode.INVALID_SCHEMA_NAME, () -> table.check(""));
        assertCode(DiwanDatabaseErrorCode.INVALID_SCHEMA_NAME, () -> table.check("  "));
    }

    @Test
    void aNullOrBlankCheckColumnIsRefused() {
        Blueprint table = existing();

        assertThrows(NullPointerException.class, () -> table.check("c1").column(null));
        assertCode(DiwanDatabaseErrorCode.INVALID_SCHEMA_NAME, () -> table.check("c2").column(""));
        assertCode(DiwanDatabaseErrorCode.INVALID_SCHEMA_NAME, () -> table.check("c3").column(" "));
    }

    @Test
    void aSecondRuleOnOneStepIsRefused() {
        Blueprint table = existing();
        Blueprint other = existing();
        Blueprint third = existing();

        assertCode(DiwanDatabaseErrorCode.INVALID_CHECK_DEFINITION, () -> table.check("a").column("x").greaterThan(0).notBlank());
        assertCode(DiwanDatabaseErrorCode.INVALID_CHECK_DEFINITION, () -> other.check("b").column("x").notBlank().between(1, 2));
        assertCode(DiwanDatabaseErrorCode.INVALID_CHECK_DEFINITION, () -> third.check("c").column("x").in("A").length(1, 2));
    }

    @Test
    void aRuleBeforeTheColumnIsRefused() {
        Blueprint table = existing();

        assertCode(DiwanDatabaseErrorCode.INVALID_CHECK_DEFINITION, () -> table.check("a").greaterThan(0));
    }

    @Test
    void aSetRuleNeedsValuesAndNoNullValue() {
        Blueprint table = existing();

        assertCode(DiwanDatabaseErrorCode.INVALID_CHECK_DEFINITION, () -> table.check("a").column("x").in());
        assertThrows(NullPointerException.class, () -> table.check("b").column("x").in("A", null));
        assertThrows(NullPointerException.class, () -> table.check("c").column("x").in((String[]) null));
    }

    @Test
    void badLengthBoundsAreRefused() {
        Blueprint table = existing();

        assertCode(DiwanDatabaseErrorCode.INVALID_CHECK_DEFINITION, () -> table.check("a").column("x").length(-1, 5));
        assertCode(DiwanDatabaseErrorCode.INVALID_CHECK_DEFINITION, () -> table.check("b").column("x").length(6, 5));
    }

    @Test
    void aReversedBetweenRangeIsRefused() {
        Blueprint table = existing();

        assertCode(DiwanDatabaseErrorCode.INVALID_CHECK_DEFINITION, () -> table.check("a").column("x").between(10, 1));
    }

    @Test
    void notANumberAndInfiniteBoundsAreRefused() {
        Blueprint table = existing();

        assertCode(DiwanDatabaseErrorCode.INVALID_CHECK_DEFINITION, () -> table.check("a").column("x").greaterThan(Double.NaN));
        assertCode(DiwanDatabaseErrorCode.INVALID_CHECK_DEFINITION,
                () -> table.check("b").column("x").greaterThan(Double.POSITIVE_INFINITY));
        assertCode(DiwanDatabaseErrorCode.INVALID_CHECK_DEFINITION,
                () -> table.check("c").column("x").between(0, Double.POSITIVE_INFINITY));
        assertCode(DiwanDatabaseErrorCode.INVALID_CHECK_DEFINITION,
                () -> table.check("d").column("x").between(Float.NEGATIVE_INFINITY, 1));
        assertCode(DiwanDatabaseErrorCode.INVALID_CHECK_DEFINITION, () -> table.check("e").column("x").between(Double.NaN, 1));
    }

    @Test
    void textHoldingNulIsRefused() {
        Blueprint table = existing();

        assertCode(DiwanDatabaseErrorCode.INVALID_SCHEMA_NAME, () -> table.check("a\u0000b"));
        assertCode(DiwanDatabaseErrorCode.INVALID_SCHEMA_NAME, () -> table.check("c").column("x\u0000"));
        assertCode(DiwanDatabaseErrorCode.INVALID_CHECK_DEFINITION, () -> table.check("d").column("x").in("A", "B\u0000"));
    }

    @Test
    void aRefusedRuleLeavesNoCommandBehind() {
        Blueprint table = existing();
        assertCode(DiwanDatabaseErrorCode.INVALID_CHECK_DEFINITION, () -> table.check("a").column("x").between(10, 1));

        table.prepare(63, String::length);

        assertTrue(table.commands().isEmpty());
    }

    @Test
    void aRawColumnKeepsItsDefinition() {
        Blueprint table = creating();
        ColumnDefinition raw = table.rawColumn("flags", "integer default 0");

        assertEquals(ColumnType.RAW, raw.type());
        assertEquals("integer default 0", raw.rawDefinition().get());
        assertFalse(table.string("name").rawDefinition().isPresent());
    }

    @Test
    void impossibleGeneratedColumnsAreRefused() {
        Blueprint both = creating();
        both.integer("a").virtualAs("1").storedAs("2");
        Blueprint withDefault = creating();
        withDefault.integer("a").storedAs("1").defaultValue(3);
        Blueprint withCurrent = creating();
        withCurrent.timestamp("a").useCurrent().virtualAs("1");
        Blueprint withIncrement = creating();
        withIncrement.integer("a").autoIncrement().storedAs("1");
        Blueprint withPrimary = creating();
        withPrimary.integer("a").primary().storedAs("1");

        for (Blueprint table : Arrays.asList(both, withDefault, withCurrent, withIncrement, withPrimary)) {
            assertCode(DiwanDatabaseErrorCode.INVALID_COLUMN_DEFINITION, () -> table.prepare(63, String::length));
        }
    }

    @Test
    void blankSqlIsRefused() {
        Blueprint table = creating();

        assertCode(DiwanDatabaseErrorCode.INVALID_COLUMN_DEFINITION, () -> table.integer("a").check(" "));
        assertCode(DiwanDatabaseErrorCode.INVALID_COLUMN_DEFINITION, () -> table.integer("b").storedAs(""));
        assertCode(DiwanDatabaseErrorCode.INVALID_COLUMN_DEFINITION, () -> table.check("c", "\t"));
        assertThrows(NullPointerException.class, () -> table.rawColumn("d", null));
    }

    @Test
    void aGrammarThatCannotWriteChecksRefusesThemInsteadOfDroppingThem() {
        SchemaGrammar grammar = new SchemaGrammar() {
            @Override
            public int maxIdentifierLength() {
                return 63;
            }

            @Override
            public int identifierLength(String name) {
                return name.length();
            }
        };
        Blueprint table = creating();
        table.integer("a").check("a > 0");
        table.prepare(63, String::length);

        assertCode(DiwanDatabaseErrorCode.UNSUPPORTED_BY_DRIVER, () -> grammar.compile(table, unusedConnection()));
    }

    private static Connection unusedConnection() {
        return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                new Class<?>[] {Connection.class}, (proxy, method, args) -> {
                    throw new AssertionError("the grammar should refuse before using the connection");
                });
    }

    @Test
    void theBaseGrammarNamesNoDatabase() {
        SchemaGrammar grammar = new SchemaGrammar() {
            @Override
            public int maxIdentifierLength() {
                return 63;
            }

            @Override
            public int identifierLength(String name) {
                return name.length();
            }
        };

        assertCode(DiwanDatabaseErrorCode.UNSUPPORTED_BY_DRIVER, grammar::driverName);
    }

    @Test
    void aCheckNumberWithAHugeScaleIsRefused() {
        Blueprint table = creating();

        assertCode(DiwanDatabaseErrorCode.INVALID_CHECK_DEFINITION,
                () -> table.check("huge_check").column("amount").greaterThan(new java.math.BigDecimal("1E+999999999")));
    }
}
