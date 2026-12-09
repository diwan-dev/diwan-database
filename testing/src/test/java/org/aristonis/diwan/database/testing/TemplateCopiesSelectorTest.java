// --- about start ---
// desc: Tests the refusals of template mode that need no copy engine.
// --- about end ---
package org.aristonis.diwan.database.testing;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.pgsql.PostgresSchema;
import org.aristonis.diwan.database.schema.Schema;
import org.aristonis.diwan.database.schema.grammar.SchemaGrammar;
import org.aristonis.diwan.database.pgsql.fixtures.PostgresServer;
import org.aristonis.diwan.database.sqlite.SQLiteSchema;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.testkit.engine.EngineExecutionResults;
import org.postgresql.ds.PGSimpleDataSource;
import org.sqlite.SQLiteDataSource;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** The refusals of template mode that do not need a copy engine. */
class TemplateCopiesSelectorTest {

    @TempDir
    Path folder;

    @Test
    void sqliteWithoutADirectoryIsRefusedAsInMemory() {
        SQLiteDataSource root = sqlite("memory-refused.db");
        TemplateSettings settings = TemplateSettings.of(root, FakeCopies::manager, SQLiteSchema::of, Fixtures.base());
        RunConnection run = RunConnection.open(root);

        try {
            DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                    () -> TemplateCopiesSelector.choose(settings, run));
            assertEquals(DiwanDatabaseErrorCode.TEMPLATE_DIRECTORY_REQUIRED, error.errorCode());

            assertTrue(error.getMessage().contains("in-memory SQLite"), error.getMessage());
            assertTrue(error.getMessage().contains("directory(Path)"), error.getMessage());
        } finally {
            run.close();
        }
    }

    @Test
    void aDirectoryForPostgresIsRefused() {
        PGSimpleDataSource root = PostgresServer.dataSource("postgres");
        TemplateSettings settings = TemplateSettings.of(root, PostgresTemplateFixtures::manager,
                PostgresSchema::of, Fixtures.base()).withDirectory(folder);
        RunConnection run = RunConnection.open(root);

        try {
            DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                    () -> TemplateCopiesSelector.choose(settings, run));
            assertEquals(DiwanDatabaseErrorCode.OPTION_NOT_APPLICABLE, error.errorCode());

            assertTrue(error.getMessage().contains("directory() applies to SQLite template mode"),
                    error.getMessage());
        } finally {
            run.close();
        }
    }

    @Test
    void aDriverThatIsNeitherPostgresNorSqliteIsRefused() {
        SQLiteDataSource root = sqlite("other-driver.db");
        TemplateSettings settings = TemplateSettings.of(root, FakeCopies::manager,
                connection -> Schema.of(connection, new SchemaGrammar() {
                    @Override
                    public String driverName() {
                        return "other";
                    }
                }), Fixtures.base());
        RunConnection run = RunConnection.open(root);

        try {
            DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                    () -> TemplateCopiesSelector.choose(settings, run));

            assertEquals(DiwanDatabaseErrorCode.TEMPLATE_DRIVER_UNSUPPORTED, error.errorCode());
            assertEquals("other", error.context().get("driver"));
        } finally {
            run.close();
        }
    }

    @Test
    void aTemplateDirectoryThatIsAFileFailsThePreparation() throws IOException {
        Path notADirectory = Files.createFile(folder.resolve("occupied"));
        SQLiteDataSource root = sqlite("file-directory.db");
        TemplateSettings settings = TemplateSettings.of(root, FakeCopies::manager, SQLiteSchema::of, Fixtures.base())
                .withDirectory(notADirectory);
        RunConnection run = RunConnection.open(root);

        try {
            TemplateCopies copies = TemplateCopiesSelector.choose(settings, run);

            DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                    () -> copies.prepare(name -> null, connection -> { }));

            assertEquals(DiwanDatabaseErrorCode.TEMPLATE_FILE_FAILED, error.errorCode());
            assertTrue(error.getMessage().contains("cannot create the directory"), error.getMessage());
        } finally {
            run.close();
        }
    }

    @Test
    void theExtensionFailsBeforeTheFirstTest() {
        EngineExecutionResults results = KitRun.run(InMemory.class);

        results.testEvents().assertStatistics(stats -> stats.started(0));
        boolean isRefused = results.containerEvents().failed().stream()
                .map(event -> event.getPayload(TestExecutionResult.class).flatMap(TestExecutionResult::getThrowable))
                .anyMatch(failure -> failure.isPresent() && String.valueOf(failure.get().getMessage())
                        .contains("in-memory SQLite"));
        assertTrue(isRefused);
    }

    private SQLiteDataSource sqlite(String file) {
        SQLiteDataSource root = new SQLiteDataSource();
        root.setUrl("jdbc:sqlite:" + folder.resolve(file));
        return root;
    }

    /** A fixture: SQLite template mode without a directory. */
    @EnabledIf("org.aristonis.diwan.database.testing.KitRun#isActive")
    static class InMemory {
        @RegisterExtension
        static final RefreshDatabase DB = RefreshDatabase.template(memory(), FakeCopies::manager,
                SQLiteSchema::of, Fixtures.base());

        private static SQLiteDataSource memory() {
            SQLiteDataSource root = new SQLiteDataSource();
            root.setUrl("jdbc:sqlite::memory:");
            return root;
        }

        @Test
        void neverRuns() {
            throw new AssertionError("The test body must not run when the target is refused");
        }
    }
}
