// --- about start ---
// desc: A way a database copies a template when it creates a database from one.
// outline: CopyStrategy, name
// --- about end ---
package org.aristonis.diwan.database.schema;

/**
 * A way a database copies a template when it creates a database from one.
 *
 * <p>The standard one is {@link StandardCopyStrategy#FILE_COPY}. A database module may add its own
 * strategies; a grammar lists the ones it accepts, and any other is refused.
 */
public interface CopyStrategy {

    /**
     * Returns the name of the strategy.
     *
     * @return the name, never {@code null}
     */
    String name();
}
