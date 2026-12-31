// --- about start ---
// desc: Tests that migrations run in String order of their names, not in numeric order.
// --- about end ---
package org.aristonis.diwan.database.migrations;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.schema.Schema;
import org.aristonis.diwan.database.sqlite.SQLiteSchema;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

class MigratorOrderTest {

    private static final String SUPPLEMENTARY_NAME = "m_" + new String(Character.toChars(0x1F600));

    @TempDir
    Path folder;

    private Schema schema() {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + folder.resolve("order.db"));
        return SQLiteSchema.of(Connection.builder().name("main").dataSource(dataSource).build());
    }

    private static Migration recording(String name, List<String> ran) {
        return new Migration() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public void up(Schema schema) {
                ran.add(name);
            }
        };
    }

    @Test
    void migrationsRunInStringOrderOfTheirNames() {
        List<String> ran = new ArrayList<>();
        Migrator migrator = Migrator.builder(schema())
                .add(recording("m_10", ran)).add(recording(SUPPLEMENTARY_NAME, ran))
                .add(recording("m_2", ran)).add(recording("m_1", ran)).add(recording("m_0", ran)).build();

        migrator.run();

        assertEquals(Arrays.asList("m_0", "m_1", "m_10", "m_2", SUPPLEMENTARY_NAME), ran);
    }
}
