// --- about start ---
// desc: Test helper that checks a Diwan failure by its error code.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.function.Executable;

/** Test helper that checks a Diwan failure by its error code. */
public final class ErrorAsserts {

    private ErrorAsserts() {
    }

    /**
     * Runs a call that must fail with a Diwan error of one code.
     *
     * @param code the expected error code
     * @param call the call that must throw
     * @return the thrown error, for further checks
     */
    public static DiwanDatabaseException assertCode(DiwanDatabaseErrorCode code, Executable call) {
        DiwanDatabaseException failure = assertThrows(DiwanDatabaseException.class, call);

        assertEquals(code, failure.errorCode());
        return failure;
    }
}
