// --- about start ---
// desc: Tests that the error code enum matches the shipped error code file, in order.
// --- about end ---
package org.aristonis.diwan.database.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ShippedErrorCodesTest {

    private static final String RESOURCE = "/org/aristonis/diwan/database/exception/shipped-codes.txt";
    private static final String COMMENT_PREFIX = "#";
    private static final String NO_KEYS = "-";

    @Test
    void enumMatchesTheShippedFileInOrder() throws IOException {
        List<String> shipped = readShipped();

        List<String> actual = new ArrayList<>();
        for (DiwanDatabaseErrorCode code : DiwanDatabaseErrorCode.values()) {
            actual.add(line(code));
        }

        assertEquals(shipped, actual);
    }

    private static String line(DiwanDatabaseErrorCode code) {
        String keys = code.contextKeys().isEmpty() ? NO_KEYS : String.join(",", code.contextKeys());
        return code.code() + " " + code.kind().name() + " " + keys;
    }

    private static List<String> readShipped() throws IOException {
        List<String> lines = new ArrayList<>();
        try (InputStream in = ShippedErrorCodesTest.class.getResourceAsStream(RESOURCE)) {
            assertNotNull(in, "missing resource " + RESOURCE);
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String trimmed = line.trim();
                    if (!trimmed.isEmpty() && !trimmed.startsWith(COMMENT_PREFIX)) {
                        lines.add(trimmed);
                    }
                }
            }
        }
        return lines;
    }
}
