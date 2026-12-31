// --- about start ---
// desc: Tests that no core class outside migrations and seeding names them, so they can move out.
// outline: noFileOutsideTheAreaNamesIt, coreCodeEnumHoldsNoMigrationCode
// --- about end ---
package org.aristonis.diwan.database;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.aristonis.diwan.database.migrations.MigrationErrorCode;
import org.junit.jupiter.api.Test;

/**
 * Keeps the migrations and seeding packages one-way: the rest of core never names them, so a later
 * module split costs users only a dependency.
 */
class MigrationsBoundaryTest {

    private static final Path MAIN = Paths.get("src", "main", "java");
    private static final String BASE = "org/aristonis/diwan/database/";
    private static final List<String> AREA_FOLDERS = List.of(BASE + "migrations/", BASE + "seeding/");
    private static final List<String> AREA_PACKAGES = List.of(
            "org.aristonis.diwan.database.migrations", "org.aristonis.diwan.database.seeding");

    @Test
    void noFileOutsideTheAreaNamesIt() throws IOException {
        // A class outside the area can reach an area class only by import or full name, both of which
        // spell the package, so the package names are enough.
        List<String> offenders = new ArrayList<>();
        for (Path file : outsideFiles()) {
            String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            if (AREA_PACKAGES.stream().anyMatch(text::contains)) {
                offenders.add(MAIN.relativize(file).toString());
            }
        }
        assertEquals(List.of(), offenders);
    }

    @Test
    void coreCodeEnumHoldsNoMigrationCode() throws IOException {
        Path enumFile = MAIN.resolve(BASE + "exception/DiwanDatabaseErrorCode.java");
        String text = new String(Files.readAllBytes(enumFile), StandardCharsets.UTF_8);
        List<String> found = new ArrayList<>();
        for (MigrationErrorCode code : MigrationErrorCode.values()) {
            if (Pattern.compile("\\b" + code.name() + "\\b").matcher(text).find()) {
                found.add(code.name());
            }
        }
        assertEquals(List.of(), found);
    }

    private static List<Path> outsideFiles() throws IOException {
        try (Stream<Path> files = Files.walk(MAIN)) {
            return files.filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> !p.getFileName().toString().equals("module-info.java"))
                    .filter(p -> AREA_FOLDERS.stream().noneMatch(f -> p.toString().replace('\\', '/').contains(f)))
                    .collect(Collectors.toList());
        }
    }
}
