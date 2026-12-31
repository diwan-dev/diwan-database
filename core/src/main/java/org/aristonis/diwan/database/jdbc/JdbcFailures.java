// --- about start ---
// desc: Translates JDBC failures into driver exceptions without exposing database text.
// outline: translate, translateConnect, translateWith
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import java.util.Collections;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.driver.ConstraintDetails;
import org.aristonis.diwan.database.driver.DataReason;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.driver.DriverFailureMessages;
import org.aristonis.diwan.database.exception.DiwanError;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.exception.DriverException;
import org.aristonis.diwan.database.jdbc.spi.GenericJdbcDialect;
import org.aristonis.diwan.database.jdbc.spi.JdbcDialect;
import org.aristonis.diwan.database.jdbc.spi.JdbcDialects;
import org.aristonis.diwan.database.jdbc.spi.JdbcFailureTranslator;

/**
 * Translates JDBC failures into {@link DriverException}s without exposing database text.
 *
 * <p>The standard SQL states are read here for every database; the rules of one database come from
 * its dialect's {@link JdbcFailureTranslator}.
 *
 * <p>Public only so the driver modules of this library share one translation; not for application
 * code.
 */
@Internal
public final class JdbcFailures {

    private static final String UNIQUE_STATE = "23505";
    private static final String SERIALIZATION_STATE = "40001";
    private static final String FOREIGN_KEY_STATE = "23503";
    // PostgreSQL raises restrict_violation, not 23503, for a key declared ON DELETE/UPDATE RESTRICT.
    private static final String RESTRICT_STATE = "23001";
    private static final String CHECK_STATE = "23514";
    private static final String NOT_NULL_STATE = "23502";
    private static final String CANCELLED_STATE = "57014";
    private static final String TOO_MANY_CONNECTIONS_STATE = "53300";

    /** Bounds the walk over a very long cause chain. */
    private static final int MAX_CHAIN = 32;

    private JdbcFailures() {
    }

    /**
     * Translates a JDBC failure with the rules of the dialect that serves a product name.
     *
     * <p>A {@code null} name gets the generic rules without touching the registry, so a failure
     * before the product is known never depends on provider discovery. If the registry cannot be
     * built, the generic rules apply and the registry failure is attached as suppressed.
     *
     * @param failure the failure, never {@code null}; kept as the cause
     * @param productName the database product name, or {@code null} if unknown
     * @return the driver failure, never {@code null}
     */
    @Internal
    public static DriverException translate(SQLException failure, String productName) {
        return translate(failure, productName, CoreDialects::registry);
    }

    /**
     * Translates a JDBC failure, taking the registry from a supplier so a test can make it fail.
     *
     * @param failure the failure, never {@code null}; kept as the cause
     * @param productName the database product name, or {@code null} if unknown
     * @param registry the source of the registry; never asked when {@code productName} is {@code null}
     * @return the driver failure, never {@code null}
     */
    static DriverException translate(SQLException failure, String productName, Supplier<JdbcDialects> registry) {
        if (productName == null) {
            return translateWith(failure, GenericJdbcDialect.INSTANCE.failures());
        }
        JdbcFailureTranslator rules;
        DiwanDatabaseException registryFailure = null;
        try {
            rules = registry.get().findLenient(productName).failures();
        } catch (DiwanDatabaseException e) {
            registryFailure = e;
            rules = GenericJdbcDialect.INSTANCE.failures();
        }
        DriverException translated = translateWith(failure, rules);
        if (registryFailure != null) {
            translated.addSuppressed(registryFailure);
        }
        return translated;
    }

    /**
     * Translates a JDBC failure with the rules of a dialect in hand.
     *
     * <p>For a dialect module that knows its own dialect, so no registry lookup runs.
     *
     * @param failure the failure, never {@code null}; kept as the cause
     * @param dialect the dialect of the database, never {@code null}
     * @return the driver failure, never {@code null}
     * @throws NullPointerException if {@code dialect} is {@code null}
     */
    @Internal
    public static DriverException translate(SQLException failure, JdbcDialect dialect) {
        Objects.requireNonNull(dialect, "dialect");
        return translateWith(failure, dialect.failures());
    }

    /**
     * Translates the failure of an attempt to get a connection.
     *
     * <p>Same as {@link #translate(SQLException, JdbcDialect)}, and adds the kind
     * {@link DriverFailureKind#CONNECTION_UNAVAILABLE} when no connection could be handed out in
     * time: usually the server or the pool is full, and a slow or unreachable server can look the
     * same at first. Only for a failed {@code getConnection}: no other failure means that.
     *
     * @param failure the failure, never {@code null}; kept as the cause
     * @param dialect the dialect of the database, or the generic one while it is unknown
     * @return the driver failure, never {@code null}
     * @throws NullPointerException if {@code dialect} is {@code null}
     */
    @Internal
    public static DriverException translateConnect(SQLException failure, JdbcDialect dialect) {
        Objects.requireNonNull(dialect, "dialect");
        return build(failure, dialect.failures(), true);
    }

    /**
     * Translates a JDBC failure with the rules of one dialect.
     *
     * @param failure the failure, never {@code null}; kept as the cause
     * @param dialect the translator of the database, never {@code null}
     * @return the driver failure, never {@code null}
     */
    static DriverException translateWith(SQLException failure, JdbcFailureTranslator dialect) {
        return build(failure, dialect, false);
    }

    private static DriverException build(SQLException failure, JdbcFailureTranslator dialect,
            boolean isConnectAttempt) {
        String state = null;
        int vendorCode = 0;
        String databaseMessage = null;
        boolean isConnectionFailure = false;
        boolean hasServerError = false;
        DataReason dataReason = null;
        SQLException first = null;
        Set<DriverFailureKind> kinds = EnumSet.noneOf(DriverFailureKind.class);
        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Throwable t = failure; t != null && visited.size() < MAX_CHAIN && visited.add(t); t = next(t)) {
            if (!(t instanceof SQLException)) {
                continue;
            }
            SQLException sql = (SQLException) t;
            if (first == null) {
                first = sql;
            }
            hasServerError |= dialect.isServerAnswer(sql);
            String s = sql.getSQLState();
            int code = sql.getErrorCode();
            if (state == null && s != null) {
                state = s;
            }
            if (vendorCode == 0 && code != 0) {
                vendorCode = code;
            }
            if (databaseMessage == null && sql.getMessage() != null) {
                databaseMessage = sql.getMessage();
            }
            if (dialect.isConnectionLost(s)) {
                isConnectionFailure = true;
            }
            addStandardKinds(kinds, s);
            dialect.addKinds(sql, kinds);
            if (dataReason == null) {
                dataReason = dialect.dataReason(sql).orElse(null);
            }
        }
        if (isConnectionFailure) {
            kinds.remove(DriverFailureKind.CONCURRENCY);
            kinds.remove(DriverFailureKind.LOCK_WAIT_TIMEOUT);
            kinds.add(DriverFailureKind.CONNECTION_LOST);
        } else if (isConnectAttempt && isNotHandedOut(failure, state)) {
            // Added here because the message and the error below are built from the kinds.
            kinds.add(DriverFailureKind.CONNECTION_UNAVAILABLE);
        }
        ConstraintDetails details = details(dialect, kinds, first);
        DiwanError error = DiwanError.of(kinds, details.key().orElse(null), details.table().orElse(null),
                details.columns());
        String codeName = dialect.codeName(vendorCode).orElse(null);
        DriverException translated = new DriverException(
                DriverFailureMessages.message(kinds, state, vendorCode, codeName, error),
                state, vendorCode, databaseMessage, failure, kinds, error.key().orElse(null),
                error.table().orElse(null), error.columns(), hasServerError);
        DriverException withReason = dataReason == null ? translated : translated.withDataReason(dataReason);
        String hint = dialect.hint(state).orElse(null);
        return hint == null ? withReason : withReason.withHint(hint);
    }

    // A pool attaches the failure of its own last attempt to a timeout, so one with a cause may be a
    // bad path or login and stays as it is. A bare timeout says only that none could be handed out in
    // time: usually the pool is full, but a first attempt still running looks the same.
    private static boolean isNotHandedOut(SQLException failure, String state) {
        if (TOO_MANY_CONNECTIONS_STATE.equals(state)) {
            return true;
        }
        return failure instanceof SQLTransientConnectionException && state == null
                && failure.getCause() == null && failure.getNextException() == null;
    }

    private static void addStandardKinds(Set<DriverFailureKind> kinds, String state) {
        if (FOREIGN_KEY_STATE.equals(state) || RESTRICT_STATE.equals(state)) {
            kinds.add(DriverFailureKind.FOREIGN_KEY_VIOLATION);
        }
        if (CANCELLED_STATE.equals(state)) {
            kinds.add(DriverFailureKind.CANCELLED);
        }
        if (CHECK_STATE.equals(state)) {
            kinds.add(DriverFailureKind.CHECK_VIOLATION);
        }
        if (NOT_NULL_STATE.equals(state)) {
            kinds.add(DriverFailureKind.NOT_NULL_VIOLATION);
        }
        if (UNIQUE_STATE.equals(state)) {
            kinds.add(DriverFailureKind.UNIQUE_VIOLATION);
        }
        if (SERIALIZATION_STATE.equals(state)) {
            kinds.add(DriverFailureKind.CONCURRENCY);
        }
    }

    /** Reads the constraint name and columns from the first SQL exception, for constraint failures only. */
    private static ConstraintDetails details(JdbcFailureTranslator dialect, Set<DriverFailureKind> kinds,
            SQLException first) {
        boolean isConstraint = kinds.contains(DriverFailureKind.UNIQUE_VIOLATION)
                || kinds.contains(DriverFailureKind.FOREIGN_KEY_VIOLATION)
                || kinds.contains(DriverFailureKind.CHECK_VIOLATION)
                || kinds.contains(DriverFailureKind.NOT_NULL_VIOLATION);
        if (first == null || !isConstraint) {
            return ConstraintDetails.of(null, null, null);
        }
        return dialect.constraint(first, kinds);
    }

    private static Throwable next(Throwable t) {
        if (t instanceof SQLException) {
            SQLException nextException = ((SQLException) t).getNextException();
            if (nextException != null) {
                return nextException;
            }
        }
        return t.getCause();
    }
}
