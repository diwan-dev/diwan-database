// --- about start ---
// desc: Runs seeders, the classes that fill a database with starting data.
// --- about end ---
/**
 * Runs seeders: classes that fill a database with starting data.
 *
 * <p>This package holds {@link org.aristonis.diwan.database.seeding.Seeder}, the
 * {@link org.aristonis.diwan.database.seeding.SeedContext} each one receives, the
 * {@link org.aristonis.diwan.database.seeding.SeederListener} that observes a run, the
 * {@link org.aristonis.diwan.database.seeding.SeedOptions} of one run, and
 * {@link org.aristonis.diwan.database.seeding.Seeding} that runs one. Nothing in the other
 * core packages depends on this package, so it can move to its own module later. Seeders are
 * created by suppliers such as {@code UserSeeder::new}; nothing is found by reflection.
 *
 * <p>This package does not hold a console command, progress output or model-event handling.
 */
package org.aristonis.diwan.database.seeding;
