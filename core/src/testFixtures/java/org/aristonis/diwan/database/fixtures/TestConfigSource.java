// --- about start ---
// desc: A map-backed ConfigSource for tests that holds flat dot keys and reads them by contract.
// outline: TestConfigSource, prefix, snapshot, get, keys, toString
// --- about end ---
package org.aristonis.diwan.database.fixtures;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.aristonis.diwan.contracts.config.ConfigKeys;
import org.aristonis.diwan.contracts.config.ConfigSource;

/**
 * A test source that holds flat dot keys in a copied map, with reads and a branch snapshot.
 *
 * <p>A map value of {@code null} is a stored null and reads as empty. {@link #toString()} shows
 * the entry count only, so a failure message never carries a value.
 */
public final class TestConfigSource implements ConfigSource {

    private final Map<String, String> entries;
    private final String branch;

    /**
     * Creates a source from flat dot keys.
     *
     * @param entries the flat dot keys and their values; copied, so later changes are not seen
     */
    public TestConfigSource(Map<String, String> entries) {
        this(entries, "");
    }

    private TestConfigSource(Map<String, String> entries, String branch) {
        this.entries = new HashMap<>(entries);
        this.branch = branch;
    }

    @Override
    public String prefix() {
        return branch;
    }

    @Override
    public ConfigSource snapshot(String prefix) {
        String full = ConfigKeys.joinPrefix(branch, prefix);
        ConfigKeys.requirePrefix(full, maxKeyDepth());
        return new TestConfigSource(entries, full);
    }

    @Override
    public Optional<String> get(String key) {
        String full = ConfigKeys.join(branch, key);
        ConfigKeys.requireKey(full, maxKeyDepth());
        return Optional.ofNullable(entries.get(full));
    }

    @Override
    public Set<String> keys(String prefix) {
        String full = ConfigKeys.joinPrefix(branch, prefix);
        ConfigKeys.requirePrefix(full, maxKeyDepth());
        List<String> head = full.isEmpty() ? List.of() : ConfigKeys.segments(full);
        int depth = head.size();
        Set<String> names = new TreeSet<>();
        for (String key : entries.keySet()) {
            List<String> parts = ConfigKeys.segments(key);
            if (parts.size() > depth && parts.subList(0, depth).equals(head)) {
                names.add(parts.get(depth));
            }
        }
        return Collections.unmodifiableSet(names);
    }

    @Override
    public String toString() {
        return "TestConfigSource[entries=" + entries.size() + "]";
    }
}
