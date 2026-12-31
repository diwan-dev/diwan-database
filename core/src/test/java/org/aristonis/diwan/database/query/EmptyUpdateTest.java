// --- about start ---
// desc: Tests that an update with no values is refused before any statement runs.
// --- about end ---
package org.aristonis.diwan.database.query;

import static org.aristonis.diwan.database.query.ErrorAsserts.assertCode;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.junit.jupiter.api.Test;

class EmptyUpdateTest {

    private final RecordingConnection db = new RecordingConnection();

    @Test
    void anUpdateWithNoValuesIsRefusedBeforeAnyStatementRuns() {
        Builder query = db.db().table("t").where("id", 1);

        assertCode(DiwanDatabaseErrorCode.EMPTY_UPDATE, () -> query.update(Map.of()));

        assertTrue(db.calls.isEmpty());
    }
}
