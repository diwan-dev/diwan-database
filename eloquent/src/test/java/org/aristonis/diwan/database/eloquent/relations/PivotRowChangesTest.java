// --- about start ---
// desc: Tests that the row hook sees every belongsToMany pivot write on SQLite, keyed by the pivot
//   table's primary key or unique index, and that a pivot table without a key is refused.
// outline: PivotRowChangesTest
// --- about end ---
package org.aristonis.diwan.database.eloquent.relations;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.aristonis.diwan.database.event.RowChangeKind;
import org.aristonis.diwan.database.event.RowsChanged;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.sqlite.SQLiteQuery;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Pivot writes reported to the row hook. The seed links user 1 to roles 1 and 2 and user 2 to
 * role 1; user 3 has no role.
 */
class PivotRowChangesTest {

    private static final String PRIMARY_KEY = "primary key (user_id, role_id)";
    private static final String UNIQUE_INDEX = "unique (user_id, role_id)";

    private BtmDb db;
    private final List<RowsChanged> changes = new ArrayList<>();

    @BeforeEach
    void open() throws SQLException {
        db = BtmDb.open();
    }

    @AfterEach
    void close() throws SQLException {
        db.close();
    }

    @ParameterizedTest
    @ValueSource(strings = {PRIMARY_KEY, UNIQUE_INDEX})
    void attachReportsTheNewPivotRows(String constraint) {
        key(constraint);
        record();

        user(3).roles().attach(List.of(1, 2));

        assertEquals(1, changes.size());
        assertChange(0, RowChangeKind.INSERTED, Set.of(link(3, 1), link(3, 2)));
    }

    @ParameterizedTest
    @ValueSource(strings = {PRIMARY_KEY, UNIQUE_INDEX})
    void detachReportsTheRemovedPivotRows(String constraint) {
        key(constraint);
        record();

        user(1).roles().detach(2);

        assertEquals(1, changes.size());
        assertChange(0, RowChangeKind.DELETED, Set.of(link(1, 2)));
    }

    @ParameterizedTest
    @ValueSource(strings = {PRIMARY_KEY, UNIQUE_INDEX})
    void detachOfEveryRoleReportsAllRemovedRows(String constraint) {
        key(constraint);
        record();

        user(1).roles().detach();

        assertEquals(1, changes.size());
        assertChange(0, RowChangeKind.DELETED, Set.of(link(1, 1), link(1, 2)));
    }

    @ParameterizedTest
    @ValueSource(strings = {PRIMARY_KEY, UNIQUE_INDEX})
    void syncReportsTheDetachThenTheAttach(String constraint) {
        key(constraint);
        record();

        user(1).roles().sync(List.of(1, 3));

        assertEquals(2, changes.size());
        assertChange(0, RowChangeKind.DELETED, Set.of(link(1, 2)));
        assertChange(1, RowChangeKind.INSERTED, Set.of(link(1, 3)));
    }

    @ParameterizedTest
    @ValueSource(strings = {PRIMARY_KEY, UNIQUE_INDEX})
    void updateExistingPivotReportsTheChangedColumns(String constraint) {
        key(constraint);
        record();

        user(1).roles().updateExistingPivot(2, Map.of("status", "active"));

        assertEquals(1, changes.size());
        assertChange(0, RowChangeKind.UPDATED, Set.of(link(1, 2)));
        assertEquals(Set.of("status", "updated_at"), changes.get(0).columns());
    }

    @Test
    void attachToAPivotTableWithoutAKeyIsRefused() {
        record();

        DiwanDatabaseException refused = assertThrows(DiwanDatabaseException.class,
                () -> user(3).roles().attach(1));

        assertEquals(DiwanDatabaseErrorCode.ROW_KEY_MISSING, refused.errorCode());
        assertEquals(3L, pivotRows("1 = 1"));
        assertTrue(changes.isEmpty());
    }

    @Test
    void skippedPivotTableWithoutAKeyIsWrittenWithoutAHook() {
        db.real.events().onRowsChangedExcept(List.of("role_user"),
                (tx, change) -> changes.add(change));

        user(3).roles().attach(1);

        assertEquals(1L, pivotRows("user_id = 3"));
        assertTrue(changes.isEmpty());
    }

    @Test
    void updateExistingPivotThatSetsAKeyColumnIsRefused() {
        key(PRIMARY_KEY);
        record();

        DiwanDatabaseException refused = assertThrows(DiwanDatabaseException.class,
                () -> user(1).roles().updateExistingPivot(2, Map.of("role_id", 3)));

        assertEquals(DiwanDatabaseErrorCode.ROW_KEY_CHANGED, refused.errorCode());
        assertEquals(1L, pivotRows("user_id = 1 and role_id = 2"));
        assertTrue(changes.isEmpty());
    }

    // The fixture's join table has no key, so it is built again with one and the same rows.
    private void key(String constraint) {
        db.real.statement("create table keyed (user_id integer not null,"
                + " role_id integer not null, status text, weight integer, created_at text,"
                + " updated_at text, " + constraint + ")");
        db.real.statement("insert into keyed select user_id, role_id, status, weight,"
                + " created_at, updated_at from role_user");
        db.real.statement("drop table role_user");
        db.real.statement("alter table keyed rename to role_user");
    }

    private void record() {
        db.real.events().onRowsChanged((tx, change) -> changes.add(change));
    }

    private BtmModels.User user(int id) {
        return BtmModels.User.QUERY.on(SQLiteQuery.of(db.real)).query().find(id).get();
    }

    private long pivotRows(String where) {
        Object count = db.real.scalar("select count(*) from role_user where " + where).get();
        return ((Number) count).longValue();
    }

    private void assertChange(int index, RowChangeKind kind, Set<Map<String, Long>> keys) {
        RowsChanged change = changes.get(index);
        assertEquals("role_user", change.table());
        assertEquals(kind, change.kind());
        assertEquals(keys.size(), change.keys().size());
        Set<Map<String, Long>> found = new HashSet<>();
        for (Map<String, Object> key : change.keys()) {
            found.add(link(((Number) key.get("user_id")).longValue(),
                    ((Number) key.get("role_id")).longValue()));
            assertEquals(2, key.size());
        }
        assertEquals(keys, found);
    }

    private static Map<String, Long> link(long userId, long roleId) {
        return Map.of("user_id", userId, "role_id", roleId);
    }
}
