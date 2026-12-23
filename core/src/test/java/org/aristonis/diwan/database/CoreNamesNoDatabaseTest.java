// --- about start ---
// desc: Tests that core main code imports no module package and names no database in a literal.
// outline: noCoreFileImportsAModulePackage, noStringLiteralNamesADatabase,
//   literalsSkipCommentsAndKeepSlashes, theExemptFilesExist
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
import org.aristonis.diwan.database.internal.AsciiCase;
import org.junit.jupiter.api.Test;

/**
 * Keeps core free of the databases and modules built on it: core code imports no module package and
 * names no database in a string literal, so a new database needs no core edit.
 */
class CoreNamesNoDatabaseTest {

    private static final Path MAIN = Paths.get("src", "main", "java");
    private static final String ROOT = "org.aristonis.diwan.database.";
    private static final Pattern MODULE_IMPORT = Pattern.compile(
            "^\\s*import\\s+(static\\s+)?" + Pattern.quote(ROOT)
                    + "(sqlite|pgsql|android|eloquent|testing)(\\.|;)");
    private static final List<String> DATABASE_NAMES =
            List.of("sqlite", "postgres", "pgsql", "mysql", "mariadb", "android", "xerial");
    // The missing-module hint: it fires exactly when a database's own module is absent, so it
    // has to name the database from inside core.
    private static final List<String> HINT_FILES = List.of(
            "org/aristonis/diwan/database/jdbc/spi/JdbcDialects.java",
            "org/aristonis/diwan/database/jdbc/spi/SqlStates.java");
    // The one config file of the package lists a connection per shipped database, with its keys and
    // defaults. No core code reads those names, so a new database still needs no change in the logic.
    private static final List<String> CONFIG_FILES = List.of(
            "org/aristonis/diwan/database/config/DatabaseConfigFile.java");

    /** A string literal's text and the line it starts on. */
    private static final class Literal {
        private final int line;
        private final String text;

        private Literal(int line, String text) {
            this.line = line;
            this.text = text;
        }
    }

    @Test
    void theExemptFilesExist() {
        List<String> missing = exemptFiles().filter(h -> !Files.isRegularFile(MAIN.resolve(h)))
                .collect(Collectors.toList());

        assertEquals(List.of(), missing);
    }

    @Test
    void noCoreFileImportsAModulePackage() throws IOException {
        List<String> offenders = new ArrayList<>();
        for (Path file : coreFiles()) {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            for (int i = 0; i < lines.size(); i++) {
                if (MODULE_IMPORT.matcher(lines.get(i)).find()) {
                    offenders.add(label(file, i + 1));
                }
            }
        }
        assertEquals(List.of(), offenders);
    }

    @Test
    void noStringLiteralNamesADatabase() throws IOException {
        List<String> offenders = new ArrayList<>();
        for (Path file : coreFiles()) {
            if (exemptFiles().anyMatch(h -> file.toString().replace('\\', '/').endsWith(h))) {
                continue;
            }
            String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            for (Literal literal : literals(text)) {
                String folded = AsciiCase.lower(literal.text);
                if (DATABASE_NAMES.stream().anyMatch(folded::contains)) {
                    offenders.add(label(file, literal.line));
                }
            }
        }
        assertEquals(List.of(), offenders);
    }

    @Test
    void literalsSkipCommentsAndKeepSlashes() {
        String source = "// \"sqlite\" in a line comment\n"
                + "/* \"mysql\" in a block\n comment */\n"
                + "String a = \"jdbc:sqlite://x\"; // \"tail\"\n"
                + "char q = '\"'; String b = \"say \\\"pgsql\\\"\";\n";
        List<String> found = literals(source).stream()
                .map(l -> l.line + ":" + l.text).collect(Collectors.toList());
        assertEquals(List.of("4:jdbc:sqlite://x", "5:say \\\"pgsql\\\""), found);
    }

    private static Stream<String> exemptFiles() {
        return Stream.concat(HINT_FILES.stream(), CONFIG_FILES.stream());
    }

    private static String label(Path file, int line) {
        return MAIN.relativize(file).toString().replace('\\', '/') + ":" + line;
    }

    private static List<Path> coreFiles() throws IOException {
        try (Stream<Path> files = Files.walk(MAIN)) {
            return files.filter(p -> p.toString().endsWith(".java")).sorted().collect(Collectors.toList());
        }
    }

    /** Returns the string literals of Java source, skipping comments and character literals. */
    private static List<Literal> literals(String src) {
        List<Literal> result = new ArrayList<>();
        int line = 1;
        int i = 0;
        int n = src.length();
        while (i < n) {
            char c = src.charAt(i);
            if (c == '\n') {
                line++;
                i++;
            } else if (src.startsWith("//", i)) {
                while (i < n && src.charAt(i) != '\n') {
                    i++;
                }
            } else if (src.startsWith("/*", i)) {
                int end = src.indexOf("*/", i + 2);
                int stop = end < 0 ? n : end + 2;
                line += countNewlines(src, i, stop);
                i = stop;
            } else if (src.startsWith("\"\"\"", i)) {
                int end = textBlockEnd(src, i + 3);
                result.add(new Literal(line, src.substring(i + 3, end)));
                line += countNewlines(src, i, end);
                i = Math.min(n, end + 3);
            } else if (c == '"' || c == '\'') {
                int end = quoteEnd(src, i + 1, c);
                if (c == '"') {
                    result.add(new Literal(line, src.substring(i + 1, end)));
                }
                i = Math.min(n, end + 1);
            } else {
                i++;
            }
        }
        return result;
    }

    /** Returns the index of the closing quote, or the end of the line when it is missing. */
    private static int quoteEnd(String src, int from, char quote) {
        int i = from;
        while (i < src.length() && src.charAt(i) != quote && src.charAt(i) != '\n') {
            i += src.charAt(i) == '\\' ? 2 : 1;
        }
        return Math.min(i, src.length());
    }

    private static int textBlockEnd(String src, int from) {
        int i = from;
        while (i < src.length() && !src.startsWith("\"\"\"", i)) {
            i += src.charAt(i) == '\\' ? 2 : 1;
        }
        return Math.min(i, src.length());
    }

    private static int countNewlines(String src, int from, int to) {
        int count = 0;
        for (int i = from; i < to && i < src.length(); i++) {
            if (src.charAt(i) == '\n') {
                count++;
            }
        }
        return count;
    }
}
