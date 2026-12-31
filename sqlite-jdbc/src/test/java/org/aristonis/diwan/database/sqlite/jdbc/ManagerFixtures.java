// --- about start ---
// desc: Test helper that builds a SQLite manager and a users table for the manager tests.
// --- about end ---
package org.aristonis.diwan.database.sqlite.jdbc;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.aristonis.diwan.database.manager.ConnectionConfig;
import org.aristonis.diwan.database.manager.DatabaseConfig;
import org.aristonis.diwan.database.manager.DatabaseManager;
import org.aristonis.diwan.database.migrations.Migration;
import org.aristonis.diwan.database.schema.Schema;
import org.aristonis.diwan.database.seeding.SeedContext;
import org.aristonis.diwan.database.seeding.Seeder;

/** Shared builders for the manager tests of this module. */
final class ManagerFixtures {

    private static final List<String> OPTIONS = List.of(
            "driver", "url", "database", "username", "password", "prefix", "strict_transactions",
            "thread_bound_transactions", "timezone", "foreign_keys", "busy_timeout", "lock_wait",
            "transaction_mode");
    private static final List<String> READ_OPTIONS = List.of("url", "database", "username", "password");

    private ManagerFixtures() {
    }

    /** Returns a SQLite connection setting for a name and a database path or {@code :memory:}. */
    static ConnectionConfig sqlite(String name, String database) {
        return TestConfigs.connection(name, TestConfigs.map("driver", "sqlite", "database", database));
    }

    /** Returns a manager over the given connections, the first one being the default. */
    static DatabaseManager manager(ConnectionConfig first, ConnectionConfig... more) {
        Map<String, Map<String, String>> byName = new LinkedHashMap<>();
        byName.put(first.name(), optionsOf(first));
        for (ConnectionConfig other : more) {
            byName.put(other.name(), optionsOf(other));
        }
        DatabaseConfig config = TestConfigs.connections(first.name(), byName);
        return DatabaseManager.builder().config(config).connector(new SQLiteConnector()).build();
    }

    /** Returns the options a SQLite connection sets, with the ones of its read side under read. */
    private static Map<String, String> optionsOf(ConnectionConfig connection) {
        Map<String, String> options = new LinkedHashMap<>();
        for (String option : OPTIONS) {
            connection.option(option, String.class).ifPresent(value -> options.put(option, value));
        }
        connection.readConfig().ifPresent(read -> {
            for (String option : READ_OPTIONS) {
                if (!read.key(option).equals(connection.key(option))) {
                    options.put("read." + option, read.option(option, String.class).orElse(null));
                }
            }
        });
        return options;
    }

    /** Returns a migration that creates a {@code users} table with a name and an optional email. */
    static Migration createUsers() {
        return step("2026_01_create_users", schema -> schema.create("users", t -> {
            t.id();
            t.string("name");
        }), schema -> schema.drop("users"));
    }

    /** Returns a migration from a name and its two directions. */
    static Migration step(String name, Consumer<Schema> up, Consumer<Schema> down) {
        return new Migration() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public void up(Schema schema) {
                up.accept(schema);
            }

            @Override
            public void down(Schema schema) {
                down.accept(schema);
            }
        };
    }

    /** Returns a seeder that inserts one user per name. */
    static Seeder users(String... names) {
        return new Seeder() {
            @Override
            protected void run(SeedContext context) {
                for (String name : names) {
                    context.query().table("users").insert(Map.of("name", name));
                }
            }
        };
    }
}
