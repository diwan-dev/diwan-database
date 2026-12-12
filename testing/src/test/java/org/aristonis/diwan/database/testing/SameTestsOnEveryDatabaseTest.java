// --- about start ---
// desc: Tests that one test class runs unchanged on SQLite and PostgreSQL and only its setup
//   differs.
// outline: SameTestsOnEveryDatabaseTest, Setup, SameTests
// --- about end ---
package org.aristonis.diwan.database.testing;

import java.nio.file.Path;
import java.util.Map;
import java.util.function.Supplier;
import org.aristonis.diwan.database.pgsql.PostgresSchema;
import org.aristonis.diwan.database.pgsql.fixtures.PostgresServer;
import org.aristonis.diwan.database.query.QueryFactory;
import org.aristonis.diwan.database.sqlite.SQLiteQuery;
import org.aristonis.diwan.database.sqlite.SQLiteSchema;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;
import org.junit.platform.testkit.engine.EngineExecutionResults;
import org.sqlite.SQLiteDataSource;

/**
 * The same fixture class, {@link SameTests}, runs once per database. Only the extension that
 * {@link Setup} hands to it differs: no line of the fixture names a database.
 */
class SameTestsOnEveryDatabaseTest {

    private static final int FIXTURE_TESTS = 2;

    @TempDir
    Path folder;

    @AfterEach
    void clearSetup() {
        Setup.extension = null;
    }

    @Test
    void theSameTestsPassOnSqliteTemplateMode() {
        SQLiteDataSource root = new SQLiteDataSource();
        root.setUrl("jdbc:sqlite:" + folder.resolve("root.db"));
        Setup.extension = () -> RefreshDatabase.template(root, Fixtures::fileManager, SQLiteSchema::of,
                Fixtures.base()).directory(folder.resolve("templates"));

        EngineExecutionResults results = KitRun.run(SameTests.class);

        results.testEvents().assertStatistics(stats -> stats.started(FIXTURE_TESTS)
                .succeeded(FIXTURE_TESTS));
    }

    @Test
    void theSameTestsPassOnSqliteTruncateMode() {
        org.aristonis.diwan.database.Connection connection = Fixtures.sqlite("same-tests-truncate");
        Setup.extension = () -> RefreshDatabase.truncate(() -> SQLiteQuery.of(connection), SQLiteSchema::of,
                Fixtures.base());

        EngineExecutionResults results = KitRun.run(SameTests.class);

        results.testEvents().assertStatistics(stats -> stats.started(FIXTURE_TESTS)
                .succeeded(FIXTURE_TESTS));
    }

    // PostgresServer.dataSource skips the test when the binaries are missing, and fails it under
    // DIWAN_PG_REQUIRED, the same gate the other PostgreSQL kit tests use.
    @Test
    void theSameTestsPassOnPostgresTemplateMode() {
        javax.sql.DataSource root = PostgresServer.dataSource("postgres");
        Setup.extension = () -> RefreshDatabase.template(root, PostgresTemplateFixtures::manager,
                PostgresSchema::of, Fixtures.base());

        EngineExecutionResults results = KitRun.run(SameTests.class);

        results.testEvents().assertStatistics(stats -> stats.started(FIXTURE_TESTS)
                .succeeded(FIXTURE_TESTS));
    }

    /** The one place the runs differ: the extension the fixture registers. */
    static final class Setup {
        static volatile Supplier<RefreshDatabase> extension;

        private Setup() {
        }
    }

    /** A fixture: writes a row, then checks that the next test starts with an empty table. */
    @EnabledIf("org.aristonis.diwan.database.testing.KitRun#isActive")
    @TestMethodOrder(MethodOrderer.MethodName.class)
    static class SameTests {
        @RegisterExtension
        final RefreshDatabase db = Setup.extension.get();

        @Test
        void a1WritesARow(QueryFactory query, DatabaseAssertions assertions) {
            query.table("users").insert(Map.of("name", "ann"));

            assertions.assertHas("users", Map.of("name", "ann"));
            assertions.assertCount("users", 1);
        }

        @Test
        void a2SeesACleanTable(DatabaseAssertions assertions) {
            assertions.assertEmpty("users");
        }
    }
}
