// --- about start ---
// desc: Names why the database refused a value, for a failure of kind DATA_EXCEPTION.
// outline: VALUE_TOO_LONG, NUMERIC_OVERFLOW, DIVISION_BY_ZERO, INVALID_VALUE, OTHER
// --- about end ---
package org.aristonis.diwan.database.driver;

/**
 * Names why the database refused a value, for a failure that carries a data exception.
 *
 * <p>The driver reads the reason from the SQL state or result code, never from message text. A
 * database that has no code for a case, such as SQLite for overflow or division by zero, reports
 * no reason for it.
 *
 * <p>Constants may be added in later versions; callers must tolerate constants they do not know.
 */
public enum DataReason {

    /** Marks a value that is longer than the column or type allows. */
    VALUE_TOO_LONG,

    /** Marks a number that is outside the range of its type. */
    NUMERIC_OVERFLOW,

    /** Marks a division by zero. */
    DIVISION_BY_ZERO,

    /** Marks a value in a form the type does not accept, such as malformed text for a number or date. */
    INVALID_VALUE,

    /** Marks any other data exception the database reports without a more specific reason. */
    OTHER
}
