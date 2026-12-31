// --- about start ---
// desc: Tests that every clause a builder can hold has a decision for a delete and update.
// --- about end ---
package org.aristonis.diwan.database.query;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/** A new builder clause must not be dropped by a write without anyone choosing so. */
class WriteClauseGuardTest {

    // The base statement of a delete or update carries these.
    private static final List<String> WRITTEN = Arrays.asList("from", "joins", "wheres");

    // WriteClauseCheck refuses these; a subquery as the table is refused by the write itself.
    private static final List<String> REFUSED =
            Arrays.asList("offset", "groups", "havings", "unions", "fromExpression");

    // None of these changes which rows a write without a limit matches. The union ones are set
    // only beside a union, which is refused.
    private static final List<String> HARMLESS = Arrays.asList("columns", "distinct", "orders",
            "limit", "aggregate", "lock", "unionOrders", "unionLimit", "unionOffset");

    private static final List<String> NOT_CLAUSES =
            Arrays.asList("connection", "grammar", "processor", "bindings");

    @Test
    void everyBuilderFieldIsWrittenRefusedOrHarmless() {
        Set<String> fields = new TreeSet<>();
        for (Field field : BuilderState.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) && !field.isSynthetic()) {
                fields.add(field.getName());
            }
        }
        Set<String> decided = new TreeSet<>(WRITTEN);
        decided.addAll(REFUSED);
        decided.addAll(HARMLESS);
        decided.addAll(NOT_CLAUSES);

        assertEquals(decided, fields, "Decide what a delete and update without a limit do with"
                + " each new builder field: write it, refuse it in WriteClauseCheck, or list it"
                + " here as harmless because it cannot change which rows match");
    }
}
