// --- about start ---
// desc: Tests the SQLite template engine provider: the driver it supports and its directory rule.
// outline: SQLiteTemplateCopiesProviderTest
// --- about end ---
package org.aristonis.diwan.database.testing.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.sqlite.SQLiteSchema;
import org.aristonis.diwan.database.testing.Fixtures;
import org.aristonis.diwan.database.testing.KitRoots;
import org.aristonis.diwan.database.testing.TestingErrorCode;
import org.aristonis.diwan.database.testing.spi.TemplateCopies;
import org.aristonis.diwan.database.testing.spi.TemplateName;
import org.aristonis.diwan.database.testing.spi.TemplateRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

/** The SQLite provider supports only {@code sqlite} and needs a directory. */
class SQLiteTemplateCopiesProviderTest {

    private final SQLiteTemplateCopiesProvider provider = new SQLiteTemplateCopiesProvider();

    @TempDir
    Path folder;

    @Test
    void itSupportsOnlyTheExactDriverName() {
        assertTrue(provider.supports("sqlite"));
        assertFalse(provider.supports("SQLite"));
        assertFalse(provider.supports("pgsql"));
    }

    @Test
    void aRequestWithoutADirectoryIsRefusedAsInMemory() {
        try (KitRoots.Root root = KitRoots.open(source("memory-refused.db"))) {
            TemplateRequest request = request(root, Optional.empty());

            DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                    () -> provider.create(request));

            assertEquals(TestingErrorCode.TEMPLATE_DIRECTORY_REQUIRED, error.errorCode());
            assertTrue(error.getMessage().contains("in-memory SQLite"), error.getMessage());
            assertTrue(error.getMessage().contains("directory(Path)"), error.getMessage());
        }
    }

    @Test
    void aRequestWithADirectoryGivesFileCopies() {
        try (KitRoots.Root root = KitRoots.open(source("with-directory.db"))) {
            try (TemplateCopies copies = provider.create(request(root, Optional.of(folder)))) {
                assertEquals(SQLiteFileTemplateCopies.class, copies.getClass());
            }
        }
    }

    @Test
    void aTemplateDirectoryThatIsAFileFailsThePreparation() throws IOException {
        Path notADirectory = Files.createFile(folder.resolve("occupied"));
        try (KitRoots.Root root = KitRoots.open(source("file-directory.db"))) {
            try (TemplateCopies copies = provider.create(request(root, Optional.of(notADirectory)))) {
                DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                        () -> copies.prepare(name -> null, connection -> { }));

                assertEquals(TestingErrorCode.TEMPLATE_FILE_FAILED, error.errorCode());
                assertTrue(error.getMessage().contains("cannot create the directory"), error.getMessage());
            }
        }
    }

    private TemplateRequest request(KitRoots.Root root, Optional<Path> directory) {
        return new TemplateRequest(TemplateName.of(Fixtures.base()), root.connection(), SQLiteSchema::of,
                Optional.empty(), directory, false);
    }

    private SQLiteDataSource source(String file) {
        SQLiteDataSource source = new SQLiteDataSource();
        source.setUrl("jdbc:sqlite:" + folder.resolve(file));
        return source;
    }
}
