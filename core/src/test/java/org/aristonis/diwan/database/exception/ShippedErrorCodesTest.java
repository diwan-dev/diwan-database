// --- about start ---
// desc: Tests that DiwanDatabaseErrorCode keeps every code of its shipped error code file.
// --- about end ---
package org.aristonis.diwan.database.exception;

import java.io.InputStream;
import org.aristonis.diwan.contracts.testing.error.ErrorCodePin;
import org.junit.jupiter.api.Test;

class ShippedErrorCodesTest {

    private static final String RESOURCE =
            "/org/aristonis/diwan/database/exception/shipped-codes.txt";

    @Test
    void enumKeepsEveryShippedCode() {
        new ErrorCodePin(ShippedErrorCodesTest::pin, RESOURCE, DiwanDatabaseErrorCode.class).verifyAll();
    }

    private static InputStream pin() {
        return ShippedErrorCodesTest.class.getResourceAsStream(RESOURCE);
    }
}
