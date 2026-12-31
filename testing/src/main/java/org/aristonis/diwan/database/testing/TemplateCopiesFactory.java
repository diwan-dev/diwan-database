// --- about start ---
// desc: Creates the template copies of a run from the settings and the run's root connection.
// outline: TemplateCopiesFactory, create
// --- about end ---
package org.aristonis.diwan.database.testing;

import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.testing.spi.TemplateCopies;

/** Creates the {@link TemplateCopies} of a run from the settings and the run's root connection. */
@FunctionalInterface
interface TemplateCopiesFactory {

    /**
     * Creates the copies of one run.
     *
     * @param settings the extension's settings, never {@code null}
     * @param run the run's root connection, never {@code null}
     * @return the copies, never {@code null}
     * @throws DiwanDatabaseException with code {@code TEMPLATE_DRIVER_UNSUPPORTED},
     *     {@code TEMPLATE_PROVIDER_CONFLICT}, {@code TEMPLATE_PROVIDER_FAILED} or
     *     {@code TEMPLATE_DIRECTORY_REQUIRED} if the target is not supported, for example a file engine
     *     given no directory
     */
    TemplateCopies create(TemplateSettings settings, RunConnection run);
}
