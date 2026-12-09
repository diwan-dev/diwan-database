// --- about start ---
// desc: Chooses the template copy engine of a run from the database its root connection is on.
// --- about end ---
package org.aristonis.diwan.database.testing;

import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.schema.Schema;

/** Chooses the {@link TemplateCopies} of a run by the database the root connection is on. */
final class TemplateCopiesSelector {

    private static final String PGSQL = "pgsql";
    private static final String SQLITE = "sqlite";

    private TemplateCopiesSelector() {
    }

    /**
     * Chooses the copies for the database behind the run connection.
     *
     * @param settings the extension's settings, never {@code null}
     * @param run the run's root connection, never {@code null}
     * @return the copies, never {@code null}
     * @throws DiwanDatabaseException with code {@code TEMPLATE_DRIVER_UNSUPPORTED} if the database is not
     *     PostgreSQL or SQLite, {@code TEMPLATE_DIRECTORY_REQUIRED} if it is SQLite without a
     *     {@code directory}, which means an in-memory target, or {@code OPTION_NOT_APPLICABLE} if it is
     *     PostgreSQL with one
     */
    static TemplateCopies choose(TemplateSettings settings, RunConnection run) {
        Schema schema = settings.schema().apply(run.connection());
        String driver = schema.driverName();
        if (PGSQL.equals(driver)) {
            if (settings.directory() != null) {
                throw TestingErrors.optionNotApplicable("directory() applies to SQLite template mode, not to"
                        + " PostgreSQL: a PostgreSQL copy is a database on the server. Remove directory(Path)");
            }
            return new PostgresTemplateCopies(settings.name(), run, settings.schema(), settings.strategy(),
                    settings.isDroppingStale());
        }
        if (SQLITE.equals(driver)) {
            if (settings.directory() == null) {
                throw TestingErrors.templateDirectoryRequired("Template mode cannot copy an in-memory SQLite"
                        + " database. Give directory(Path) so each test copies a template file, or use rollback or"
                        + " truncate mode");
            }
            return new SQLiteFileTemplateCopies(settings.name(), run, settings.directory(),
                    settings.schema(), settings.isDroppingStale());
        }
        throw TestingErrors.templateDriverUnsupported(
                "Template mode supports PostgreSQL and SQLite, not '" + driver + "'", driver);
    }
}
