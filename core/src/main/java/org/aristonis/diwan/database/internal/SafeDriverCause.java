// --- about start ---
// desc: Stands in for an exception whose text must stay out of a failure.
// --- about end ---
package org.aristonis.diwan.database.internal;

import java.sql.SQLException;

/**
 * Stands in for an exception whose text the application asked to keep out of a failure: the driver's
 * own exception in a sanitized cause chain, or any exception below or suppressed on a redacted one.
 *
 * <p>The message is the class name of the exception it replaces. The SQL state, the vendor code and
 * the stack trace are kept. The copy holds only strings and numbers, so it serializes without the
 * driver's own types.
 */
final class SafeDriverCause extends SQLException {

    private static final long serialVersionUID = 1L;

    SafeDriverCause(String originalClassName, String sqlState, int vendorCode, Throwable cause) {
        super(originalClassName, sqlState, vendorCode, cause);
    }
}
