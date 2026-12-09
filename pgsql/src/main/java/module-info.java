// --- about start ---
// desc: Declares the PostgreSQL support module of Diwan Database and the modules it requires.
// --- about end ---
/** Diwan Database for PostgreSQL: the PostgreSQL grammars, the connector and the migration lock. */
module org.aristonis.diwan.database.pgsql {
    requires transitive org.aristonis.diwan.database;

    exports org.aristonis.diwan.database.pgsql;
}
