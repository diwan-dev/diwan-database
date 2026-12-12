// --- about start ---
// desc: Builds the errors only the Android driver raises, for thread ownership and transaction
//   state.
// outline: cursorWrongThread, transactionAlreadyActive, externalTransactionNotEnded,
//   transactionWrongThread
// --- about end ---
package org.aristonis.diwan.database.android;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;

/**
 * Builds the errors only the Android driver raises.
 *
 * <p>Every method returns the exception for the caller to throw, so a throw site reads
 * {@code throw AndroidErrors.cursorWrongThread(message)}. The message stays with the call site;
 * the code comes from {@link AndroidErrorCode}.
 */
final class AndroidErrors {

    private AndroidErrors() {
    }

    /**
     * Builds the error for a cursor used off the thread that opened it.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    static DiwanDatabaseException cursorWrongThread(String message) {
        return DiwanDatabaseException.of(
                AndroidErrorCode.CURSOR_WRONG_THREAD, message, Collections.emptyMap());
    }

    /**
     * Builds the error for a transaction begun while one is open.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    static DiwanDatabaseException transactionAlreadyActive(String message) {
        return DiwanDatabaseException.of(
                AndroidErrorCode.TRANSACTION_ALREADY_ACTIVE, message, Collections.emptyMap());
    }

    /**
     * Builds the error for raw SQL that left a transaction which would not end within the bound.
     *
     * @param message the message, without row values or user data
     * @param attempts the number of attempts made
     * @return the error, ready to throw
     */
    static DiwanDatabaseException externalTransactionNotEnded(String message, int attempts) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("attempts", attempts);
        return DiwanDatabaseException.of(
                AndroidErrorCode.EXTERNAL_TRANSACTION_NOT_ENDED, message, context);
    }

    /**
     * Builds the error for a transaction ended off its owner thread.
     *
     * @param message the message, without row values or user data
     * @return the error, ready to throw
     */
    static DiwanDatabaseException transactionWrongThread(String message) {
        return DiwanDatabaseException.of(
                AndroidErrorCode.TRANSACTION_WRONG_THREAD, message, Collections.emptyMap());
    }
}
