// --- about start ---
// desc: Runs a seeder against a manager's connection.
// outline: run
// --- about end ---
package org.aristonis.diwan.database.seeding;

import java.util.Objects;
import java.util.function.Supplier;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.manager.DatabaseManager;

/**
 * Runs a seeder against a {@link DatabaseManager}.
 *
 * <p>Seeders are created by suppliers such as {@code UserSeeder::new}. Nothing in the manager
 * depends on this class, so the seeding package can leave the core module later.
 */
public final class Seeding {

    private Seeding() {
    }

    /**
     * Runs a seeder with the default connection, outside a transaction.
     *
     * @param manager the manager that supplies the connection, never {@code null}
     * @param root creates the first seeder, never {@code null}
     * @throws NullPointerException if an argument is {@code null}
     * @throws DiwanDatabaseException with code {@code MANAGER_CLOSED} if the manager is closed, or
     *     {@code SEEDER_CYCLE} if a seeder cycle is found
     */
    public static void run(DatabaseManager manager, Supplier<? extends Seeder> root) {
        run(manager, root, SeedOptions.defaults());
    }

    /**
     * Runs a seeder.
     *
     * @param manager the manager that supplies the connection, never {@code null}
     * @param root creates the first seeder, never {@code null}
     * @param options which connection, whether to use a transaction, and the listener, never
     *     {@code null}
     * @throws NullPointerException if an argument is {@code null}
     * @throws DiwanDatabaseException with code {@code UNKNOWN_CONNECTION} if the connection named in the options
     *     is unknown
     * @throws DiwanDatabaseException with code {@code MANAGER_CLOSED} if the manager is closed, or
     *     {@code SEEDER_CYCLE} if a seeder cycle is found
     * @throws RuntimeException any failure of a seeder, rethrown after the transaction rolled back
     */
    public static void run(DatabaseManager manager, Supplier<? extends Seeder> root, SeedOptions options) {
        Objects.requireNonNull(manager, "manager");
        Objects.requireNonNull(root, "root");
        Objects.requireNonNull(options, "options");
        String name = options.connection().orElseGet(manager::getDefaultConnection);
        Connection connection = manager.connection(name);
        SeedRunner.run(manager, connection, other -> manager.queryOn(name, other),
                other -> manager.schemaOn(name, other), root, options);
    }
}
