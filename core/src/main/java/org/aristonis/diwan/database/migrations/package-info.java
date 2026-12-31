// --- about start ---
// desc: Holds the schema changes written as classes and the table that records which ones ran.
// --- about end ---
/**
 * Migrations: schema changes written as classes, and the table that records which ones ran.
 *
 * <p>An application lists its {@link org.aristonis.diwan.database.migrations.Migration}
 * instances explicitly; nothing is found by scanning the classpath, which keeps the code working on
 * Android and with code shrinkers. A
 * {@link org.aristonis.diwan.database.migrations.MigrationRepository} keeps the names of the
 * migrations that ran and the batch each ran in.
 *
 * <p>Nothing in the other core packages depends on this package or its event and internal
 * sub-packages, so they can move to their own module later.
 */
package org.aristonis.diwan.database.migrations;
