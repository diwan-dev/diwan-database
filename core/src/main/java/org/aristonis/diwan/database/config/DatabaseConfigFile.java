// --- about start ---
// desc: The config definition of diwan-database: every key and default under the key database.
// outline: DatabaseConfigFile, key, values
// --- about end ---
package org.aristonis.diwan.database.config;

import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.contracts.config.ConfigFile;
import org.aristonis.diwan.contracts.config.ConfigSource;

/**
 * The config definition of diwan-database: every key the package reads, with its default, under
 * the top key {@code database}.
 *
 * <p>It holds {@code default}, the name of the connection used when none is named, and
 * {@code connections} with three entries: {@code sqlite}, {@code pgsql} and {@code android}.
 *
 * <p>It reads these environment names: {@code DB_CONNECTION}, {@code DB_URL}, {@code DB_HOST},
 * {@code DB_PORT}, {@code DB_DATABASE}, {@code DB_USERNAME}, {@code DB_PASSWORD},
 * {@code DB_FOREIGN_KEYS}, {@code DB_LOCK_WAIT}, {@code DB_SSLMODE} and {@code DB_TIMEZONE}.
 * Every value of a connection is text or {@code null}, taken as written and not checked here, so
 * a bad value of one connection cannot fail the others.
 *
 * <p>A key that is missing or {@code null} means not set.
 *
 * <p>An application changes a key or a default by copying this class into its own config
 * package. A copy that leaves out {@code foreign_keys} runs SQLite with foreign keys off.
 *
 * <p>Thread safety: the class holds no state, so any number of threads can use one instance.
 */
public class DatabaseConfigFile implements ConfigFile {

    /** Creates the config file. */
    public DatabaseConfigFile() {
    }

    /**
     * Returns the top key of this file.
     *
     * @return the key {@code database}
     */
    @Override
    public String key() {
        return "database";
    }

    /**
     * Returns the values of this file, with the environment names read as text.
     *
     * @param env the source the environment names are read from
     * @return a new mutable map that holds {@code default} and {@code connections}, in a fixed
     *     order, with {@code null} for a key that is not set
     * @throws NullPointerException if {@code env} is {@code null}
     */
    @Override
    public Map<String, Object> values(ConfigSource env) {
        Map<String, Object> sqliteRead = new LinkedHashMap<>();
        sqliteRead.put("url", null);
        sqliteRead.put("database", null);

        Map<String, Object> sqlite = new LinkedHashMap<>();
        sqlite.put("driver", "sqlite");
        sqlite.put("url", env.getString("DB_URL").orElse(null));
        sqlite.put("database", env.getString("DB_DATABASE").orElse(null));
        sqlite.put("prefix", "");
        sqlite.put("foreign_keys", env.getString("DB_FOREIGN_KEYS").orElse("true"));
        sqlite.put("lock_wait", env.getString("DB_LOCK_WAIT").orElse(null));
        sqlite.put("busy_timeout", null);
        sqlite.put("transaction_mode", null);
        sqlite.put("timezone", env.getString("DB_TIMEZONE").orElse(null));
        sqlite.put("strict_transactions", "true");
        sqlite.put("thread_bound_transactions", "true");
        sqlite.put("read", sqliteRead);

        Map<String, Object> pgsqlRead = new LinkedHashMap<>();
        pgsqlRead.put("url", null);
        pgsqlRead.put("host", null);
        pgsqlRead.put("port", null);
        pgsqlRead.put("database", null);
        pgsqlRead.put("username", null);
        pgsqlRead.put("password", null);

        Map<String, Object> pgsql = new LinkedHashMap<>();
        pgsql.put("driver", "pgsql");
        pgsql.put("url", env.getString("DB_URL").orElse(null));
        pgsql.put("host", env.getString("DB_HOST").orElse("127.0.0.1"));
        pgsql.put("port", env.getString("DB_PORT").orElse("5432"));
        pgsql.put("database", env.getString("DB_DATABASE").orElse(null));
        pgsql.put("username", env.getString("DB_USERNAME").orElse(null));
        pgsql.put("password", env.getString("DB_PASSWORD").orElse(null));
        pgsql.put("prefix", "");
        pgsql.put("lock_wait", env.getString("DB_LOCK_WAIT").orElse(null));
        pgsql.put("sslmode", env.getString("DB_SSLMODE").orElse(null));
        pgsql.put("search_path", null);
        pgsql.put("schema", null);
        pgsql.put("migration_lock", "diwan-migrations");
        pgsql.put("timezone", env.getString("DB_TIMEZONE").orElse(null));
        pgsql.put("strict_transactions", "true");
        pgsql.put("thread_bound_transactions", "true");
        pgsql.put("read", pgsqlRead);

        Map<String, Object> android = new LinkedHashMap<>();
        android.put("driver", "android");
        android.put("prefix", "");
        android.put("lock_wait", env.getString("DB_LOCK_WAIT").orElse(null));
        android.put("transaction_mode", null);
        android.put("timezone", env.getString("DB_TIMEZONE").orElse(null));
        android.put("strict_transactions", "true");
        android.put("thread_bound_transactions", "true");

        Map<String, Object> connections = new LinkedHashMap<>();
        connections.put("sqlite", sqlite);
        connections.put("pgsql", pgsql);
        connections.put("android", android);

        Map<String, Object> values = new LinkedHashMap<>();
        values.put("default", env.getString("DB_CONNECTION").orElse("sqlite"));
        values.put("connections", connections);
        return values;
    }
}
