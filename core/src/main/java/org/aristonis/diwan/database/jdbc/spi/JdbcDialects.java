// --- about start ---
// desc: Picks the JDBC dialect for a database product name from the built-in and ServiceLoader
//   providers.
// outline: create, find, findLenient
// --- about end ---
package org.aristonis.diwan.database.jdbc.spi;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.ServiceConfigurationError;
import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.exception.internal.ConnectionErrors;

/**
 * Picks the {@link JdbcDialect} for a database product name.
 *
 * <p>The provider list is built once and never changes. The provider with the highest
 * {@link JdbcDialectProvider#priority()} that supports the name wins; equal priorities go by provider
 * class name, so the pick is the same on every run. A name that no provider supports gets the
 * {@link GenericJdbcDialect}, except the names of databases this library supports, which fail fast
 * when their module is missing from the class path.
 *
 * <p>This class and {@link SqlStates} are the one place core names databases. The missing-module
 * hint has to live in core because it fires exactly when the database's own module is absent.
 */
public final class JdbcDialects {

    private static final String POSTGRESQL_ARTIFACT = "diwan-database-pgsql";
    private static final String SQLITE_ARTIFACT = "diwan-database-sqlite-jdbc";

    private static final Comparator<JdbcDialectProvider> PICK_ORDER =
            Comparator.comparingInt(JdbcDialectProvider::priority).reversed()
                    .thenComparing(provider -> provider.getClass().getName());

    private final List<JdbcDialectProvider> providers;

    /**
     * Creates a registry over an explicit provider list, for tests.
     *
     * @param providers the providers, never {@code null}; copied
     */
    JdbcDialects(List<JdbcDialectProvider> providers) {
        List<JdbcDialectProvider> sorted = new ArrayList<>(providers);
        sorted.sort(PICK_ORDER);
        this.providers = Collections.unmodifiableList(sorted);
    }

    /**
     * Picks the dialect of a database and fails fast for a supported database without its module.
     *
     * @param productName the product name from the JDBC metadata, may be {@code null}
     * @return the dialect, never {@code null}; the generic dialect for a {@code null} or unknown name
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code
     *     {@code DIALECT_MODULE_MISSING} if the name is a supported database with no provider
     */
    public JdbcDialect find(String productName) {
        String name = SqlStates.fold(productName);
        JdbcDialectProvider provider = pick(name);
        if (provider != null) {
            return provider.dialect();
        }
        String artifact = missingArtifact(name);
        if (artifact != null) {
            throw ConnectionErrors.dialectModuleMissing(
                    "The database dialect module is not on the class path; add " + artifact + ".",
                    productName, artifact);
        }
        return GenericJdbcDialect.INSTANCE;
    }

    /**
     * Picks the dialect of a database and never fails for a missing module.
     *
     * @param productName the product name from the JDBC metadata, may be {@code null}
     * @return the dialect, never {@code null}; the generic dialect for a {@code null} or unknown name
     */
    public JdbcDialect findLenient(String productName) {
        JdbcDialectProvider provider = pick(SqlStates.fold(productName));
        return provider == null ? GenericJdbcDialect.INSTANCE : provider.dialect();
    }

    private JdbcDialectProvider pick(String foldedName) {
        for (JdbcDialectProvider provider : providers) {
            if (provider.supports(foldedName)) {
                return provider;
            }
        }
        return null;
    }

    private static String missingArtifact(String foldedName) {
        if (SqlStates.isPostgresName(foldedName)) {
            return POSTGRESQL_ARTIFACT;
        }
        return SqlStates.isSqliteName(foldedName) ? SQLITE_ARTIFACT : null;
    }

    /**
     * Builds a registry from the built-in providers and a discovered set, turning a load failure of
     * the discovered set into a named error instead of skipping the provider.
     *
     * @param builtIn the providers that ship in the module that builds the registry
     * @param discovered the providers found by the service loader, or a stand-in for tests
     * @return the registry, never {@code null}
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code
     *     {@code DIALECT_PROVIDER_FAILED} if a discovered provider cannot be loaded
     */
    @Internal
    public static JdbcDialects create(List<JdbcDialectProvider> builtIn, Iterable<JdbcDialectProvider> discovered) {
        List<JdbcDialectProvider> all = new ArrayList<>(builtIn);
        try {
            for (JdbcDialectProvider provider : discovered) {
                all.add(provider);
            }
        } catch (ServiceConfigurationError e) {
            throw ConnectionErrors.dialectProviderFailed(
                    "A database dialect provider could not be loaded.", providerName(e), e);
        }
        return new JdbcDialects(all);
    }

    private static String providerName(ServiceConfigurationError error) {
        String message = error.getMessage();
        if (message == null) {
            return "unknown";
        }
        int start = message.indexOf(JdbcDialectProvider.class.getName());
        return start < 0 ? message : message.substring(start);
    }
}
