// --- about start ---
// desc: Tests that PostgresErrorCode keeps every code of its shipped error code file.
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import java.io.InputStream;
import org.aristonis.diwan.contracts.testing.error.ErrorCodePin;
import org.junit.jupiter.api.Test;

class PostgresErrorCodePinTest {

    private static final String RESOURCE = "/org/aristonis/diwan/database/pgsql/shipped-codes.txt";

    @Test
    void enumKeepsEveryShippedCode() {
        new ErrorCodePin(PostgresErrorCodePinTest::pin, RESOURCE, PostgresErrorCode.class).verifyAll();
    }

    private static InputStream pin() {
        return PostgresErrorCodePinTest.class.getResourceAsStream(RESOURCE);
    }
}
