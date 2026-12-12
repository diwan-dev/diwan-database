// --- about start ---
// desc: Offers the PostgreSQL template copy engine to the test kit, found by the service loader.
// outline: PostgresTemplateCopiesProvider, supports, create
// --- about end ---
package org.aristonis.diwan.database.testing.pgsql;

import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.testing.spi.TemplateCopies;
import org.aristonis.diwan.database.testing.spi.TemplateCopiesProvider;
import org.aristonis.diwan.database.testing.spi.TemplateRequest;

/**
 * The template copy engine for PostgreSQL, where the template and every copy are databases on the
 * server.
 *
 * <p>Found by the service loader; application code does not create it. The request's directory is
 * ignored, because a PostgreSQL copy lives on the server and not in a folder.
 */
@Internal
public final class PostgresTemplateCopiesProvider implements TemplateCopiesProvider {

    private static final String DRIVER = "pgsql";

    /** Creates the provider for the service loader. */
    public PostgresTemplateCopiesProvider() {
    }

    /**
     * Tells whether the database is PostgreSQL.
     *
     * @param driverName the driver name of the root connection's schema, never {@code null}
     * @return {@code true} for {@code pgsql}, compared exactly
     */
    @Override
    public boolean supports(String driverName) {
        return DRIVER.equals(driverName);
    }

    /**
     * Creates the server-side copies of one run.
     *
     * @param request the run's template settings and root connection, never {@code null}
     * @return the copies, never {@code null}
     */
    @Override
    public TemplateCopies create(TemplateRequest request) {
        return new PostgresTemplateCopies(request.name(), request.root(), request.schema(),
                request.strategy(), request.isDroppingStale());
    }
}
