// --- about start ---
// desc: Checks migration names and migrations-table names before they reach the database.
// outline: checkName, checkTable, checkGroup
// --- about end ---
package org.aristonis.diwan.database.migrations.internal;

import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.migrations.Migration;
import java.util.Objects;
import java.util.function.ToIntFunction;

/** Checks migration names and migrations-table names before they reach the database. */
@Internal
public final class MigrationNames {

    /** Longest migration name; matches the {@code varchar(191)} column, which old MySQL can index. */
    @Internal
    public static final int MAX_NAME_LENGTH = 191;

    /** Longest group name; the group name is stored in a {@code varchar} column of this size. */
    @Internal
    public static final int MAX_GROUP_LENGTH = 63;

    private MigrationNames() {
    }

    /**
     * Checks a migration name.
     *
     * @param name the name, may be {@code null}
     * @return the same name
     * @throws NullPointerException if {@code name} is {@code null}
     * @throws DiwanDatabaseException with code {@code INVALID_MIGRATION_NAME} if the name is blank, too long
     *     or has a control character
     */
    @Internal
    public static String checkName(String name) {
        Objects.requireNonNull(name, "name");
        if (name.trim().isEmpty()) {
            throw MigrationErrors.invalidMigrationName("Migration name is blank");
        }
        if (name.codePointCount(0, name.length()) > MAX_NAME_LENGTH) {
            throw MigrationErrors.invalidMigrationName(
                    "Migration name is longer than " + MAX_NAME_LENGTH + " characters");
        }
        for (int i = 0; i < name.length(); i++) {
            if (Character.isISOControl(name.charAt(i))) {
                throw MigrationErrors.invalidMigrationName("Migration name contains a control character");
            }
        }
        return name;
    }

    /**
     * Checks a full table name, prefix included.
     *
     * <p>Only lowercase letters, digits and underscores are allowed, with no leading digit. The name
     * goes into SQL text unquoted, so this check is what keeps it from carrying SQL; lowercase also
     * matches how PostgreSQL stores unquoted names, which the existence check relies on.
     *
     * <p>The length limit is the database's own: it is {@code maxLength}, counted with
     * {@code lengthOf}, both taken from the schema grammar. PostgreSQL cuts longer names to 63, so
     * the existence check would miss them.
     *
     * @param table the table name, may be {@code null}
     * @param maxLength the longest identifier the database keeps whole
     * @param lengthOf counts a name in the unit of {@code maxLength}, never {@code null}
     * @return the same name
     * @throws NullPointerException if {@code table} or {@code lengthOf} is {@code null}
     * @throws DiwanDatabaseException with code {@code INVALID_MIGRATIONS_TABLE_NAME} if the name breaks the
     *     rule above or is longer than {@code maxLength}
     */
    @Internal
    public static String checkTable(String table, int maxLength, ToIntFunction<String> lengthOf) {
        Objects.requireNonNull(table, "table");
        Objects.requireNonNull(lengthOf, "lengthOf");
        if (table.isEmpty() || lengthOf.applyAsInt(table) > maxLength || !isPlainIdentifier(table)) {
            // The name is not echoed: it may come from configuration a caller does not control.
            throw MigrationErrors.invalidMigrationsTableName(
                    "Migrations table name must match [a-z_][a-z0-9_]* and be at most "
                    + maxLength + " characters, prefix included");
        }
        return table;
    }

    /**
     * Checks a migration group name.
     *
     * <p>Only lowercase letters, digits and underscores are allowed, from one to
     * {@value #MAX_GROUP_LENGTH} characters. A leading digit is fine because the name is only ever a
     * bound value.
     *
     * @param group the group name, never {@code null}
     * @return the same name, never {@code null}
     * @throws NullPointerException if {@code group} is {@code null}
     * @throws DiwanDatabaseException with code {@code INVALID_MIGRATION_GROUP_NAME} if the name breaks the
     *     rule above
     */
    @Internal
    public static String checkGroup(String group) {
        Objects.requireNonNull(group, "group");
        boolean isValid = !group.isEmpty() && group.length() <= MAX_GROUP_LENGTH;
        for (int i = 0; isValid && i < group.length(); i++) {
            char c = group.charAt(i);
            isValid = (c >= 'a' && c <= 'z') || c == '_' || (c >= '0' && c <= '9');
        }
        if (!isValid) {
            throw MigrationErrors.invalidMigrationGroupName(
                    "Migration group name must match [a-z0-9_]+ and be at most "
                    + MAX_GROUP_LENGTH + " characters");
        }
        return group;
    }

    private static boolean isPlainIdentifier(String table) {
        for (int i = 0; i < table.length(); i++) {
            char c = table.charAt(i);
            boolean isAllowed = (c >= 'a' && c <= 'z') || c == '_' || (i > 0 && c >= '0' && c <= '9');
            if (!isAllowed) {
                return false;
            }
        }
        return true;
    }
}
