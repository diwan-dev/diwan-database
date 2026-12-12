// --- about start ---
// desc: Builds the dialect registry of core once, from the providers found on the class path.
// outline: registry
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import java.util.Collections;
import java.util.ServiceLoader;
import org.aristonis.diwan.database.jdbc.spi.JdbcDialectProvider;
import org.aristonis.diwan.database.jdbc.spi.JdbcDialects;

/**
 * Holds the one registry that the JDBC adapter of core uses.
 *
 * <p>The spi package cannot name the dialect modules, so the registry is built here. Core has no
 * built-in dialect: the SQLite and PostgreSQL dialects come from their own modules through
 * {@link ServiceLoader}. A failed build is not kept: the next call tries again and raises the same
 * error.
 *
 * <p>{@link ServiceLoader} uses the context class loader of the thread that makes the first call,
 * and a registry that is built is then fixed for the JVM: providers added to a later class loader
 * are not seen.
 */
final class CoreDialects {

    private static volatile JdbcDialects registry;

    private CoreDialects() {
    }

    /**
     * Gives the registry of this class path, built on the first call.
     *
     * @return the registry, never {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code
     *     {@code DIALECT_PROVIDER_FAILED} if a provider cannot be loaded
     */
    static JdbcDialects registry() {
        JdbcDialects built = registry;
        if (built == null) {
            synchronized (CoreDialects.class) {
                built = registry;
                if (built == null) {
                    built = JdbcDialects.create(Collections.<JdbcDialectProvider>emptyList(),
                            ServiceLoader.load(JdbcDialectProvider.class));
                    registry = built;
                }
            }
        }
        return built;
    }
}
