// --- about start ---
// desc: Lists the kinds of unique string id a model generates for its primary key on insert.
// outline: NONE, UUID, ULID
// --- about end ---
package org.aristonis.diwan.database.eloquent;

/**
 * The kind of unique string id a model generates for its primary key on insert.
 */
public enum UniqueIdKind {

    /** No generated id: the key is given by the caller or by the database. */
    NONE,

    /** A version 7 UUID in lower case. */
    UUID,

    /** A lower-case ULID. */
    ULID
}
