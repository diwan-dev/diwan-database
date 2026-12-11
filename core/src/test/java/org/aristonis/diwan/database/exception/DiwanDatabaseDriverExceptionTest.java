// --- about start ---
// desc: Tests the driver exception's mapping of driver error codes and its null-argument checks.
// --- about end ---
package org.aristonis.diwan.database.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.Collections;
import java.util.EnumSet;
import org.aristonis.diwan.contracts.error.DiwanCoreErrorCode;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.junit.jupiter.api.Test;

class DiwanDatabaseDriverExceptionTest {

    /** A concrete subclass, because the root is abstract and its constructor package-private. */
    private static final class Sample extends DiwanDatabaseDriverException {

        private static final long serialVersionUID = 1L;

        Sample(DiwanError error, String message, Throwable cause, String causeType) {
            super(error, message, cause, causeType);
        }
    }

    private static DiwanError errorOf(DriverFailureKind... kinds) {
        EnumSet<DriverFailureKind> set = EnumSet.noneOf(DriverFailureKind.class);
        Collections.addAll(set, kinds);
        return DiwanError.of(set, null, Collections.emptyList());
    }

    @Test
    void errorReturnsTheErrorPassedIn() {
        DiwanError error = errorOf(DriverFailureKind.UNIQUE_VIOLATION);

        Sample failure = new Sample(error, "duplicate", null, "java.lang.Exception");

        assertSame(error, failure.error());
    }

    @Test
    void mappedCodeGivesTheDriverConstantWithEmptyContext() {
        Sample failure = new Sample(errorOf(DriverFailureKind.CONNECTION_LOST), "lost", null, "x.Y");

        assertSame(DiwanDatabaseDriverErrorCode.CONNECTION_LOST, failure.errorCode());
        assertTrue(failure.context().isEmpty());
        assertEquals("diwan.database.CONNECTION_LOST: lost", failure.getMessage());
    }

    @Test
    void unknownCodeGivesCoreUnknownWithCauseType() {
        Exception cause = new Exception("odd");

        Sample failure = new Sample(errorOf(), "odd failure", cause, Exception.class.getName());

        assertSame(DiwanCoreErrorCode.UNKNOWN, failure.errorCode());
        assertEquals(Collections.singletonMap("causeType", "java.lang.Exception"), failure.context());
        assertSame(cause, failure.getCause());
    }

    @Test
    void nullErrorIsRejected() {
        NullPointerException thrown =
                assertThrows(NullPointerException.class, () -> new Sample(null, "m", null, "x.Y"));

        assertEquals("error", thrown.getMessage());
    }

    @Test
    void nullMessageIsRejected() {
        NullPointerException thrown = assertThrows(
                NullPointerException.class,
                () -> new Sample(errorOf(DriverFailureKind.CANCELLED), null, null, "x.Y"));

        assertEquals("message", thrown.getMessage());
    }

    @Test
    void survivesSerialization() throws IOException, ClassNotFoundException {
        Sample failure = new Sample(errorOf(DriverFailureKind.CHECK_VIOLATION), "check", null, "x.Y");

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeObject(failure);
        }
        Sample copy;
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            copy = (Sample) in.readObject();
        }

        assertEquals(failure.error(), copy.error());
        assertSame(DiwanDatabaseDriverErrorCode.CHECK_VIOLATION, copy.errorCode());
    }
}
