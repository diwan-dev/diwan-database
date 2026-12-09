// --- about start ---
// desc: The kinds of index that a schema index check looks for.
// outline: PRIMARY, UNIQUE
// --- about end ---
package org.aristonis.diwan.database.schema;

/** The kind of index {@link Schema#hasIndex(String, String, IndexType)} looks for. */
public enum IndexType {
    /** The index is the primary key. */
    PRIMARY,
    /** The index refuses duplicate values; a primary key counts. */
    UNIQUE
}
