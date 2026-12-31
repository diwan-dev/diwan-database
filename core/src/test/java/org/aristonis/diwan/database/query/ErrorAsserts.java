// --- about start ---
// desc: Test helper that checks a call fails with a Diwan error of one code.
// --- about end ---
package org.aristonis.diwan.database.query;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.function.Executable;

/** Test helper that checks a call fails with a Diwan error of one code. */
final class ErrorAsserts {

    private ErrorAsserts() {
    }

    /**
     * Runs a call that must throw a Diwan error and checks its code.
     *
     * @param code the code the error must carry
     * @param call the call to run
     * @return the thrown error, for further checks
     */
    static DiwanDatabaseException assertCode(DiwanDatabaseErrorCode code, Executable call) {
        DiwanDatabaseException failure = assertThrows(DiwanDatabaseException.class, call);

        assertEquals(code, failure.errorCode());
        return failure;
    }

    /**
     * Runs a call that must throw a Diwan error and checks its code, naming the case on failure.
     *
     * @param code the code the error must carry
     * @param call the call to run
     * @param label the case shown when the check fails
     * @return the thrown error, for further checks
     */
    static DiwanDatabaseException assertCode(DiwanDatabaseErrorCode code, Executable call, String label) {
        DiwanDatabaseException failure = assertThrows(DiwanDatabaseException.class, call, label);
        assertEquals(code, failure.errorCode(), label);
        return failure;
    }
}
