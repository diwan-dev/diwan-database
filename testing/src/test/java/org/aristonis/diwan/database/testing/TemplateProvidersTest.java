// --- about start ---
// desc: Tests how the kit core picks the one template engine provider that supports a database.
// outline: TemplateProvidersTest, StubA, StubB, InMemory
// --- about end ---
package org.aristonis.diwan.database.testing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;
import java.util.Set;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.schema.Schema;
import org.aristonis.diwan.database.schema.grammar.SchemaGrammar;
import org.aristonis.diwan.database.sqlite.SQLiteSchema;
import org.aristonis.diwan.database.testing.pgsql.PostgresTemplateCopiesProvider;
import org.aristonis.diwan.database.testing.spi.TemplateCopies;
import org.aristonis.diwan.database.testing.spi.TemplateCopiesProvider;
import org.aristonis.diwan.database.testing.spi.TemplateRequest;
import org.aristonis.diwan.database.testing.sqlite.SQLiteTemplateCopiesProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.testkit.engine.EngineExecutionResults;
import org.sqlite.SQLiteDataSource;

/** The kit core picks exactly one provider by the driver name of the root connection. */
class TemplateProvidersTest {

    @TempDir
    Path folder;

    @Test
    void theProviderThatSupportsTheDriverIsPicked() {
        TemplateCopiesProvider sqlite = new StubA("sqlite");
        TemplateCopiesProvider pgsql = new StubB("pgsql");

        TemplateCopiesProvider picked = TemplateProviders.pick("pgsql", Arrays.asList(sqlite, pgsql));

        assertSame(pgsql, picked);
    }

    @Test
    void theDriverNameIsComparedExactly() {
        List<TemplateCopiesProvider> providers = Collections.singletonList(new StubA("pgsql"));

        DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                () -> TemplateProviders.pick("PGSQL", providers));

        assertEquals(TestingErrorCode.TEMPLATE_DRIVER_UNSUPPORTED, error.errorCode());
    }

    @Test
    void noProviderForTheDriverIsRefusedWithTheDriverName() {
        List<TemplateCopiesProvider> providers = Collections.singletonList(new StubA("sqlite"));

        DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                () -> TemplateProviders.pick("other", providers));

        assertEquals(TestingErrorCode.TEMPLATE_DRIVER_UNSUPPORTED, error.errorCode());
        assertEquals("other", error.context().get("driver"));
        assertTrue(error.getMessage().contains("No template engine for the database 'other'"),
                error.getMessage());
    }

    @Test
    void twoProvidersForOneDriverAreAConflictNamingBoth() {
        List<TemplateCopiesProvider> providers = Arrays.asList(new StubB("sqlite"), new StubA("sqlite"));

        DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                () -> TemplateProviders.pick("sqlite", providers));

        assertEquals(TestingErrorCode.TEMPLATE_PROVIDER_CONFLICT, error.errorCode());
        assertEquals("sqlite", error.context().get("driver"));
        assertEquals(StubA.class.getName() + ", " + StubB.class.getName(), error.context().get("providers"));
    }

    @Test
    void aProviderThatCannotBeLoadedFailsWithItsName() {
        Iterable<TemplateCopiesProvider> broken = () -> new Iterator<TemplateCopiesProvider>() {
            @Override
            public boolean hasNext() {
                throw new ServiceConfigurationError(TemplateCopiesProvider.class.getName() + ": Provider x.Y not found");
            }

            @Override
            public TemplateCopiesProvider next() {
                throw new IllegalStateException("unreachable");
            }
        };

        DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                () -> TemplateProviders.load(broken));

        assertEquals(TestingErrorCode.TEMPLATE_PROVIDER_FAILED, error.errorCode());
        assertTrue(String.valueOf(error.context().get("provider")).contains("Provider x.Y not found"),
                String.valueOf(error.context()));
        assertInstanceOf(ServiceConfigurationError.class, error.getCause());
    }

    @Test
    void theServiceLoaderFindsExactlyTheTwoBuiltInProviders() {
        Set<Class<?>> found = new HashSet<>();

        for (TemplateCopiesProvider provider : ServiceLoader.load(TemplateCopiesProvider.class,
                TemplateCopiesProvider.class.getClassLoader())) {
            found.add(provider.getClass());
        }

        assertEquals(new HashSet<Class<?>>(Arrays.asList(SQLiteTemplateCopiesProvider.class,
                PostgresTemplateCopiesProvider.class)), found);
    }

    @Test
    void aDriverNoProviderSupportsIsRefusedByChoose() {
        SQLiteDataSource root = sqlite("other-driver.db");
        TemplateSettings settings = TemplateSettings.of(root, Fixtures::fileManager,
                connection -> Schema.of(connection, new OtherGrammar()), Fixtures.base());
        RunConnection run = RunConnection.open(root);

        try {
            DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                    () -> TemplateProviders.choose(settings, run));

            assertEquals(TestingErrorCode.TEMPLATE_DRIVER_UNSUPPORTED, error.errorCode());
            assertEquals("other", error.context().get("driver"));
        } finally {
            run.close();
        }
    }

    @Test
    void chooseGivesTheSqliteEngineForASqliteRoot() {
        SQLiteDataSource root = sqlite("sqlite-root.db");
        TemplateSettings settings = TemplateSettings.of(root, Fixtures::fileManager, SQLiteSchema::of,
                Fixtures.base()).withDirectory(folder);
        RunConnection run = RunConnection.open(root);

        try (TemplateCopies copies = TemplateProviders.choose(settings, run)) {
            assertEquals("SQLiteFileTemplateCopies", copies.getClass().getSimpleName());
        } finally {
            run.close();
        }
    }

    @Test
    void theExtensionFailsBeforeTheFirstTestOnAnInMemorySqliteRoot() {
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

    /** A grammar of a database no provider supports. */
    private static final class OtherGrammar extends SchemaGrammar {
        @Override
        public String driverName() {
            return "other";
        }

        @Override
        public int maxIdentifierLength() {
            return 63;
        }

        @Override
        public int identifierLength(String name) {
            return name.length();
        }
    }

    /** A provider that supports one driver name; the first of two distinct classes. */
    private static final class StubA implements TemplateCopiesProvider {
        private final String driver;

        StubA(String driver) {
            this.driver = driver;
        }

        @Override
        public boolean supports(String driverName) {
            return driver.equals(driverName);
        }

        @Override
        public TemplateCopies create(TemplateRequest request) {
            throw new UnsupportedOperationException("not used");
        }
    }

    /** A provider that supports one driver name; the second of two distinct classes. */
    private static final class StubB implements TemplateCopiesProvider {
        private final String driver;

        StubB(String driver) {
            this.driver = driver;
        }

        @Override
        public boolean supports(String driverName) {
            return driver.equals(driverName);
        }

        @Override
        public TemplateCopies create(TemplateRequest request) {
            throw new UnsupportedOperationException("not used");
        }
    }

    /** A fixture: SQLite template mode without a directory. */
    @EnabledIf("org.aristonis.diwan.database.testing.KitRun#isActive")
    static class InMemory {
        @RegisterExtension
        static final RefreshDatabase DB = RefreshDatabase.template(memory(), Fixtures::fileManager,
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
