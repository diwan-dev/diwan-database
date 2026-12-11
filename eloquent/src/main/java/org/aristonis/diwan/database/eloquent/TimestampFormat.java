// --- about start ---
// desc: Lists how a model writes its created_at and updated_at values.
// outline: TEXT, INSTANT
// --- about end ---
package org.aristonis.diwan.database.eloquent;

/**
 * How a model writes its {@code created_at} and {@code updated_at} values.
 */
public enum TimestampFormat {

    /**
     * Text in the model's time zone (see {@code ModelConfig.timeZone()}), in the model's date format,
     * {@code yyyy-MM-dd HH:mm:ss} by default.
     * Fits columns made by {@code Blueprint.timestamps()} on every database.
     */
    TEXT,

    /**
     * An {@link java.time.Instant}, which the query grammar converts for its database: whole
     * microseconds on SQLite, {@code timestamptz} on PostgreSQL. For columns made by
     * {@code Blueprint.instant}.
     */
    INSTANT
}
