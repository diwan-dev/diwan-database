// --- about start ---
// desc: Tests that a row change is an immutable copy and never prints key values.
// outline: RowsChangedTest
// --- about end ---
package org.aristonis.diwan.database.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.Test;

class RowsChangedTest {

    private static Map<String, Object> key() {
        Map<String, Object> key = new LinkedHashMap<>();
        key.put("tenant", "secret-tenant");
        key.put("id", 7);
        return key;
    }

    private static RowsChanged change(List<Map<String, Object>> keys, List<String> columns) {
        return new RowsChanged("main", "orders", RowChangeKind.UPDATED, keys, columns, true);
    }

    @Test
    void givesBackWhatItWasBuiltWith() {
        RowsChanged change = change(Collections.singletonList(key()), Arrays.asList("total", "state"));

        assertEquals("main", change.connectionName());
        assertEquals("orders", change.table());
        assertEquals(RowChangeKind.UPDATED, change.kind());
        assertEquals(Arrays.asList("tenant", "id"), new ArrayList<>(change.keys().get(0).keySet()));
        assertEquals(Arrays.asList("total", "state"), new ArrayList<>(change.columns()));
        assertTrue(change.isEveryRowKnown());
    }

    @Test
    void laterChangesToTheArgumentsDoNotReachIt() {
        Map<String, Object> key = key();
        List<Map<String, Object>> keys = new ArrayList<>(Collections.singletonList(key));
        List<String> columns = new ArrayList<>(Collections.singletonList("total"));
        RowsChanged change = change(keys, columns);

        key.put("id", 8);
        keys.clear();
        columns.clear();

        assertEquals(1, change.keys().size());
        assertEquals(7, change.keys().get(0).get("id"));
        assertEquals(Collections.singleton("total"), change.columns());
    }

    @Test
    void keysAndColumnsCannotBeModified() {
        RowsChanged change = change(Collections.singletonList(key()), Collections.singletonList("total"));

        assertThrows(UnsupportedOperationException.class, () -> change.keys().clear());
        assertThrows(UnsupportedOperationException.class, () -> change.keys().get(0).put("id", 1));
        assertThrows(UnsupportedOperationException.class, () -> change.columns().add("x"));
    }

    @Test
    void toStringLeavesOutTheKeyValues() {
        String text = change(Collections.singletonList(key()), Collections.<String>emptyList()).toString();

        assertFalse(text.contains("secret-tenant"), text);
        assertTrue(text.contains("orders"), text);
    }

    @Test
    void refusesABlankTableName() {
        DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class, () -> new RowsChanged("main", " ",
                RowChangeKind.DELETED, Collections.<Map<String, Object>>emptyList(),
                Collections.<String>emptyList(), false));

        assertEquals(DiwanDatabaseErrorCode.INVALID_TABLE_NAME, error.errorCode());
    }
}
