// --- about start ---
// desc: Tests the PostgreSQL template engine provider: the driver it supports and its ignored
//   directory.
// outline: PostgresTemplateCopiesProviderTest
// --- about end ---
package org.aristonis.diwan.database.testing.pgsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.Optional;
import org.aristonis.diwan.database.pgsql.PostgresSchema;
import org.aristonis.diwan.database.pgsql.fixtures.PostgresServer;
import org.aristonis.diwan.database.testing.Fixtures;
import org.aristonis.diwan.database.testing.KitRoots;
import org.aristonis.diwan.database.testing.spi.TemplateCopies;
import org.aristonis.diwan.database.testing.spi.TemplateName;
import org.aristonis.diwan.database.testing.spi.TemplateRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The PostgreSQL provider supports only {@code pgsql} and ignores the directory. */
class PostgresTemplateCopiesProviderTest {

    private final PostgresTemplateCopiesProvider provider = new PostgresTemplateCopiesProvider();

    @TempDir
    Path folder;

    @Test
    void itSupportsOnlyTheExactDriverName() {
        assertTrue(provider.supports("pgsql"));
        assertFalse(provider.supports("PGSQL"));
        assertFalse(provider.supports("sqlite"));
    }

    // The data source skips the test when the PostgreSQL binaries are missing, as in the other kit tests.
    @Test
    void aDirectoryInTheRequestIsIgnored() {
        try (KitRoots.Root root = KitRoots.open(PostgresServer.dataSource("postgres"))) {
            TemplateRequest request = new TemplateRequest(TemplateName.of(Fixtures.base()), root.connection(),
                    PostgresSchema::of, Optional.empty(), Optional.of(folder), false);

            try (TemplateCopies copies = provider.create(request)) {
                assertEquals(PostgresTemplateCopies.class, copies.getClass());
            }
        }
    }
}
