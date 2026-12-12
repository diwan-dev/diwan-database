// --- about start ---
// desc: Offers the SQLite template copy engine to the test kit, found by the service loader.
// outline: SQLiteTemplateCopiesProvider, supports, create
// --- about end ---
package org.aristonis.diwan.database.testing.sqlite;

import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.testing.internal.TestingErrors;
import org.aristonis.diwan.database.testing.spi.TemplateCopies;
import org.aristonis.diwan.database.testing.spi.TemplateCopiesProvider;
import org.aristonis.diwan.database.testing.spi.TemplateRequest;

/**
 * The template copy engine for SQLite, where the template and every copy are files in a directory.
 *
 * <p>Found by the service loader; application code does not create it.
 */
@Internal
public final class SQLiteTemplateCopiesProvider implements TemplateCopiesProvider {

    private static final String DRIVER = "sqlite";

    /** Creates the provider for the service loader. */
    public SQLiteTemplateCopiesProvider() {
    }

    /**
     * Tells whether the database is SQLite.
     *
     * @param driverName the driver name of the root connection's schema, never {@code null}
     * @return {@code true} for {@code sqlite}, compared exactly
     */
    @Override
    public boolean supports(String driverName) {
        return DRIVER.equals(driverName);
    }

    /**
     * Creates the file-based copies of one run.
     *
     * @param request the run's template settings and root connection, never {@code null}
     * @return the copies, never {@code null}
     * @throws DiwanDatabaseException with code {@code TEMPLATE_DIRECTORY_REQUIRED} if the request has
     *     no directory, which means an in-memory target
     */
    @Override
    public TemplateCopies create(TemplateRequest request) {
        if (!request.directory().isPresent()) {
            throw TestingErrors.templateDirectoryRequired("Template mode cannot copy an in-memory SQLite"
                    + " database. Give directory(Path) so each test copies a template file, or use rollback or"
                    + " truncate mode");
        }
        return new SQLiteFileTemplateCopies(request.name(), request.root(), request.directory().get(),
                request.schema(), request.isDroppingStale());
    }
}
