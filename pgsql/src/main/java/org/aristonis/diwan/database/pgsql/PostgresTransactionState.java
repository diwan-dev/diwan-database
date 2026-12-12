// --- about start ---
// desc: Reads the PostgreSQL driver's transaction state by reflection, so this module needs no
//   driver dependency.
// outline: isActive
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.EnumSet;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DriverException;
import org.aristonis.diwan.database.jdbc.JdbcFailures;

/**
 * Reads the PostgreSQL driver's transaction state by reflection, so this module needs no
 * compile-time dependency on the driver. The driver classes are looked up once per class loader and the result,
 * including a failed lookup, is remembered.
 */
final class PostgresTransactionState {

    private static final Logger LOGGER = Logger.getLogger(PostgresTransactionState.class.getName());
    private static final String BASE_CONNECTION = "org.postgresql.core.BaseConnection";
    private static final String STATE_METHOD = "getTransactionState";
    private static final String IDLE_STATE = "IDLE";
    private static final String UNREADABLE_MESSAGE = "Could not read the PostgreSQL transaction state";

    // Keyed weakly so a discarded class loader is not kept alive by this cache.
    private static final Map<ClassLoader, Lookup> LOOKUPS = new WeakHashMap<>();

    // A plain class, not a record: main code stays within the Android API level the library supports.
    private static final class Lookup {
        private final Class<?> type;
        private final Method method;

        Lookup(Class<?> type, Method method) {
            this.type = type;
            this.method = method;
        }
    }

    private PostgresTransactionState() {
    }

    /**
     * Tells whether a transaction is open on a PostgreSQL connection.
     *
     * @param connection the connection of a session already known to run on PostgreSQL
     * @return {@code true} when the driver reports a state other than idle; {@code false} when the
     *         driver classes are absent or the connection is not a driver connection
     * @throws DriverException when the driver's state cannot be read, with the kinds the database error maps to
     *     when it is an SQL error, and with no kind when the reflective call fails
     */
    static boolean isActive(Connection connection) {
        try {
            Connection target = connection.isWrapperFor(Connection.class)
                    ? connection.unwrap(Connection.class) : connection;
            Lookup found = lookupFor(loaderOf(target));
            if (found.type == null || !target.isWrapperFor(found.type)) {
                return false;
            }
            Object state = found.method.invoke(target.unwrap(found.type));
            return state instanceof Enum<?> && !IDLE_STATE.equals(((Enum<?>) state).name());
        } catch (SQLException e) {
            throw JdbcFailures.translate(e, PostgresDialect.INSTANCE);
        } catch (InvocationTargetException | IllegalAccessException e) {
            throw new DriverException(UNREADABLE_MESSAGE, EnumSet.noneOf(DriverFailureKind.class), e);
        }
    }

    private static ClassLoader loaderOf(Connection target) {
        ClassLoader loader = target.getClass().getClassLoader();
        if (loader == null) {
            loader = Thread.currentThread().getContextClassLoader();
        }
        return loader != null ? loader : ClassLoader.getSystemClassLoader();
    }

    private static Lookup lookupFor(ClassLoader loader) {
        synchronized (LOOKUPS) {
            Lookup found = LOOKUPS.get(loader);
            if (found == null) {
                found = find(loader);
                LOOKUPS.put(loader, found);
            }
            return found;
        }
    }

    private static Lookup find(ClassLoader loader) {
        try {
            Class<?> type = Class.forName(BASE_CONNECTION, false, loader);
            return new Lookup(type, type.getMethod(STATE_METHOD));
        } catch (ClassNotFoundException | NoSuchMethodException | LinkageError e) {
            LOGGER.log(Level.WARNING,
                    "The PostgreSQL driver's transaction state is not readable, so a transaction left open"
                            + " by a session is not detected", e);
            return new Lookup(null, null);
        }
    }
}
