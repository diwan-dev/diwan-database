// --- about start ---
// desc: Tests that the base grammar refuses the key-level lock strengths it cannot write.
// --- about end ---
package org.aristonis.diwan.database.query;

import static org.aristonis.diwan.database.query.ErrorAsserts.assertCode;

import java.util.List;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.junit.jupiter.api.Test;

/** The base grammar refuses the key-level lock strengths it cannot write. */
class QueryGrammarLockTest {

    @Test
    void baseGrammarStillRefusesKeyLevelStrengths() {
        QueryFactory plain = new RecordingConnection().db();

        for (LockStrength strength : List.of(LockStrength.NO_KEY_UPDATE, LockStrength.KEY_SHARE)) {
            assertCode(DiwanDatabaseErrorCode.UNSUPPORTED_BY_DRIVER, () -> plain.table("users").lock(strength).toSql());
        }
    }
}
