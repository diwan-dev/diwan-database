// --- about start ---
// desc: Names what a write did to the rows a row hook receives.
// outline: RowChangeKind, INSERTED, UPDATED, DELETED, AFFECTED
// --- about end ---
package org.aristonis.diwan.database.event;

/**
 * What a write did to the rows given to a {@link RowChangeListener}.
 *
 * <p>More kinds may be added, so a {@code switch} over the kinds keeps an {@code else} or
 * {@code default} branch.
 */
public enum RowChangeKind {

    /** The rows were added. */
    INSERTED,

    /** The rows were changed. */
    UPDATED,

    /** The rows were removed. */
    DELETED,

    /**
     * The rows were changed, but how is not known: an upsert, or a raw SQL report that does not
     * say.
     */
    AFFECTED
}
