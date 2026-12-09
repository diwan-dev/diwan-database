// --- about start ---
// desc: Tests the base exception's message, string form, context, cause and serialization.
// --- about end ---
package org.aristonis.diwan.database.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DiwanDatabaseExceptionTest {

    /** A concrete subclass, because the root's constructors are protected. */
    private static final class Sample extends DiwanDatabaseException {

        private static final long serialVersionUID = 1L;

        Sample(DiwanDatabaseErrorCode code, String message, Map<String, Object> context) {
            super(code, message, context);
        }

        Sample(DiwanDatabaseErrorCode code, String message, Map<String, Object> context, Throwable cause) {
            super(code, message, context, cause);
        }
    }

    private static Map<String, Object> tableContext() {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("table", "users");
        return context;
    }

    @Test
    void messageStartsWithTheCode() {
        Sample error = new Sample(DiwanDatabaseErrorCode.FOREIGN_KEYS_OFF_REQUIRED, "rebuild needs it", tableContext());

        assertEquals("diwan.database.FOREIGN_KEYS_OFF_REQUIRED: rebuild needs it", error.getMessage());
    }

    @Test
    void toStringHasClassNameCodeAndMessage() {
        Sample error = new Sample(DiwanDatabaseErrorCode.INVALID_CONFIG, "bad", Collections.emptyMap());

        assertEquals(Sample.class.getName() + ": diwan.database.INVALID_CONFIG: bad", error.toString());
    }

    @Test
    void codeContextAndCauseRoundTrip() {
        Exception cause = new Exception("boom");

        Sample error = new Sample(DiwanDatabaseErrorCode.FOREIGN_KEYS_OFF_REQUIRED, "m", tableContext(), cause);

        assertSame(DiwanDatabaseErrorCode.FOREIGN_KEYS_OFF_REQUIRED, error.errorCode());
        assertEquals(tableContext(), error.context());
        assertSame(cause, error.getCause());
    }

    @Test
    void wrongContextKeysAreRejected() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new Sample(DiwanDatabaseErrorCode.FOREIGN_KEYS_OFF_REQUIRED, "m", Collections.emptyMap()));
    }

    @Test
    void survivesSerialization() throws IOException, ClassNotFoundException {
        Sample error = new Sample(DiwanDatabaseErrorCode.FOREIGN_KEYS_OFF_REQUIRED, "m", tableContext());

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeObject(error);
        }
        Sample copy;
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            copy = (Sample) in.readObject();
        }

        assertEquals(error.getMessage(), copy.getMessage());
        assertSame(DiwanDatabaseErrorCode.FOREIGN_KEYS_OFF_REQUIRED, copy.errorCode());
        assertEquals(tableContext(), copy.context());
    }
}
