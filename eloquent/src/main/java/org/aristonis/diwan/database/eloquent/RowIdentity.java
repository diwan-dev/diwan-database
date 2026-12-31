// --- about start ---
// desc: The connection, table and key that make two models the same row.
// outline: of, equals, hashCode
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import java.util.Objects;

/** The row one model stands for: its connection name, table and key. */
final class RowIdentity {

    private final String connection;
    private final String table;
    private final Object key;

    private RowIdentity(String connection, String table, Object key) {
        this.connection = connection;
        this.table = table;
        this.key = key;
    }

    /**
     * Returns the row a model stands for, without building a connection or running a statement.
     *
     * @param model the model, never {@code null}
     * @return the row, or {@code null} when the model has no key
     */
    static RowIdentity of(Model model) {
        Object key = model.getKey();
        return key == null ? null
                : new RowIdentity(model.kept.connectionNameOf(model), model.getTable(), key);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof RowIdentity row && Objects.equals(connection, row.connection)
                && table.equals(row.table) && AttributeValues.sameKey(key, row.key);
    }

    @Override
    public int hashCode() {
        return 31 * Objects.hash(connection, table) + AttributeValues.keyHash(key);
    }
}
