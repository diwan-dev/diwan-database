// --- about start ---
// desc: Tests that model-layer exceptions sit in the exception package under a Diwan root.
// --- about end ---
package org.aristonis.diwan.database.eloquent.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.aristonis.diwan.database.exception.DiwanDatabaseDriverException;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.Test;

/** Every model-layer exception lives in this package, and every one shares a Diwan root. */
class ExceptionLayoutTest {

    private static final Path MAIN = Paths.get("src/main/java");
    private static final Path PACKAGE_DIR =
            MAIN.resolve(Paths.get("org", "aristonis", "diwan", "database", "eloquent", "exception"));
    private static final String PACKAGE = "org.aristonis.diwan.database.eloquent.exception";

    @Test
    void everyExceptionIsInTheExceptionPackage() throws IOException {
        try (Stream<Path> files = Files.walk(MAIN)) {
            List<String> outside = files
                    .filter(p -> p.getFileName().toString().endsWith("Exception.java"))
                    .filter(p -> !p.getParent().endsWith(Paths.get("eloquent", "exception")))
                    .map(Path::toString)
                    .collect(Collectors.toList());
            assertEquals(new ArrayList<String>(), outside);
        }
    }

    @Test
    void everyPublicExceptionExtendsARoot() throws IOException, ClassNotFoundException {
        List<Class<?>> types = publicExceptionClasses();
        assertFalse(types.isEmpty());
        for (Class<?> type : types) {
            boolean hasRoot = DiwanDatabaseException.class.isAssignableFrom(type)
                    || DiwanDatabaseDriverException.class.isAssignableFrom(type);
            assertTrue(hasRoot, type.getName());
            assertFalse(IllegalArgumentException.class.isAssignableFrom(type), type.getName());
            assertFalse(IllegalStateException.class.isAssignableFrom(type), type.getName());
        }
    }

    private static List<Class<?>> publicExceptionClasses() throws IOException, ClassNotFoundException {
        List<Class<?>> types = new ArrayList<>();
        try (Stream<Path> files = Files.list(PACKAGE_DIR)) {
            List<String> names = files
                    .map(p -> p.getFileName().toString())
                    .filter(n -> n.endsWith("Exception.java"))
                    .map(n -> n.substring(0, n.length() - ".java".length()))
                    .collect(Collectors.toList());
            for (String name : names) {
                Class<?> type = Class.forName(PACKAGE + "." + name);
                if (Modifier.isPublic(type.getModifiers())) {
                    types.add(type);
                }
            }
        }
        return types;
    }
}
