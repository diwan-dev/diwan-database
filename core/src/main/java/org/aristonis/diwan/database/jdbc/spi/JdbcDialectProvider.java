// --- about start ---
// desc: Announces a JDBC dialect for the database product names it supports.
// outline: supports, priority, dialect
// --- about end ---
package org.aristonis.diwan.database.jdbc.spi;

/**
 * Announces a {@link JdbcDialect} for the database product names it supports.
 *
 * <p>A database module registers an implementation through {@link java.util.ServiceLoader}, so core
 * needs no change for a new database.
 */
public interface JdbcDialectProvider {

    /**
     * Tells whether this provider serves a database.
     *
     * @param productName the product name from the JDBC metadata, folded to lower case with
     *     {@link SqlStates#fold(String)}, never {@code null}
     * @return {@code true} when the dialect fits that database
     */
    boolean supports(String productName);

    /**
     * Ranks this provider when several support the same name; the highest wins.
     *
     * @return the priority, {@code 0} by default
     */
    default int priority() {
        return 0;
    }

    /**
     * Gives the dialect.
     *
     * @return the dialect, never {@code null}
     */
    JdbcDialect dialect();
}
