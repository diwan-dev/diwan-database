// --- about start ---
// desc: Tests that a relation built over key lists needs at least two column pairs and refuses
//   fewer.
// --- about end ---
package org.aristonis.diwan.database.eloquent.relations;

import static org.aristonis.diwan.database.eloquent.ErrorAsserts.assertCode;

import java.sql.SQLException;
import java.util.List;
import org.aristonis.diwan.database.eloquent.EloquentBuilder;
import org.aristonis.diwan.database.eloquent.internal.KeyPairs;
import org.aristonis.diwan.database.eloquent.relations.RelationModels.Post;
import org.aristonis.diwan.database.eloquent.relations.RelationModels.User;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A relation built over key lists needs at least two column pairs; one pair belongs to the plain form. */
class RelationKeyListSizeTest {

    private RelationDb db;

    @BeforeEach
    void open() throws SQLException {
        db = new RelationDb();
    }

    @AfterEach
    void close() throws SQLException {
        db.close();
    }

    @Test
    void aHasManyOverOnePairIsRefused() {
        User parent = User.QUERY.on(db.db).newModel();
        EloquentBuilder<Post> query = Post.QUERY.on(db.db).query();
        KeyPairs onePair = KeyPairs.of(parent, List.of("user_id"), List.of("id"));

        assertCode(DiwanDatabaseErrorCode.RELATION_KEY_LIST_TOO_SHORT, () -> new HasMany<>(query, parent, onePair));
    }

    @Test
    void aHasOneOverOnePairIsRefused() {
        User parent = User.QUERY.on(db.db).newModel();
        EloquentBuilder<Post> query = Post.QUERY.on(db.db).query();
        KeyPairs onePair = KeyPairs.of(parent, List.of("user_id"), List.of("id"));

        assertCode(DiwanDatabaseErrorCode.RELATION_KEY_LIST_TOO_SHORT, () -> new HasOne<>(query, parent, onePair));
    }

    @Test
    void aBelongsToOverOnePairIsRefused() {
        Post child = Post.QUERY.on(db.db).newModel();
        EloquentBuilder<User> query = User.QUERY.on(db.db).query();
        KeyPairs onePair = KeyPairs.of(child, List.of("user_id"), List.of("id"));

        assertCode(DiwanDatabaseErrorCode.RELATION_KEY_LIST_TOO_SHORT,
                () -> new BelongsTo<>(query, child, onePair, "author"));
    }
}
