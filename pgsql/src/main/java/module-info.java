// --- about start ---
// desc: Declares the PostgreSQL support module of Diwan Database, the modules it requires and the
//   JDBC dialect it provides.
// --- about end ---
/**
 * Diwan Database for PostgreSQL: the PostgreSQL grammars, the connector, the migration lock and
 * the JDBC dialect.
 */
module org.aristonis.diwan.database.pgsql {
    requires transitive org.aristonis.diwan.database;

    exports org.aristonis.diwan.database.pgsql;

    provides org.aristonis.diwan.database.jdbc.spi.JdbcDialectProvider
            with org.aristonis.diwan.database.pgsql.PostgresDialect.Provider;
}
