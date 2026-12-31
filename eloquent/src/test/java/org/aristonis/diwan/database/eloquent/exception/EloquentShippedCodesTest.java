// --- about start ---
// desc: Tests that EloquentErrorCode keeps every code of its shipped error code file.
// --- about end ---
package org.aristonis.diwan.database.eloquent.exception;

import java.io.InputStream;
import org.aristonis.diwan.contracts.testing.error.ErrorCodePin;
import org.junit.jupiter.api.Test;

class EloquentShippedCodesTest {

    private static final String RESOURCE =
            "/org/aristonis/diwan/database/eloquent/exception/shipped-codes.txt";

    @Test
    void enumKeepsEveryShippedCode() {
        new ErrorCodePin(EloquentShippedCodesTest::pin, RESOURCE, EloquentErrorCode.class).verifyAll();
    }

    private static InputStream pin() {
        return EloquentShippedCodesTest.class.getResourceAsStream(RESOURCE);
    }
}
