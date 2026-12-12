// --- about start ---
// desc: Chooses the template copy engine of a run from the providers on the class path.
// outline: choose, load, pick
// --- about end ---
package org.aristonis.diwan.database.testing;

import java.util.ArrayList;
import java.util.List;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.schema.Schema;
import org.aristonis.diwan.database.testing.internal.TestingErrors;
import org.aristonis.diwan.database.testing.spi.TemplateCopies;
import org.aristonis.diwan.database.testing.spi.TemplateCopiesProvider;

/** Chooses the {@link TemplateCopies} of a run among the {@link TemplateCopiesProvider}s found. */
final class TemplateProviders {

    private TemplateProviders() {
    }

    /**
     * Chooses the copies for the database behind the run connection.
     *
     * @param settings the extension's settings, never {@code null}
     * @param run the run's root connection, never {@code null}
     * @return the copies, never {@code null}
     * @throws DiwanDatabaseException with code {@code TEMPLATE_PROVIDER_FAILED} if a provider cannot
     *     be loaded, {@code TEMPLATE_DRIVER_UNSUPPORTED} if none supports the database,
     *     {@code TEMPLATE_PROVIDER_CONFLICT} if two do, or the code its provider throws for a target
     *     it cannot copy
     */
    static TemplateCopies choose(TemplateSettings settings, RunConnection run) {
        List<TemplateCopiesProvider> providers = load(ServiceLoader.load(
                TemplateCopiesProvider.class, TemplateCopiesProvider.class.getClassLoader()));
        Schema schema = settings.schema().apply(run.connection());
        TemplateCopiesProvider provider = pick(schema.driverName(), providers);
        return provider.create(settings.request(run.connection()));
    }

    /**
     * Reads every provider of a discovered set, turning a load failure into a named error.
     *
     * @param discovered the providers found by the service loader, or a stand-in for tests
     * @return the providers, never {@code null}
     * @throws DiwanDatabaseException with code {@code TEMPLATE_PROVIDER_FAILED} if one cannot be loaded
     */
    static List<TemplateCopiesProvider> load(Iterable<TemplateCopiesProvider> discovered) {
        List<TemplateCopiesProvider> providers = new ArrayList<>();
        try {
            for (TemplateCopiesProvider provider : discovered) {
                providers.add(provider);
            }
        } catch (ServiceConfigurationError e) {
            throw TestingErrors.templateProviderFailed(
                    "A template engine provider could not be loaded.", providerName(e), e);
        }
        return providers;
    }

    /**
     * Asks every provider whether it supports the driver and returns the only one that does.
     *
     * @param driverName the driver name of the run's schema, never {@code null}
     * @param providers the providers to ask, never {@code null}
     * @return the provider that supports the driver, never {@code null}
     * @throws DiwanDatabaseException with code {@code TEMPLATE_DRIVER_UNSUPPORTED} if none does, or
     *     {@code TEMPLATE_PROVIDER_CONFLICT} if two or more do
     */
    static TemplateCopiesProvider pick(String driverName, List<TemplateCopiesProvider> providers) {
        List<TemplateCopiesProvider> matches = new ArrayList<>();
        for (TemplateCopiesProvider provider : providers) {
            if (provider.supports(driverName)) {
                matches.add(provider);
            }
        }
        if (matches.isEmpty()) {
            throw TestingErrors.templateDriverUnsupported("No template engine for the database '" + driverName
                    + "' is on the class path", driverName);
        }
        if (matches.size() > 1) {
            List<String> names = new ArrayList<>();
            for (TemplateCopiesProvider match : matches) {
                names.add(match.getClass().getName());
            }
            names.sort(null);
            String joined = String.join(", ", names);
            throw TestingErrors.templateProviderConflict("More than one template engine supports the database '"
                    + driverName + "': " + joined, driverName, joined);
        }
        return matches.get(0);
    }

    private static String providerName(ServiceConfigurationError error) {
        String message = error.getMessage();
        if (message == null) {
            return "unknown";
        }
        int start = message.indexOf(TemplateCopiesProvider.class.getName());
        return start < 0 ? message : message.substring(start);
    }
}
