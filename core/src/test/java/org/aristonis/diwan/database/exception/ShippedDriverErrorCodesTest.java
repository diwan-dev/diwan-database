// --- about start ---
// desc: Tests that the driver error code enum matches the shipped driver code file, in order.
// --- about end ---
package org.aristonis.diwan.database.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.aristonis.diwan.database.driver.DiwanErrorCodes;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.junit.jupiter.api.Test;

class ShippedDriverErrorCodesTest {

    private static final String RESOURCE =
            "/org/aristonis/diwan/database/exception/shipped-driver-codes.txt";
    private static final String COMMENT_PREFIX = "#";
    private static final String NO_KEYS = "-";

    @Test
    void enumMatchesTheShippedFileInOrder() throws IOException {
        List<String> shipped = readShipped();

        List<String> actual = new ArrayList<>();
        for (DiwanDatabaseDriverErrorCode code : DiwanDatabaseDriverErrorCode.values()) {
            actual.add(line(code));
        }

        assertEquals(shipped, actual);
    }

    @Test
    void shippedDwnIdsAreTheOnesOfDiwanErrorCodes() throws IOException {
        Set<String> inFile = new HashSet<>();
        for (String line : readShipped()) {
            String[] parts = line.split(" ");
            assertEquals(4, parts.length, line);
            assertTrue(inFile.add(parts[3]), line);
        }

        Set<String> inTable = new HashSet<>();
        for (DriverFailureKind kind : DriverFailureKind.values()) {
            inTable.add(DiwanErrorCodes.codeOf(EnumSet.of(kind)));
        }
        inTable.remove(DiwanErrorCodes.UNKNOWN);

        assertEquals(inTable, inFile);
    }

    private static String line(DiwanDatabaseDriverErrorCode code) {
        String keys = code.contextKeys().isEmpty() ? NO_KEYS : String.join(",", code.contextKeys());
        return code.code() + " " + code.kind().name() + " " + keys + " " + code.dwnCode();
    }

    private static List<String> readShipped() throws IOException {
        List<String> lines = new ArrayList<>();
        try (InputStream in = ShippedDriverErrorCodesTest.class.getResourceAsStream(RESOURCE)) {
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
