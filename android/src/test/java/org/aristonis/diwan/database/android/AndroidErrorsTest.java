// --- about start ---
// desc: Tests the errors only the Android driver raises: code, kind, message and context of each.
// --- about end ---
package org.aristonis.diwan.database.android;

import static org.junit.Assert.assertEquals;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.contracts.error.ErrorCode;
import org.aristonis.diwan.contracts.error.ErrorKind;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.Test;

/** The four errors {@link AndroidErrors} builds. */
public class AndroidErrorsTest {

    private static void assertError(DiwanDatabaseException error, ErrorCode code,
            Map<String, Object> context) {
        assertEquals(code, error.errorCode());
        assertEquals(ErrorKind.USAGE, error.errorCode().kind());
        assertEquals(context, error.context());
        assertEquals("diwan.database." + code.caseName() + ": boom", error.getMessage());
    }

    @Test
    public void cursorWrongThreadBuildsTheMatchingError() {
        DiwanDatabaseException error = AndroidErrors.cursorWrongThread("boom");

        assertError(error, AndroidErrorCode.CURSOR_WRONG_THREAD, Collections.emptyMap());
    }

    @Test
    public void transactionAlreadyActiveBuildsTheMatchingError() {
        DiwanDatabaseException error = AndroidErrors.transactionAlreadyActive("boom");

        assertError(error, AndroidErrorCode.TRANSACTION_ALREADY_ACTIVE, Collections.emptyMap());
    }

    @Test
    public void externalTransactionNotEndedBuildsTheMatchingError() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("attempts", 3);
        DiwanDatabaseException error = AndroidErrors.externalTransactionNotEnded("boom", 3);

        assertError(error, AndroidErrorCode.EXTERNAL_TRANSACTION_NOT_ENDED, context);
    }

    @Test
    public void transactionWrongThreadBuildsTheMatchingError() {
        DiwanDatabaseException error = AndroidErrors.transactionWrongThread("boom");

        assertError(error, AndroidErrorCode.TRANSACTION_WRONG_THREAD, Collections.emptyMap());
    }
}
