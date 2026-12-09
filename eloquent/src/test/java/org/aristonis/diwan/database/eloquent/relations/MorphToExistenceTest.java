// --- about start ---
// desc: Tests whereHasMorph and hasMorph existence queries on morph-to relations.
// --- about end ---
package org.aristonis.diwan.database.eloquent.relations;

import static org.aristonis.diwan.database.eloquent.ErrorAsserts.assertCode;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.Collections;
import org.aristonis.diwan.database.eloquent.relations.MorphToModels.Comment;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;

class MorphToExistenceTest {

    private RelationDb db;

    @BeforeEach
    void open() throws SQLException {
        db = new RelationDb();
        MorphToModels.prepare(db);
    }

    @AfterEach
    void close() throws SQLException {
        db.close();
    }

    @Test
    void whereHasPointsAtWhereHasMorph() {
        DiwanDatabaseException thrown = assertCode(DiwanDatabaseErrorCode.UNSUPPORTED_MORPH_TO_EXISTENCE,
                () -> Comment.QUERY.on(db.db).query().whereHas("commentable", query -> {
                }));

        assertTrue(thrown.getMessage().contains("whereHasMorph"), thrown.getMessage());
        assertEquals(Collections.emptyList(), db.sql());
    }

    @Test
    void hasPointsAtWhereHasMorph() {
        DiwanDatabaseException thrown = assertCode(DiwanDatabaseErrorCode.UNSUPPORTED_MORPH_TO_EXISTENCE,
                () -> Comment.QUERY.on(db.db).query().has("commentable"));

        assertTrue(thrown.getMessage().contains("whereHasMorph"), thrown.getMessage());
    }
}
