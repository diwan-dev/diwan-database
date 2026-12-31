// --- about start ---
// desc: Refuses a rollback or reset that would reach records whose migrations were not
//   supplied.
// outline: names
// --- about end ---
package org.aristonis.diwan.database.migrations;

import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.Internal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Refuses a rollback or reset that would reach records whose migrations the migrator was not given.
 *
 * <p>Its code is {@code diwan.database.MIGRATIONS_MISSING}, of kind {@code CONFIG}; the context
 * holds {@code count}.
 *
 * <p>This usually means older code is rolling back a newer database. Undoing the migrations it does
 * know while leaving the others in place can drop tables that newer migrations still depend on, so
 * the migrator refuses before it undoes anything. Deploy the code that has these migrations, or
 * build the migrator with {@link Migrator.Builder#allowMissingOnRollback()} to undo the known ones
 * and keep the unknown records.
 */
public final class MissingMigrationsException extends DiwanDatabaseException {

    private static final long serialVersionUID = 2L;

    /** Longest part of a name shown in the message. */
    private static final int MAX_SHOWN = 191;

    /** The names of the records without a migration; an {@code ArrayList}, never changed. */
    private final ArrayList<String> names;

    /**
     * Creates the exception for records that have no migration.
     *
     * @param names the records' migration names, never {@code null} or empty
     */
    @Internal
    public MissingMigrationsException(List<String> names) {
        super(MigrationErrorCode.MIGRATIONS_MISSING,
                names.size() + " recorded migration(s) are unknown to this migrator, for example "
                        + printable(names.get(0)) + "; nothing was rolled back",
                context(names));
        this.names = new ArrayList<>(names);
    }

    private static Map<String, Object> context(List<String> found) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("count", Integer.valueOf(found.size()));
        return context;
    }

    // The name is read from the migrations table, so it is clipped and stripped of control
    // characters before it reaches a log line.
    private static String printable(String name) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < name.length() && i < MAX_SHOWN; i++) {
            char c = name.charAt(i);
            text.append(Character.isISOControl(c) || c == '\u2028' || c == '\u2029' ? '?' : c);
        }
        return name.length() > MAX_SHOWN ? text + "..." : text.toString();
    }

    /**
     * Returns the names of the records without a migration, newest first.
     *
     * @return an unmodifiable list, never {@code null} or empty
     */
    public List<String> names() {
        return Collections.unmodifiableList(names);
    }
}
