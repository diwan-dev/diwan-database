// --- about start ---
// desc: Lets one database engine offer template copies to the testing kit through ServiceLoader.
// outline: TemplateCopiesProvider, supports, create
// --- about end ---
package org.aristonis.diwan.database.testing.spi;

import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;

/**
 * Offers the template copies of one database to the testing kit.
 *
 * <p>The kit finds every provider with {@link java.util.ServiceLoader}, asks each whether it
 * {@linkplain #supports supports} the driver of the run, and calls {@link #create} on the one that
 * does. Two providers for one driver is an error.
 */
@Internal
public interface TemplateCopiesProvider {

    /**
     * Tells whether this provider serves a database driver.
     *
     * @param driverName the driver name of the run's schema, never {@code null}; compare it with an
     *     exact, case-sensitive {@code equals}
     * @return {@code true} if this provider builds copies for that database
     */
    boolean supports(String driverName);

    /**
     * Creates the copies of one run.
     *
     * @param request what the kit knows about the run, never {@code null}
     * @return the copies, never {@code null}
     * @throws DiwanDatabaseException if this provider cannot copy the given target, for example
     *     with code {@code TEMPLATE_DIRECTORY_REQUIRED} for a SQLite database without a directory
     */
    TemplateCopies create(TemplateRequest request);
}
