// --- about start ---
// desc: Tests that MigrationErrorCode keeps every code of its shipped error code file.
// --- about end ---
package org.aristonis.diwan.database.migrations;

import java.io.InputStream;
import org.aristonis.diwan.contracts.testing.error.ErrorCodePin;
import org.junit.jupiter.api.Test;

class MigrationErrorCodePinTest {

    private static final String RESOURCE =
            "/org/aristonis/diwan/database/migrations/shipped-codes.txt";

    @Test
    void enumKeepsEveryShippedCode() {
        new ErrorCodePin(MigrationErrorCodePinTest::pin, RESOURCE, MigrationErrorCode.class).verifyAll();
    }

    private static InputStream pin() {
        return MigrationErrorCodePinTest.class.getResourceAsStream(RESOURCE);
    }
}
