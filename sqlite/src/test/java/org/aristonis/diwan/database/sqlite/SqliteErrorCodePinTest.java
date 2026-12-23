// --- about start ---
// desc: Tests that SqliteErrorCode keeps every code of its shipped error code file.
// --- about end ---
package org.aristonis.diwan.database.sqlite;

import java.io.InputStream;
import org.aristonis.diwan.contracts.testing.error.ErrorCodePin;
import org.junit.jupiter.api.Test;

class SqliteErrorCodePinTest {

    private static final String RESOURCE = "/org/aristonis/diwan/database/sqlite/shipped-codes.txt";

    @Test
    void enumKeepsEveryShippedCode() {
        new ErrorCodePin(SqliteErrorCodePinTest::pin, RESOURCE, SqliteErrorCode.class).verifyAll();
    }

    private static InputStream pin() {
        return SqliteErrorCodePinTest.class.getResourceAsStream(RESOURCE);
    }
}
