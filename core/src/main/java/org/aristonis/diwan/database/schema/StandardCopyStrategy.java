// --- about start ---
// desc: The copy strategy every database can offer: copy the template's files.
// outline: StandardCopyStrategy, FILE_COPY
// --- about end ---
package org.aristonis.diwan.database.schema;

/** The copy strategies that core defines for every database. */
public enum StandardCopyStrategy implements CopyStrategy {

    /** Copies the template's files. */
    FILE_COPY
}
