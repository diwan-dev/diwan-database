// --- about start ---
// desc: Connects Diwan to Android's SQLite through a helper the application supplies, as driver
//   android.
// outline: DRIVER, of, driver, connect, lock, query, schema
// --- about end ---
package org.aristonis.diwan.database.android;

import android.database.sqlite.SQLiteOpenHelper;
import java.io.File;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.Supplier;
import javax.sql.DataSource;
import org.aristonis.diwan.contracts.config.DiwanContractsConfigException;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.ConnectionBuilder;
import org.aristonis.diwan.database.exception.DatabaseConfigException;
import org.aristonis.diwan.database.exception.internal.ConnectionErrors;
import org.aristonis.diwan.database.manager.ConnectionConfig;
import org.aristonis.diwan.database.manager.Connector;
import org.aristonis.diwan.database.manager.MigrationLock;
import org.aristonis.diwan.database.query.QueryFactory;
import org.aristonis.diwan.database.schema.Schema;
import org.aristonis.diwan.database.sqlite.FileMigrationLock;
import org.aristonis.diwan.database.sqlite.SqliteTransactionMode;

/**
 * The {@link Connector} for Android's SQLite, driver name {@code android}.
 *
 * <p>An Android database needs a {@code Context}, which no configuration file can hold, so the
 * connector is built in code from a supplier of the application's {@link SQLiteOpenHelper}. The
 * supplier runs when the connection is first built, not before, because opening the database runs
 * the helper's {@code onCreate} or {@code onUpgrade}; build the first connection off the main
 * thread. The {@code url}, {@code host} and {@code database} settings are ignored, and so is a
 * supplied {@link DataSource}; the helper decides where the database lives.
 *
 * <p>The {@code transaction_mode} option chooses how a transaction begins. Unset or {@code exclusive}
 * (any ASCII letter case) uses {@code beginTransaction()}; {@code immediate} uses
 * {@code beginTransactionNonExclusive()}, which takes the write lock at the start. {@code deferred} is
 * refused, because Android cannot begin a deferred transaction; any other value is a configuration
 * error. In write-ahead-logging mode immediate and exclusive behave alike, since readers do not
 * block the writer.
 *
 * <p>The {@code timezone} option, an IANA name or an offset such as {@code +03:00}, is the zone models
 * read and write wall time in.
 *
 * <p>The {@code lock_wait} option, a whole number of milliseconds from 1 to 2147483647, sets
 * {@code PRAGMA busy_timeout} once the database opens, so every statement waits that long for a
 * lock before it fails. When it is not set, no pragma is run and the database keeps its own wait.
 *
 * <p>The table prefix and the two transaction flags are passed to the connection only when they
 * are set; otherwise {@link ConnectionBuilder} keeps its own.
 *
 * <p>A migrator run is serialised by a {@link FileMigrationLock} on a file beside the database, named
 * from the helper's database file with {@code .migrate.lock} added; the lock waits as long as
 * {@code lock_wait}, or the default wait of {@link FileMigrationLock} when it is not set. A helper
 * with no database name is in memory and has no lock. The lock opens the database when a run
 * starts, so run migrations off the main thread. Opening runs the helper's own {@code onCreate} or
 * {@code onUpgrade} before the lock is held, so keep schema changes in migrations, not in the
 * helper.
 *
 * <p>Queries and schema use the SQLite grammars, which {@link #of(Supplier, Function, Function)}
 * takes explicitly: {@code AndroidConnector.of(() -> helper, SQLiteQuery::of, SQLiteSchema::of)}.
 *
 * <p>Instances are safe to share across threads and across connection names.
 */
public final class AndroidConnector implements Connector {

    /** The driver name this connector answers to. */
    public static final String DRIVER = "android";

    private final Supplier<? extends SQLiteOpenHelper> helper;
    private final Function<Connection, QueryFactory> queryFactory;
    private final Function<Connection, Schema> schemaFactory;

    private AndroidConnector(Supplier<? extends SQLiteOpenHelper> helper,
            Function<Connection, QueryFactory> queryFactory, Function<Connection, Schema> schemaFactory) {
        this.helper = Objects.requireNonNull(helper, "helper");
        this.queryFactory = Objects.requireNonNull(queryFactory, "queryFactory");
        this.schemaFactory = Objects.requireNonNull(schemaFactory, "schemaFactory");
    }

    /**
     * Creates a connector with explicit query and schema factories, for example
     * {@code AndroidConnector.of(() -> helper, SQLiteQuery::of, SQLiteSchema::of)}.
     *
     * @param helper the supplier of the application's helper, never {@code null}; called once per
     *     connection built, off the main thread
     * @param queryFactory builds the query factory of a connection, for example
     *     {@code SQLiteQuery::of}, never {@code null}
     * @param schemaFactory builds the schema of a connection, for example {@code SQLiteSchema::of},
     *     never {@code null}
     * @return the connector, never {@code null}
     * @throws NullPointerException if an argument is {@code null}
     */
    public static AndroidConnector of(Supplier<? extends SQLiteOpenHelper> helper,
            Function<Connection, QueryFactory> queryFactory, Function<Connection, Schema> schemaFactory) {
        return new AndroidConnector(helper, queryFactory, schemaFactory);
    }

    @Override
    public String driver() {
        return DRIVER;
    }

    /**
     * {@inheritDoc}
     *
     * @throws DatabaseConfigException if the configuration has a read side, which Android does not
     *     support, if {@code transaction_mode} is {@code deferred}, if {@code lock_wait} is
     *     outside 1 to 2147483647 milliseconds, or if {@code timezone} names no zone
     * @throws DiwanContractsConfigException if {@code transaction_mode} is not {@code deferred},
     *     {@code immediate} or {@code exclusive}, if {@code lock_wait} is not a whole number, or
     *     if {@code timezone}, {@code prefix} or a transaction flag has the wrong form
     * @throws NullPointerException if the helper supplier returns {@code null}
     */
    @Override
    public Connection connect(ConnectionConfig config, DataSource dataSource) {
        if (config.readConfig().isPresent()) {
            throw ConnectionErrors.invalidConfig(config.name(), config.key("read"),
                    "is not supported: Android has no read side");
        }
        boolean isNonExclusive = isNonExclusive(config);
        OptionalLong busyTimeout = config.lockWaitMillis();
        // Every setting is read before the helper opens the database.
        ConnectionBuilder builder = Connection.builder().name(config.name());
        config.prefix().ifPresent(builder::tablePrefix);
        config.strictTransactions().ifPresent(builder::strictTransactions);
        config.threadBoundTransactions().ifPresent(builder::threadBoundTransactions);
        config.timeZone().ifPresent(builder::timeZone);
        SQLiteOpenHelper opened =
                Objects.requireNonNull(helper.get(), "helper supplier returned null");
        return builder.driver(AndroidSqliteDriver.of(opened, isNonExclusive, busyTimeout)).build();
    }

    /**
     * {@inheritDoc}
     *
     * <p>The helper's database file is not opened here; the lock opens it when it is acquired.
     *
     * @throws NullPointerException if the helper supplier returns {@code null}
     * @throws DatabaseConfigException if {@code lock_wait} is outside 1 to 2147483647 milliseconds
     * @throws DiwanContractsConfigException if {@code lock_wait} is not a whole number
     */
    @Override
    public Optional<MigrationLock> lock(ConnectionConfig config, DataSource dataSource) {
        OptionalLong waitMillis = config.lockWaitMillis();
        SQLiteOpenHelper opened = Objects.requireNonNull(helper.get(), "helper supplier returned null");
        if (opened.getDatabaseName() == null) {
            return Optional.empty();
        }
        Supplier<File> database = () -> new File(opened.getReadableDatabase().getPath());
        if (waitMillis.isPresent()) {
            long wait = waitMillis.getAsLong();
            return Optional.of(new FileMigrationLock(database, wait, TimeUnit.MILLISECONDS));
        }
        return Optional.of(new FileMigrationLock(database));
    }

    private static boolean isNonExclusive(ConnectionConfig config) {
        Optional<SqliteTransactionMode> mode =
                config.option(SqliteTransactionMode.KEY, SqliteTransactionMode.class);
        if (!mode.isPresent()) {
            return false;
        }
        switch (mode.get()) {
            case EXCLUSIVE:
                return false;
            case IMMEDIATE:
                return true;
            default:
                throw ConnectionErrors.invalidConfig(config.name(),
                        config.key(SqliteTransactionMode.KEY), "must be immediate or exclusive: "
                        + "Android cannot begin a deferred transaction");
        }
    }

    @Override
    public QueryFactory query(Connection connection) {
        return queryFactory.apply(connection);
    }

    @Override
    public Schema schema(Connection connection) {
        return schemaFactory.apply(connection);
    }
}
