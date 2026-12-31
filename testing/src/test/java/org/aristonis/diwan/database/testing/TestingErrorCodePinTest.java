// --- about start ---
// desc: Tests that TestingErrorCode keeps every code of its shipped error code file.
// --- about end ---
package org.aristonis.diwan.database.testing;

import java.io.InputStream;
import org.aristonis.diwan.contracts.testing.error.ErrorCodePin;
import org.junit.jupiter.api.Test;

class TestingErrorCodePinTest {

    private static final String RESOURCE =
            "/org/aristonis/diwan/database/testing/shipped-codes.txt";

    @Test
    void enumKeepsEveryShippedCode() {
        new ErrorCodePin(TestingErrorCodePinTest::pin, RESOURCE, TestingErrorCode.class).verifyAll();
    }

    private static InputStream pin() {
        return TestingErrorCodePinTest.class.getResourceAsStream(RESOURCE);
    }
}
