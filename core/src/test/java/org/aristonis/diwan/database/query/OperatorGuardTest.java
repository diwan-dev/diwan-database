// --- about start ---
// desc: Tests that the builder accepts only the operators its grammar lists and refuses the rest.
// --- about end ---
package org.aristonis.diwan.database.query;

import static org.aristonis.diwan.database.query.ErrorAsserts.assertCode;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/** The builder writes only operators its grammar lists, and refuses any other before SQL. */
class OperatorGuardTest {

    private static final DiwanDatabaseErrorCode REFUSED = DiwanDatabaseErrorCode.INVALID_WHERE_OPERATOR;

    private static final List<String> STANDARD = List.of("=", "<", ">", "<=", ">=", "<>", "!=", "like", "not like",
            "is", "is not", "&", "|", "^", "<<", ">>");

    /** A grammar whose database runs exactly the given operators: it drops the rest of the standard set. */
    private static final class ListedGrammar extends QueryGrammar {
        private final Set<String> unsupported;
        private final Set<String> extra;

        ListedGrammar(String... operators) {
            super("");
            List<String> listed = Arrays.asList(operators);
            Set<String> missing = new LinkedHashSet<>(STANDARD);
            missing.removeAll(listed);
            Set<String> added = new LinkedHashSet<>(listed);
            added.removeAll(STANDARD);
            this.unsupported = Collections.unmodifiableSet(missing);
            this.extra = Collections.unmodifiableSet(added);
        }

        @Override
        protected Set<String> unsupportedOperators() {
            return unsupported;
        }

        @Override
        protected Set<String> extraOperators() {
            return extra;
        }

        @Override
        public int eagerKeyChunkSize() {
            return 900;
        }

        @Override
        public int inlineKeyChunkSize() {
            return 20_000;
        }
    }

    private static Builder table(String... operators) {
        QueryFactory factory = QueryFactory.of(TestQueries.connection(""), new ListedGrammar(operators), new Processor());
        return factory.table("t");
    }

    private static void assertRefusedNothingAdded(Builder query, Executable call) {
        assertCode(REFUSED, call);
        assertTrue(query.getWheres().isEmpty());
        assertTrue(query.getHavings().isEmpty());
        assertTrue(query.getBindings().isEmpty());
    }

    @Test
    void aGrammarWithoutCaretRefusesIt() {
        Builder query = table("=", "like");

        assertRefusedNothingAdded(query, () -> query.where("a", "^", 1));
    }

    @Test
    void theMessageNamesTheOperatorTheCallerWrote() {
        Builder query = table("=");

        Throwable failure = assertThrows(Throwable.class, () -> query.where("a", "^", 1));

        assertTrue(failure.getMessage().contains("Operator not supported by this database: ^"));
    }

    @Test
    void aRefusedOperatorIsEscapedAndCutInTheMessage() {
        Builder query = table("=");

        Throwable failure = assertThrows(Throwable.class,
                () -> query.where("a", "^\r\n" + "x".repeat(100_000), 1));

        String message = failure.getMessage();
        assertTrue(message.contains("Operator not supported by this database: ^\\r\\nxx"), message);
        assertTrue(message.length() < 1_000, () -> "length " + message.length());
    }

    @Test
    void aGrammarWithIlikeAcceptsItAndWritesItAsListed() {
        Builder query = table("=", "ilike").where("a", "ILIKE", "x");

        Where.Basic where = assertInstanceOf(Where.Basic.class, query.getWheres().get(0));
        assertEquals("ilike", where.operator());
        assertEquals(List.of("x"), query.getBindings());
    }

    @Test
    void aListedOperatorWithNullIsRefusedUnlessItIsEquality() {
        Builder query = table("=", "<>", "!=", "ilike", "like");

        assertRefusedNothingAdded(query, () -> query.where("a", "ilike", null));
        assertRefusedNothingAdded(query, () -> query.where("a", "LIKE", null));
        assertInstanceOf(Where.Null.class, query.where("a", "=", null).getWheres().get(0));
        assertInstanceOf(Where.NotNull.class, query.where("b", "!=", null).getWheres().get(1));
        assertInstanceOf(Where.NotNull.class, query.where("c", "<>", null).getWheres().get(2));
    }

    @Test
    void whereColumnAndOrWhereColumnRefuseAnUnlistedOperator() {
        Builder query = table("=");

        assertRefusedNothingAdded(query, () -> query.whereColumn("a", "<", "b"));
        assertRefusedNothingAdded(query, () -> query.orWhereColumn("a", "<", "b"));
    }

    @Test
    void joinOnRefusesAnUnlistedOperator() {
        Builder query = table("=");

        assertRefusedNothingAdded(query, () -> query.join("u", j -> j.on("a", "<", "b")));
        assertRefusedNothingAdded(query, () -> query.join("u", j -> j.on("a", "=", "b").orOn("a", "<", "b")));
        assertRefusedNothingAdded(query, () -> query.join("u", "a", "<", "b"));
    }

    @Test
    void havingRefusesAnUnlistedOperator() {
        Builder query = table("=");

        assertRefusedNothingAdded(query, () -> query.having("a", "<", 1));
        assertRefusedNothingAdded(query, () -> query.orHaving("a", "<", 1));
    }

    @Test
    void whereAnyAllAndNoneRefuseBeforeTheGroupOpens() {
        Builder query = table("=", "like");
        List<String> columns = List.of("a", "b");

        assertRefusedNothingAdded(query, () -> query.whereAny(columns, "<", 1));
        assertRefusedNothingAdded(query, () -> query.whereAll(columns, "<", 1));
        assertRefusedNothingAdded(query, () -> query.whereNone(columns, "<", 1));
        assertRefusedNothingAdded(query, () -> query.whereAny(columns, "like", null));
    }

    @Test
    void aSubqueryComparisonRefusesAnUnlistedOperator() {
        Builder query = table("=");
        Builder inner = table("=").select("x").where("y", 1);

        assertRefusedNothingAdded(query, () -> query.where("a", "<", inner));
        assertRefusedNothingAdded(query, () -> query.where(inner, "<", 5));
        assertRefusedNothingAdded(query, () -> query.where(q -> q.select("x").from("o"), "<", 5));
    }

    @Test
    void dateWheresAndRowValuesRefuseAnUnlistedOperator() {
        Builder query = table("=");

        assertRefusedNothingAdded(query, () -> query.whereDate("a", "<", "2020-01-01"));
        assertRefusedNothingAdded(query, () -> query.whereRowValues(List.of("a"), "<", List.of(1)));
    }

    @Test
    void theBaseGrammarListsTheStandardOperatorsInOrder() {
        assertEquals(List.of("=", "<", ">", "<=", ">=", "<>", "!=", "like", "not like", "is", "is not",
                "&", "|", "^", "<<", ">>"), List.copyOf(TestQueries.db().table("t").getGrammar().getOperators()));
    }

    @Test
    void anOperatorIsFoldedWithoutTheDefaultLocale() {
        Locale saved = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("tr-TR"));
        try {
            Where.Basic where = assertInstanceOf(Where.Basic.class,
                    TestQueries.db().table("t").where("a", "LIKE", "x%").getWheres().get(0));

            assertEquals("like", where.operator());
        } finally {
            Locale.setDefault(saved);
        }
    }

    @Test
    void kelvinSignAndDottedCapitalIAreRefused() {
        Builder query = TestQueries.db().table("t");

        assertRefusedNothingAdded(query, () -> query.where("a", "LI\u212AE", "x"));
        assertRefusedNothingAdded(query, () -> query.where("a", "L\u0130KE", "x"));
    }
}
