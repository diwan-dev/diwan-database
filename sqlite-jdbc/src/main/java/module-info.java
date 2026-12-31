// --- about start ---
// desc: Declares the module of the SQLite connector and dialect for the JVM over the xerial JDBC
//   driver.
// --- about end ---
/**
 * Diwan Database SQLite on the JVM: the SQLite connector and the SQLite dialect over the xerial JDBC
 * driver. The dialect is announced to the registry of core as a {@code JdbcDialectProvider} service.
 */
module org.aristonis.diwan.database.sqlite.jdbc {
    requires transitive org.aristonis.diwan.database.sqlite;
    requires static org.xerial.sqlitejdbc;

    exports org.aristonis.diwan.database.sqlite.jdbc;

    provides org.aristonis.diwan.database.jdbc.spi.JdbcDialectProvider
            with org.aristonis.diwan.database.sqlite.jdbc.XerialDialect.Provider;
}
