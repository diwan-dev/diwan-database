// --- about start ---
// desc: Tests the source over a copied config map: the contract rules, and the stored nulls,
//   maps, lists and native values the contract kit cannot build.
// outline: TreeConfigSourceTest
// --- about end ---
package org.aristonis.diwan.database.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.aristonis.diwan.contracts.config.ConfigKeys;
import org.aristonis.diwan.contracts.config.ConfigSource;
import org.aristonis.diwan.contracts.config.ConfigValues;
import org.aristonis.diwan.contracts.config.DiwanContractsConfigException;
import org.aristonis.diwan.contracts.error.DiwanContractsErrorCode;
import org.aristonis.diwan.contracts.testing.ContractCheck;
import org.aristonis.diwan.contracts.testing.config.ConfigSourceContract;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.parallel.Isolated;

// Isolated because one check of the contract kit sets the JVM default locale.
@Isolated
class TreeConfigSourceTest {

    private enum Mode {
        FAST;

        @Override
        public String toString() {
            return "quick";
        }
    }

    private static ConfigSource source(Map<String, ?> tree) {
        return new TreeConfigSource(ConfigValues.copyTree(tree), "");
    }

    @SuppressWarnings("unchecked")
    private static ConfigSource fromFlatKeys(Map<String, String> flat) {
        Map<String, Object> root = new LinkedHashMap<>();
        new TreeMap<>(flat).forEach((key, value) -> {
            List<String> segments = ConfigKeys.segments(key);
            Map<String, Object> branch = root;
            for (String segment : segments.subList(0, segments.size() - 1)) {
                if (!(branch.get(segment) instanceof Map)) {
                    branch.put(segment, new LinkedHashMap<String, Object>());
                }
                branch = (Map<String, Object>) branch.get(segment);
            }
            branch.put(segments.get(segments.size() - 1), value);
        });
        return source(root);
    }

    private static void assertRefused(DiwanContractsErrorCode code, Runnable read) {
        DiwanContractsConfigException error =
                assertThrows(DiwanContractsConfigException.class, read::run);

        assertEquals(code, error.errorCode());
    }

    @TestFactory
    Stream<DynamicTest> passesTheSourceContract() {
        List<ContractCheck> checks = new ArrayList<>(
                new ConfigSourceContract(TreeConfigSourceTest::fromFlatKeys).checks());
        // Both put a value and children under one key, which a nested map cannot hold. The
        // contract asks for that shape only of a source built from flat keys.
        for (String name : Arrays.asList(
                "source.shape.valueAndChildren", "source.shape.snapshotKeepsParentValue")) {
            assertTrue(checks.removeIf(check -> check.name().equals(name)), name);
        }
        return checks.stream()
                .map(check -> DynamicTest.dynamicTest(check.name(), check::run));
    }

    @Test
    void listsAStoredNullButReadsItAsEmpty() {
        ConfigSource source = source(
                Collections.singletonMap("a", Collections.singletonMap("b", null)));

        assertEquals(Collections.singleton("b"), source.keys("a"));
        assertEquals(Optional.empty(), source.get("a.b"));
    }

    @Test
    void readsAMapAndAListAsEmpty() {
        Map<String, Object> tree = new LinkedHashMap<>();
        tree.put("group", Collections.singletonMap("b", "1"));
        tree.put("list", Arrays.asList("x", "y"));
        ConfigSource source = source(tree);

        assertEquals(Optional.empty(), source.get("group"));
        assertEquals(Optional.empty(), source.get("list"));
    }

    @Test
    void readsIntegerLongAndTextValuesAsTheSameNumber() {
        Map<String, Object> tree = new LinkedHashMap<>();
        tree.put("integer", 5432);
        tree.put("long", 5432L);
        tree.put("text", "5432");
        ConfigSource source = source(tree);

        for (String key : tree.keySet()) {
            assertEquals(Optional.of(5432), source.getInt(key), key);
            assertEquals(Optional.of(5432L), source.getLong(key), key);
        }
    }

    @Test
    void refusesADoubleAsAWholeNumber() {
        ConfigSource source = source(Collections.singletonMap("port", 5432.0));

        assertRefused(DiwanContractsErrorCode.CONFIG_VALUE_INVALID, () -> source.getInt("port"));
        assertRefused(DiwanContractsErrorCode.CONFIG_VALUE_INVALID, () -> source.getLong("port"));
    }

    @Test
    void readsAnEnumByItsNameAndNotItsStringForm() {
        ConfigSource source = source(Collections.singletonMap("mode", Mode.FAST));

        assertEquals(Optional.of("FAST"), source.get("mode"));
        assertEquals(Optional.of(Mode.FAST), source.getEnum("mode", Mode.class));
    }

    @Test
    void readsAListAsAStringList() {
        ConfigSource source = source(
                Collections.singletonMap("hosts", Arrays.asList("first", "second")));

        assertEquals(Arrays.asList("first", "second"), source.getStringList("hosts"));
    }
}
