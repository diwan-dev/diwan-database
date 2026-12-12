// --- about start ---
// desc: Describes the SQLite package: its schema grammar, query grammar, processor and engine
//   rules.
// --- about end ---
/**
 * SQLite support: the schema grammar that turns a blueprint into SQLite SQL, and the query grammar
 * and processor that run the query builder on SQLite. The JVM connector lives in
 * diwan-database-sqlite-jdbc.
 *
 * <p>Use {@link org.aristonis.diwan.database.sqlite.SQLiteSchema#of} to get a schema builder and
 * {@link org.aristonis.diwan.database.sqlite.SQLiteQuery#of} to get a query factory for a
 * connection to SQLite.
 */
package org.aristonis.diwan.database.sqlite;
