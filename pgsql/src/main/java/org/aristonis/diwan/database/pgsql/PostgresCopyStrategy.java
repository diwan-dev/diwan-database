// --- about start ---
// desc: The copy strategy only PostgreSQL offers, for creating a database from a template.
// outline: PostgresCopyStrategy, WAL_LOG
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import org.aristonis.diwan.database.schema.CopyStrategy;

/**
 * A way PostgreSQL copies a template that the standard strategy does not cover.
 *
 * <p>It needs PostgreSQL 15 or later, which sends it as the {@code STRATEGY} clause of
 * {@code CREATE DATABASE}.
 */
public enum PostgresCopyStrategy implements CopyStrategy {

    /** Replays the template through the write-ahead log; no checkpoint, but more log written. */
    WAL_LOG
}
