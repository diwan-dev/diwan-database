// --- about start ---
// desc: Tests the test config source and its helpers: contract rules, stored nulls and
// copying.
// --- about end ---
package org.aristonis.diwan.database.fixtures;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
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
    void laterChangeToCallersMapIsNotSeen() {
        Map<String, String> entries = new HashMap<>();
        entries.put("a.b", "1");
        TestConfigSource source = new TestConfigSource(entries);

        entries.put("a.c", "2");

        assertEquals(Set.of("b"), source.keys("a"));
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
