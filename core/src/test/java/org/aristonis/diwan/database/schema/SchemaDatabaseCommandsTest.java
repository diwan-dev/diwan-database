// --- about start ---
// desc: Tests the database commands of Schema and the hooks of SchemaGrammar.
// --- about end ---
package org.aristonis.diwan.database.schema;

import static org.aristonis.diwan.database.schema.ErrorAsserts.assertCode;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.LoggedQuery;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.schema.grammar.SchemaGrammar;
import org.aristonis.diwan.database.schema.grammar.SchemaQuery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

/** Checks the database commands of {@link Schema} and the hooks of {@link SchemaGrammar}. */
class SchemaDatabaseCommandsTest {

    /** A strategy only a test grammar lists. */
    private enum TestStrategy implements CopyStrategy {
        WAL_LOG,
        OTHER
    }

    /** A grammar with the identifier rules of the tests and nothing else. */
    private abstract static class PlainGrammar extends SchemaGrammar {
        @Override
        public int maxIdentifierLength() {
            return 63;
        }

        @Override
        public int identifierLength(String name) {
            return name.length();
        }
    }

    /** Writes recognisable SQL for the database commands; the exists query answers by name. */
    private static class DatabaseGrammar extends PlainGrammar {
        @Override
        public String compileCreateDatabase(Connection connection, String name, String template,
                CopyStrategy strategy) {
            return "make " + name + " from " + template + " by " + strategy;
        }

        @Override
        public String compileDropDatabaseIfExists(Connection connection, String name, boolean force) {
            return "select 'drop " + name + " force " + force + "'";
        }

        @Override
        public SchemaQuery compileDatabaseExists(String name) {
            String sql = "present".equals(name) ? "select 1" : "select 1 where 0";
            return new SchemaQuery(sql, Collections.emptyList());
        }

        @Override
        protected Set<CopyStrategy> extraCopyStrategies() {
            return Set.of(TestStrategy.WAL_LOG);
        }
    }

    @TempDir
    Path folder;

    private Connection db;

    @BeforeEach
    void openDatabase() {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + folder.resolve("test.db"));
        db = Connection.builder().name("sqlite").dataSource(dataSource).build();
    }

    private List<String> pretended(SchemaGrammar grammar, Consumer<Schema> work) {
        List<String> statements = new ArrayList<>();
        for (LoggedQuery query : Schema.of(db, grammar).pretend(work)) {
            statements.add(query.sql());
        }
        return statements;
    }

    @Test
    void baseGrammarRefusesEveryDatabaseCommand() {
        SchemaGrammar base = new PlainGrammar() { };

        assertCode(DiwanDatabaseErrorCode.UNSUPPORTED_BY_DRIVER, () -> base.compileCreateDatabase(db, "a", null, null));
        assertCode(DiwanDatabaseErrorCode.UNSUPPORTED_BY_DRIVER, () -> base.compileDropDatabaseIfExists(db, "a", false));
        assertCode(DiwanDatabaseErrorCode.UNSUPPORTED_BY_DRIVER, () -> base.compileDatabaseExists("a"));
        assertCode(DiwanDatabaseErrorCode.UNSUPPORTED_BY_DRIVER, () -> base.createDatabase(db, "a", null, null));
        assertCode(DiwanDatabaseErrorCode.UNSUPPORTED_BY_DRIVER, () -> base.dropDatabaseIfExists(db, "a", false));
        assertTrue(base.copyStrategies().contains(StandardCopyStrategy.FILE_COPY));
    }

    @Test
    void schemaRefusesCommandsTheGrammarDoesNotKnow() {
        Schema schema = Schema.of(db, new PlainGrammar() { });

        DiwanDatabaseException error = assertCode(DiwanDatabaseErrorCode.UNSUPPORTED_BY_DRIVER, () -> schema.createDatabase("a"));
        assertTrue(error.getMessage().startsWith("diwan.database.UNSUPPORTED_BY_DRIVER: Creating a database is not supported by"));
        assertCode(DiwanDatabaseErrorCode.UNSUPPORTED_BY_DRIVER, () -> schema.dropDatabaseIfExists("a"));
    }

    @Test
    void nullOrBlankNamesAreRefused() {
        Schema schema = Schema.of(db, new DatabaseGrammar());

        assertCode(DiwanDatabaseErrorCode.INVALID_SCHEMA_NAME, () -> schema.createDatabase(null));
        assertCode(DiwanDatabaseErrorCode.INVALID_SCHEMA_NAME, () -> schema.createDatabase(" "));
        assertCode(DiwanDatabaseErrorCode.INVALID_SCHEMA_NAME, () -> schema.createDatabase("a", " "));
        assertCode(DiwanDatabaseErrorCode.INVALID_SCHEMA_NAME, () -> schema.createDatabase("", "t", TestStrategy.WAL_LOG));
        assertCode(DiwanDatabaseErrorCode.INVALID_SCHEMA_NAME, () -> schema.dropDatabaseIfExists(null));
        assertCode(DiwanDatabaseErrorCode.INVALID_SCHEMA_NAME, () -> schema.dropDatabaseIfExists("", true));
    }

    @Test
    void pretendLogsTheCompiledStatementsAndRunsNothing() {
        List<String> statements = pretended(new DatabaseGrammar(), schema -> {
            schema.createDatabase("a");
            schema.createDatabase("b", "tpl");
            schema.createDatabase("c", "tpl", StandardCopyStrategy.FILE_COPY);
            assertFalse(schema.dropDatabaseIfExists("present"));
            schema.dropDatabaseIfExists("d", true);
        });

        assertEquals(List.of(
                "make a from null by null",
                "make b from tpl by null",
                "make c from tpl by FILE_COPY",
                "select 'drop present force false'",
                "select 'drop d force true'"), statements);
    }

    @Test
    void dropReturnsWhetherTheDatabaseExisted() {
        Schema schema = Schema.of(db, new DatabaseGrammar());

        assertTrue(schema.dropDatabaseIfExists("present"));
        assertFalse(schema.dropDatabaseIfExists("missing", true));
    }

    @Test
    void createRunsTheCompiledStatementOnTheConnection() {
        SchemaGrammar grammar = new DatabaseGrammar() {
            @Override
            public String compileCreateDatabase(Connection connection, String name, String template,
                    CopyStrategy strategy) {
                return "create table " + name + " (x integer)";
            }
        };
        Schema schema = Schema.of(db, grammar);

        schema.createDatabase("made");

        assertTrue(tableExists("made"));
    }

    @Test
    void anUnlistedStrategyIsRefusedBeforeAnySql() {
        List<String> compiled = new ArrayList<>();
        Schema schema = Schema.of(db, new DatabaseGrammar() {
            @Override
            public String compileCreateDatabase(Connection connection, String name, String template,
                    CopyStrategy strategy) {
                compiled.add(name);
                return super.compileCreateDatabase(connection, name, template, strategy);
            }
        });

        DiwanDatabaseException error = assertCode(DiwanDatabaseErrorCode.UNSUPPORTED_BY_DRIVER,
                () -> schema.createDatabase("a", "tpl", TestStrategy.OTHER));
        assertTrue(error.getMessage().contains("This database has no copy strategy OTHER"));
        assertTrue(compiled.isEmpty());
    }

    @Test
    void anUnlistedStrategyIsRefusedInPretendModeToo() {
        assertCode(DiwanDatabaseErrorCode.UNSUPPORTED_BY_DRIVER, () -> pretended(new DatabaseGrammar(),
                schema -> schema.createDatabase("a", "tpl", TestStrategy.OTHER)));
    }

    @Test
    void theNameCheckComesBeforeTheStrategyCheck() {
        Schema schema = Schema.of(db, new DatabaseGrammar());

        assertCode(DiwanDatabaseErrorCode.INVALID_SCHEMA_NAME,
                () -> schema.createDatabase(" ", "tpl", TestStrategy.OTHER));
        assertCode(DiwanDatabaseErrorCode.INVALID_SCHEMA_NAME,
                () -> schema.createDatabase("a", " ", TestStrategy.OTHER));
    }

    @Test
    void copyStrategiesAreTheStandardOnesWithoutTheUnsupportedThenTheExtras() {
        SchemaGrammar all = new PlainGrammar() {
            @Override
            protected Set<CopyStrategy> extraCopyStrategies() {
                return new LinkedHashSet<>(List.of(TestStrategy.OTHER, TestStrategy.WAL_LOG));
            }
        };
        SchemaGrammar none = new PlainGrammar() {
            @Override
            protected Set<CopyStrategy> unsupportedCopyStrategies() {
                return Set.of(StandardCopyStrategy.FILE_COPY);
            }
        };

        assertEquals(List.of(StandardCopyStrategy.FILE_COPY, TestStrategy.OTHER, TestStrategy.WAL_LOG),
                new ArrayList<>(all.copyStrategies()));
        assertTrue(none.copyStrategies().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> all.copyStrategies().clear());
    }

    private boolean tableExists(String name) {
        return !db.select("select 1 from sqlite_master where name = ?", List.of(name)).isEmpty();
    }
}
