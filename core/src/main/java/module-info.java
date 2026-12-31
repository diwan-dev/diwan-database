// --- about start ---
// desc: Declares the diwan-database core module, its exports and the modules it requires.
// --- about end ---
/**
 * Diwan Database core: the connection, its driver interface, the JDBC adapter, migrations, the
 * schema builder and the query builder.
 *
 * <p>The {@code internal} packages are not part of the API. Only {@code exception.internal} is
 * exported, so the driver modules of this library share one set of error factories. The collection
 * types ({@code org.aristonis.diwan.collection}) come from the diwan-collections module, which this
 * module requires transitively. The contract types (such as {@code Arrayable}) come from the
 * {@code org.aristonis.diwan.contracts} module, which this module also requires transitively.
 */
module org.aristonis.diwan.database {
    requires transitive java.sql;
    requires transitive org.aristonis.diwan.collection;
    requires transitive org.aristonis.diwan.contracts;

    exports org.aristonis.diwan.database;
    exports org.aristonis.diwan.database.config;
    exports org.aristonis.diwan.database.driver;
    exports org.aristonis.diwan.database.event;
    exports org.aristonis.diwan.database.exception;
    exports org.aristonis.diwan.database.exception.internal;
    exports org.aristonis.diwan.database.jdbc;
    exports org.aristonis.diwan.database.jdbc.spi;
    exports org.aristonis.diwan.database.manager;
    exports org.aristonis.diwan.database.migrations;
    exports org.aristonis.diwan.database.migrations.event;
    exports org.aristonis.diwan.database.query;
    exports org.aristonis.diwan.database.schema;
    exports org.aristonis.diwan.database.schema.grammar;
    exports org.aristonis.diwan.database.seeding;
    exports org.aristonis.diwan.database.support;
    exports org.aristonis.diwan.database.values;

    uses org.aristonis.diwan.database.jdbc.spi.JdbcDialectProvider;
}
