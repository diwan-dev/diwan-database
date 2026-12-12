// --- about start ---
// desc: Reads the constraint name, table and column of a PostgreSQL failure from the driver's
//   structured server error, by reflection.
// outline: read, hasServerError
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;
import org.aristonis.diwan.database.driver.ConstraintDetails;

/**
 * Reads the schema names a PostgreSQL failure carries, through the structured server error of the
 * PostgreSQL driver. The driver class is never named: each method is looked up on the class of the
 * object in hand, so this module needs no dependency on the driver and a driver loaded by another
 * class loader works. The free-text DETAIL is never parsed.
 */
final class PostgresConstraints {

    private static final String SERVER_ERROR_METHOD = "getServerErrorMessage";

    private PostgresConstraints() {
    }

    /**
     * Reads the constraint details of a failure.
     *
     * @param failure the SQL exception from the PostgreSQL driver, may be {@code null}
     * @param isUnique {@code true} for a unique violation, which reports the key and table only
     * @return the details; empty when the failure has no server error or reflection fails, never
     *     {@code null}, never throws
     */
    static ConstraintDetails read(Throwable failure, boolean isUnique) {
        try {
            Object server = failure == null ? null : call(failure, SERVER_ERROR_METHOD);
            if (server == null) {
                return ConstraintDetails.of(null, null, null);
            }
            String key = text(call(server, "getConstraint"));
            String table = text(call(server, "getTable"));
            List<String> columns = isUnique
                    ? Collections.<String>emptyList()
                    : Collections.singletonList(text(call(server, "getColumn")));
            return ConstraintDetails.of(key, table, columns);
        } catch (RuntimeException | LinkageError e) {
            return ConstraintDetails.of(null, null, null);
        }
    }

    /**
     * Tells whether a failure carries the server's own error message, which only an error the
     * server sent does; a failure the driver raised on the client side has none.
     *
     * @param failure the SQL exception from the PostgreSQL driver, may be {@code null}
     * @return {@code true} when the failure has a server error message; {@code false} when it has
     *     none, when {@code failure} is {@code null} or when reflection fails
     */
    static boolean hasServerError(Throwable failure) {
        return failure != null && call(failure, SERVER_ERROR_METHOD) != null;
    }

    private static Object call(Object target, String method) {
        try {
            Method m = target.getClass().getMethod(method);
            return m.invoke(target);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    // A value that is not text is dropped; the name check itself is done by ConstraintDetails.of.
    private static String text(Object value) {
        return value instanceof String ? (String) value : null;
    }
}
