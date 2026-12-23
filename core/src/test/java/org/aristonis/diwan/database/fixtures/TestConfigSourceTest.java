// --- about start ---
// desc: Tests the test config source and its helpers: contract rules, copying, snapshots, order
// and secrets.
// --- about end ---
package org.aristonis.diwan.database.fixtures;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.aristonis.diwan.contracts.config.ConfigSource;
import org.aristonis.diwan.contracts.testing.config.ConfigSourceContract;
import org.junit.jupiter.api.Test;

class TestConfigSourceTest {

    @Test
    void passesEveryRuleOfTheSourceContract() {
        assertDoesNotThrow(() -> new ConfigSourceContract(TestConfigSource::new).verifyAll());
    }

    @Test
    void nullValueReadsAsEmpty() {
        TestConfigSource source = new TestConfigSource(TestConfigs.map("a.b", null));

        assertTrue(source.get("a.b").isEmpty());
    }

    @Test
    void flatKeyListsOneLevelChildNamesAtEachLevel() {
        TestConfigSource source = new TestConfigSource(
                Map.of("database.connections.a.b.host", "x"));

        assertEquals(Set.of("a"), source.keys("database.connections"));
        assertEquals(Set.of("b"), source.keys("database.connections.a"));
    }

    @Test
    void laterChangeToCallersMapIsNotSeen() {
        Map<String, String> entries = new HashMap<>();
        entries.put("a.b", "1");
        TestConfigSource source = new TestConfigSource(entries);

        entries.put("a.c", "2");

        assertEquals(Set.of("b"), source.keys("a"));
    }

    @Test
    void snapshotReadsItsBranchByRelativeKey() {
        TestConfigSource source = new TestConfigSource(Map.of("a.b.c", "1", "a.d", "2"));

        ConfigSource branch = source.snapshot("a.b");

        assertEquals("a.b", branch.prefix());
        assertEquals(Optional.of("1"), branch.get("c"));
        assertEquals(Set.of("c"), branch.keys(""));
    }

    @Test
    void keysAreSortedAndUnmodifiable() {
        TestConfigSource source = new TestConfigSource(
                TestConfigs.map("p.z", "1", "p.a", "2", "p.m", "3"));

        Set<String> names = source.keys("p");

        assertEquals(List.of("a", "m", "z"), List.copyOf(names));
        assertThrows(UnsupportedOperationException.class, () -> names.add("q"));
    }

    @Test
    void toStringShowsNoValue() {
        TestConfigSource source = new TestConfigSource(Map.of("a.b", "s3cret-value"));

        assertFalse(source.toString().contains("s3cret-value"));
    }

    @Test
    void mapWithOddCountThrows() {
        assertThrows(IllegalArgumentException.class, () -> TestConfigs.map("a", "b", "c"));
    }

    @Test
    void assertNoValueFailsWhenSecretIsInACausesMessage() {
        Exception error = new IllegalStateException("outer", new RuntimeException("has s3cret"));

        assertThrows(AssertionError.class, () -> TestConfigs.assertNoValue(error, "s3cret"));
    }

    @Test
    void assertNoValuePassesWhenSecretIsAbsent() {
        Exception error = new IllegalStateException("outer", new RuntimeException("inner"));

        assertDoesNotThrow(() -> TestConfigs.assertNoValue(error, "s3cret"));
    }
}
