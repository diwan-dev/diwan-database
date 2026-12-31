// --- about start ---
// desc: Builds the copy of a failed statement's exception that gives no bound value away.
// outline: redact
// --- about end ---
package org.aristonis.diwan.database.internal;

import java.sql.SQLException;
import java.util.Collections;
import java.util.List;
import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.exception.DriverException;
import org.aristonis.diwan.database.exception.ForeignKeyViolationException;
import org.aristonis.diwan.database.exception.QueryException;
import org.aristonis.diwan.database.exception.UniqueConstraintViolationException;

/**
 * Builds the copy of a failed statement's exception that gives no bound value away.
 *
 * <p>This differs from the {@code sanitizeDriverCause} option, which only replaces raw driver exceptions: a
 * value can sit in the text of any exception, so here everything below the driver failure and
 * everything suppressed is replaced. The walk has the same bounds.
 */
@Internal
public final class FailureRedaction {

    private FailureRedaction() {
    }

    /**
     * Returns a masked copy of the failure, which is left unchanged.
     *
     * @param failure the failure, never {@code null}
     * @return the copy, of the same type, never {@code null}
     */
    public static QueryException redact(QueryException failure) {
        DriverCauseSanitizer.Walk walk = new DriverCauseSanitizer.Walk();
        walk.admit(failure);
        DriverException driver = (DriverException) failure.getCause();
        walk.admit(driver);
        DriverException safeDriver =
                driver.withoutDatabaseMessage().withCause(copyOf(driver.getCause(), walk));
        safeDriver.setStackTrace(driver.getStackTrace());
        copySuppressed(driver, safeDriver, walk);
        QueryException copy = sameType(failure, safeDriver);
        copy.setStackTrace(failure.getStackTrace());
        copySuppressed(failure, copy, walk);
        return copy;
    }

    private static QueryException sameType(QueryException failure, DriverException cause) {
        String name = failure.getConnectionName();
        String sql = failure.getSql();
        List<String> masked = Collections.nCopies(failure.getBindings().size(), "?");
        if (failure instanceof ForeignKeyViolationException) {
            return new ForeignKeyViolationException(name, sql, masked, cause, false);
        }
        if (failure instanceof UniqueConstraintViolationException) {
            return new UniqueConstraintViolationException(name, sql, masked, cause, false);
        }
        return new QueryException(name, sql, masked, cause, false);
    }

    private static SafeDriverCause copyOf(Throwable failure, DriverCauseSanitizer.Walk walk) {
        if (failure == null || !walk.admit(failure)) {
            return null;
        }
        SafeDriverCause copy = single(failure, walk);
        if (failure instanceof SQLException) {
            SQLException tail = copy;
            for (SQLException next = ((SQLException) failure).getNextException();
                    next != null && walk.admit(next); next = next.getNextException()) {
                SafeDriverCause nextCopy = single(next, walk);
                tail.setNextException(nextCopy);
                tail = nextCopy;
            }
        }
        return copy;
    }

    private static SafeDriverCause single(Throwable failure, DriverCauseSanitizer.Walk walk) {
        String state = null;
        int code = 0;
        if (failure instanceof SQLException) {
            state = ((SQLException) failure).getSQLState();
            code = ((SQLException) failure).getErrorCode();
        } else if (failure instanceof QueryException) {
            state = ((QueryException) failure).sqlState().orElse(null);
            code = ((QueryException) failure).vendorCode();
        } else if (failure instanceof DriverException) {
            state = ((DriverException) failure).sqlState().orElse(null);
            code = ((DriverException) failure).vendorCode();
        }
        // A copy's message is already the first class name, which must survive being copied again.
        String type = failure instanceof SafeDriverCause ? failure.getMessage() : failure.getClass().getName();
        SafeDriverCause copy = new SafeDriverCause(type, state, code, copyOf(failure.getCause(), walk));
        copy.setStackTrace(failure.getStackTrace());
        copySuppressed(failure, copy, walk);
        return copy;
    }

    private static void copySuppressed(Throwable from, Throwable to, DriverCauseSanitizer.Walk walk) {
        for (Throwable suppressed : from.getSuppressed()) {
            SafeDriverCause copy = copyOf(suppressed, walk);
            if (copy != null) {
                to.addSuppressed(copy);
            }
        }
    }
}
