// --- about start ---
// desc: Declares the module of Diwan Database for SQLite, with its grammars and schema rules.
// --- about end ---
/**
 * Diwan Database for SQLite: the SQLite query and schema grammars and the SQLite engine rules. The
 * JVM connector lives in diwan-database-sqlite-jdbc.
 */
module org.aristonis.diwan.database.sqlite {
    requires transitive org.aristonis.diwan.database;

    exports org.aristonis.diwan.database.sqlite;
}
