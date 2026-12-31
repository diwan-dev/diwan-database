// --- about start ---
// desc: Finds the conflict and deferred key clauses of a SQLite create table statement, which a
//   table rebuild would drop, and the part of the table each belongs to.
// outline: find, Part, Clause
// --- about end ---
package org.aristonis.diwan.database.sqlite;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Finds the clauses of a table definition that a rebuild cannot write back, because no SQLite
 * pragma reports them: {@code on conflict} on a primary key, unique or not null constraint, and
 * {@code deferrable initially deferred} on a foreign key.
 *
 * <p>A clause that only spells out SQLite's default is not reported, since dropping it changes
 * nothing: {@code on conflict abort}, and every deferral form other than a {@code deferrable
 * initially deferred} without {@code not}, all of which check the key at once. Words inside
 * literals, quoted names, comments and parentheses are never read as a clause.
 *
 * <p>Each clause names the part it belongs to, so a change that removes that part is not refused.
 * A deferral whose foreign key the text around it does not show has the part {@code UNTIED}.
 */
final class SQLiteUncarriedClauses {

    enum Part { PRIMARY_KEY, NOT_NULL, UNIQUE, FOREIGN_KEY, UNTIED }

    static final class Clause {
        final Part part;
        final String description;
        // The column of a not null clause, or the columns of a foreign key; empty for the others.
        final List<String> columns;

        private Clause(Part part, String description, List<String> columns) {
            this.part = part;
            this.description = description;
            this.columns = columns;
        }
    }

    private SQLiteUncarriedClauses() {
    }

    // Takes the parts of SQLiteSqlTokens.parts; the trailing table options hold neither clause.
    static List<Clause> find(List<List<SQLiteSqlTokens.Token>> parts) {
        List<Clause> found = new ArrayList<>();
        for (List<SQLiteSqlTokens.Token> part : parts) {
            findInPart(part, found);
        }
        return found;
    }

    private static void findInPart(List<SQLiteSqlTokens.Token> part, List<Clause> found) {
        boolean isColumn = !SQLiteSqlTokens.isTableConstraint(part);
        // The constraint an on conflict clause belongs to; null where SQLite ignores the clause.
        Part owner = null;
        // The columns of the foreign key a deferral would belong to; empty while none is known.
        List<String> keyColumns = Collections.emptyList();
        int depth = 0;
        for (int i = 0; i < part.size(); i++) {
            SQLiteSqlTokens.Token token = part.get(i);
            if (token.isPunct('(')) {
                depth++;
            } else if (token.isPunct(')')) {
                depth--;
            } else if (depth != 0) {
                continue;
            } else if (isConstraintStart(token)) {
                owner = token.isWord("primary") ? Part.PRIMARY_KEY
                        : token.isWord("unique") ? Part.UNIQUE : null;
                // A table part may hold several constraints with no comma between them.
                keyColumns = isColumn ? keyColumns : Collections.emptyList();
            } else if (token.isWord("null")) {
                owner = isWordAt(part, i - 1, "not") ? Part.NOT_NULL : null;
            } else if (isColumn && token.isWord("references")) {
                keyColumns = Collections.singletonList(part.get(0).text);
            } else if (!isColumn && token.isWord("foreign") && isWordAt(part, i + 1, "key")) {
                keyColumns = namesInParentheses(part, i + 2);
            } else if (owner != null && isConflictClause(part, i)
                    && !isWordAt(part, i + 2, "abort")) {
                String column = isColumn ? part.get(0).text : null;
                found.add(conflict(owner, part.get(i + 2).text, column));
            } else if (token.isWord("deferrable") && !isWordAt(part, i - 1, "not")
                    && isWordAt(part, i + 1, "initially") && isWordAt(part, i + 2, "deferred")) {
                found.add(new Clause(keyColumns.isEmpty() ? Part.UNTIED : Part.FOREIGN_KEY,
                        "a DEFERRABLE INITIALLY DEFERRED foreign key", keyColumns));
            }
        }
    }

    private static boolean isConstraintStart(SQLiteSqlTokens.Token token) {
        return token.isWord("primary") || token.isWord("unique") || token.isWord("check");
    }

    private static Clause conflict(Part owner, String action, String column) {
        String constraint = owner.name().toLowerCase(Locale.ROOT).replace('_', ' ');
        String description = "an ON CONFLICT " + action.toUpperCase(Locale.ROOT) + " clause on a "
                + constraint + " constraint";
        List<String> columns = owner == Part.NOT_NULL && column != null
                ? Collections.singletonList(column) : Collections.emptyList();
        return new Clause(owner, description, columns);
    }

    private static List<String> namesInParentheses(List<SQLiteSqlTokens.Token> part, int open) {
        List<String> names = new ArrayList<>();
        for (int i = open + 1; i < part.size() && !part.get(i).isPunct(')'); i++) {
            if (!part.get(i).isPunct(',')) {
                names.add(part.get(i).text);
            }
        }
        return names;
    }

    private static boolean isConflictClause(List<SQLiteSqlTokens.Token> part, int i) {
        return isWordAt(part, i, "on") && isWordAt(part, i + 1, "conflict") && i + 2 < part.size();
    }

    private static boolean isWordAt(List<SQLiteSqlTokens.Token> part, int i, String word) {
        return i >= 0 && i < part.size() && part.get(i).isWord(word);
    }
}
