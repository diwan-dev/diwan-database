// --- about start ---
// desc: Names the ways a statement can change the rows of a table.
// outline: TableChangeKind, INSERTED, UPDATED, DELETED
// --- about end ---
package org.aristonis.diwan.database.event;

/** The ways a committed statement can change the rows of a table. */
public enum TableChangeKind {

    /** Rows were added to the table. */
    INSERTED,

    /** Rows of the table were changed. */
    UPDATED,

    /** Rows were removed from the table. */
    DELETED
}
