// --- about start ---
// desc: Reads SQL state classes and folds product names without depending on the default locale.
// outline: stateClass, fold, isSqliteName, isPostgresName
// --- about end ---
package org.aristonis.diwan.database.jdbc.spi;

import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.internal.AsciiCase;

/**
 * Reads SQL states and folds product names the same way for every dialect.
 *
 * <p>This class and {@link JdbcDialects} are the one place core names databases: the product-name
 * match here backs the missing-module hint, which has to live in core.
 *
 * @apiNote Internal: for the dialects of this library.
 */
@Internal
public final class SqlStates {

    private static final int SQL_STATE_LENGTH = 5;
    private static final int STATE_CLASS_LENGTH = 2;
    private static final String SQLITE_NAME = "sqlite";
    private static final String SQLITE_NAME_WITH_VERSION_PREFIX = "sqlite ";
    private static final String POSTGRESQL_NAME = "postgresql";

    private SqlStates() {
    }

    /**
     * Returns the two-character class of a SQL state.
     *
     * @param state the SQL state, or {@code null}
     * @return the class, or {@code null} when the state is absent or not five characters long
     */
    public static String stateClass(String state) {
        if (state == null || state.length() != SQL_STATE_LENGTH) {
            return null;
        }
        return state.substring(0, STATE_CLASS_LENGTH);
    }

    /**
     * Tells whether a folded product name is SQLite's: {@code sqlite} or {@code sqlite} followed by a
     * space and a version. One rule for the provider and for the missing-module check, so they cannot
     * disagree.
     *
     * @param foldedName the name after {@link #fold(String)}, never {@code null}
     * @return {@code true} for a SQLite name; {@code false} for any other, such as {@code sqlite3}
     */
    public static boolean isSqliteName(String foldedName) {
        return SQLITE_NAME.equals(foldedName) || foldedName.startsWith(SQLITE_NAME_WITH_VERSION_PREFIX);
    }

    /**
     * Tells whether a folded product name is PostgreSQL's, which is exactly {@code postgresql}.
     *
     * @param foldedName the name after {@link #fold(String)}, never {@code null}
     * @return {@code true} for the PostgreSQL name
     */
    public static boolean isPostgresName(String foldedName) {
        return POSTGRESQL_NAME.equals(foldedName);
    }

    /**
     * Folds the letters A to Z to lower case and changes nothing else.
     *
     * <p>The default locale and the full Unicode case rules are left out on purpose: a Turkish locale
     * would fold {@code I} to a dotless letter, and a letter such as the long s would fold into a
     * plain one, so a product name would match under one setting and not under another.
     *
     * @param text the text, or {@code null}
     * @return the folded text; the empty string for {@code null}
     */
    public static String fold(String text) {
        if (text == null) {
            return "";
        }
        return AsciiCase.lower(text);
    }
}
