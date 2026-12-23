// --- about start ---
// desc: Tests the Android error codes against the shipped file and against the names of the
//   other error code enums it can see.
// --- about end ---
package org.aristonis.diwan.database.android;

import static org.junit.Assert.assertTrue;

import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;
import org.aristonis.diwan.contracts.error.ErrorCode;
import org.aristonis.diwan.contracts.testing.error.ErrorCodePin;
import org.aristonis.diwan.database.eloquent.exception.EloquentErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseDriverErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.migrations.MigrationErrorCode;
import org.aristonis.diwan.database.sqlite.SqliteErrorCode;
import org.junit.Test;

/** The shipped-codes pin of {@link AndroidErrorCode} and the uniqueness of its names. */
public class AndroidErrorCodeNamesTest {

    private static final String RESOURCE = "/org/aristonis/diwan/database/android/shipped-codes.txt";

    @Test
    public void enumKeepsEveryShippedCode() {
        new ErrorCodePin(AndroidErrorCodeNamesTest::pin, RESOURCE, AndroidErrorCode.class).verifyAll();
    }

    @Test
    public void noAndroidNameIsAlsoTheNameOfAnotherCode() {
        Set<String> otherNames = new HashSet<>();
        addNames(otherNames, DiwanDatabaseErrorCode.values());
        addNames(otherNames, MigrationErrorCode.values());
        addNames(otherNames, DiwanDatabaseDriverErrorCode.values());
        addNames(otherNames, SqliteErrorCode.values());
        addNames(otherNames, EloquentErrorCode.values());

        for (AndroidErrorCode code : AndroidErrorCode.values()) {
            assertTrue(code.caseName() + " is also the name of another code", !otherNames.contains(code.caseName()));
        }
    }

    private static void addNames(Set<String> names, ErrorCode[] codes) {
        for (ErrorCode code : codes) {
            names.add(code.caseName());
        }
    }

    private static InputStream pin() {
        return AndroidErrorCodeNamesTest.class.getResourceAsStream(RESOURCE);
    }
}
