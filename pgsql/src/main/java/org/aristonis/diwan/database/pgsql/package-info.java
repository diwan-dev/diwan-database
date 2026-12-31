// --- about start ---
// desc: Documents the PostgreSQL support package: its grammars, processor,
//   advisory-lock migration lock and JDBC dialect.
// --- about end ---
/**
 * PostgreSQL support: the schema grammar that turns a blueprint into PostgreSQL SQL, the query
 * grammar and processor, a migration lock built on advisory locks, and the JDBC dialect.
 *
 * <p>Use {@link org.aristonis.diwan.database.pgsql.PostgresSchema#of} to get a schema builder
 * and {@link org.aristonis.diwan.database.pgsql.PostgresQuery#of} to get a query factory for a
 * connection to PostgreSQL. The application brings the PostgreSQL JDBC driver.
 */
package org.aristonis.diwan.database.pgsql;
