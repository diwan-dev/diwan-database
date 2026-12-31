// --- about start ---
// desc: Lets a database plug into the JDBC adapter with a dialect and a provider.
// --- about end ---
/**
 * The seam between the JDBC adapter and one database.
 *
 * <p>A {@link org.aristonis.diwan.database.jdbc.spi.JdbcDialect} holds every rule that differs from
 * one database to the next, and a {@link org.aristonis.diwan.database.jdbc.spi.JdbcDialectProvider}
 * announces it for a product name. {@link org.aristonis.diwan.database.jdbc.spi.JdbcDialects} picks
 * the provider; a database module registers its provider with {@link java.util.ServiceLoader}.
 */
package org.aristonis.diwan.database.jdbc.spi;
