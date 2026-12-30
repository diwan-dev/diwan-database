// --- about start ---
// desc: Implements the driver contract over JDBC connections taken from a JdbcConnectionProvider.
// outline: JdbcDriver, open, info, exactDecimalDigits, knownDialect, translateFailure, describe
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.aristonis.diwan.database.driver.Driver;
import org.aristonis.diwan.database.exception.DriverException;
import org.aristonis.diwan.database.driver.DriverInfo;
import org.aristonis.diwan.database.driver.DriverSession;
import org.aristonis.diwan.database.jdbc.spi.GenericJdbcDialect;
import org.aristonis.diwan.database.jdbc.spi.JdbcDialect;
import org.aristonis.diwan.database.jdbc.spi.JdbcDialects;
import org.aristonis.diwan.database.jdbc.spi.JdbcLockWait;

/**
 * Implements {@link Driver} over JDBC connections from a {@link JdbcConnectionProvider}.
 *
 * <p>Each session works on one connection acquired when it opens and released when it closes.
 * The driver is safe to share between threads; it holds no state besides the provider and the
 * cached {@link DriverInfo} and the dialect.
 *
 * @implNote The dialect is the one given to the constructor, or else the one the registry picks for
 *     the product name at the first read of the database metadata. Failures before the database is
 *     known are translated by the generic dialect; after that, or with an explicit dialect, by the
 *     dialect. A database with no dialect of its own reports no
 *     capabilities.
 */
public final class JdbcDriver implements Driver {

    /** The source of connections. */
    private final JdbcConnectionProvider provider;
    /** The database description, read on first use. */
    private final AtomicReference<DriverInfo> info = new AtomicReference<>();
    private final AtomicReference<OptionalInt> exactDigits = new AtomicReference<>();
    /** The dialect: set at construction when explicit, else when the product name is first read. */
    private final AtomicReference<JdbcDialect> dialect = new AtomicReference<>();
    /** The registry that picks the dialect; asked only when a product name is first read. */
    private final Supplier<JdbcDialects> registry;

    /**
     * Creates a driver over a connection provider; the dialect is picked from the database product
     * name when the metadata is first read.
     *
     * @param provider the provider, never {@code null}
     * @throws NullPointerException if {@code provider} is {@code null}
     */
    public JdbcDriver(JdbcConnectionProvider provider) {
        this(provider, CoreDialects::registry);
    }

    /**
     * Creates a driver that picks its dialect from an explicit registry, so a test can run without the
     * dialects of core.
     *
     * @param provider the provider, never {@code null}
     * @param registry the registry, asked at the first read of the product name, never {@code null}
     * @throws NullPointerException if {@code provider} or {@code registry} is {@code null}
     */
    JdbcDriver(JdbcConnectionProvider provider, Supplier<JdbcDialects> registry) {
        this.provider = Objects.requireNonNull(provider, "provider");
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    /**
     * Creates a driver over a connection provider that uses a given dialect whatever the database
     * product name is.
     *
     * @param provider the provider, never {@code null}
     * @param dialect the dialect, never {@code null}
     * @throws NullPointerException if {@code provider} or {@code dialect} is {@code null}
     */
    public JdbcDriver(JdbcConnectionProvider provider, JdbcDialect dialect) {
        this(provider, CoreDialects::registry);
        this.dialect.set(Objects.requireNonNull(dialect, "dialect"));
    }

    /**
     * Opens a session on a connection acquired from the provider.
     *
     * @return a new session, never {@code null}
     * @throws DriverException if no connection can be acquired or prepared; its kinds hold
     *     {@code CONNECTION_UNAVAILABLE} when no connection could be handed out in time: usually the
     *     server or the pool is full, and a slow or unreachable server can look the same at first
     */
    @Override
    public DriverSession open() {
        Connection connection;
        try {
            connection = provider.acquire();
        } catch (SQLException e) {
            throw JdbcFailures.translateConnect(e, knownDialect());
        }
        return JdbcSession.open(provider, connection, info, dialect, registry);
    }

    /**
     * Describes the database, reading its metadata on the first call only.
     *
     * <p>A session opened before the first call seeds the description from its own connection,
     * so no extra connection is acquired here once a session has been opened.
     *
     * @implNote Concurrent first calls may each read the metadata; the first result stored wins.
     * @return the description, never {@code null}
     * @throws DriverException if the metadata cannot be read
     */
    @Override
    public DriverInfo info() {
        DriverInfo cached = info.get();
        if (cached != null) {
            return cached;
        }
        info.compareAndSet(null, readInfo());
        return info.get();
    }

    /**
     * Tells how many significant digits the database stores exactly in a decimal column.
     *
     * @implNote The answer is kept after the first call, as the description is.
     * @return the digits the detected database keeps exactly, or empty when there is no known limit
     * @throws DriverException if the metadata cannot be read
     */
    @Override
    public OptionalInt exactDecimalDigits() {
        OptionalInt cached = exactDigits.get();
        if (cached != null) {
            return cached;
        }
        info();
        Optional<JdbcLockWait> lockWait = dialect.get().lockWait();
        exactDigits.compareAndSet(null, lockWait.isPresent() ? lockWait.get().exactDecimalDigits() : OptionalInt.empty());
        return exactDigits.get();
    }

    private JdbcDialect knownDialect() {
        JdbcDialect known = dialect.get();
        return known == null ? GenericJdbcDialect.INSTANCE : known;
    }

    private DriverException translateFailure(SQLException failure) {
        return JdbcFailures.translate(failure, knownDialect());
    }

    private DriverInfo readInfo() {
        Connection connection;
        try {
            connection = provider.acquire();
        } catch (SQLException e) {
            throw JdbcFailures.translateConnect(e, knownDialect());
        }
        DriverException failure = null;
        DriverInfo result = null;
        try {
            result = describe(connection.getMetaData(), dialect, registry);
        } catch (SQLException e) {
            failure = translateFailure(e);
        } catch (RuntimeException e) {
            releaseAfterFailure(connection, e);
            throw e;
        }
        try {
            provider.release(connection);
        } catch (SQLException e) {
            DriverException releaseFailure = translateFailure(e);
            if (failure == null) {
                failure = releaseFailure;
            } else {
                failure.addSuppressed(releaseFailure);
            }
        }
        if (failure != null) {
            throw failure;
        }
        return result;
    }

    private void releaseAfterFailure(Connection connection, RuntimeException failure) {
        try {
            provider.release(connection);
        } catch (SQLException | RuntimeException releaseFailure) {
            failure.addSuppressed(releaseFailure);
        }
    }

    /**
     * Builds a description from connection metadata, picking the dialect from the product name when
     * none is set yet.
     *
     * @param metaData the metadata of an open connection
     * @param dialect the holder of the dialect; filled here when empty
     * @param registry the registry that picks the dialect
     * @return the description, never {@code null}
     * @throws SQLException if the metadata cannot be read
     * @throws org.aristonis.diwan.database.exception.DiwanDatabaseException with code
     *     {@code DIALECT_MODULE_MISSING} if the product is a supported database whose dialect is not
     *     on the class path
     */
    static DriverInfo describe(DatabaseMetaData metaData, AtomicReference<JdbcDialect> dialect,
            Supplier<JdbcDialects> registry) throws SQLException {
        String name = nonNull(metaData.getDatabaseProductName());
        String version = nonNull(metaData.getDatabaseProductVersion());
        // An explicit or already-found dialect skips the lookup, so it cannot fail fast.
        if (dialect.get() == null) {
            dialect.compareAndSet(null, registry.get().find(name));
        }
        JdbcDialect picked = dialect.get();
        return new DriverInfo(name, version, picked.capabilities(), picked.name());
    }

    private static String nonNull(String value) {
        return value == null ? "" : value;
    }
}
