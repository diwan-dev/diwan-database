// --- about start ---
// desc: A read-only ConfigSource over an already copied map of config values.
// outline: TreeConfigSource, get, keys, prefix, snapshot, toString
// --- about end ---
package org.aristonis.diwan.database.manager;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.aristonis.diwan.collection.path.Arr;
import org.aristonis.diwan.contracts.config.ConfigKeys;
import org.aristonis.diwan.contracts.config.ConfigSource;
import org.aristonis.diwan.contracts.config.ConfigValues;

/**
 * A {@link ConfigSource} that walks a nested map of config values.
 *
 * <p>The map is neither copied nor wrapped: the caller passes one that is already checked and
 * unmodifiable at every level, so the source and its snapshots are safe to share between threads.
 */
final class TreeConfigSource implements ConfigSource {

    private final Map<String, Object> root;
    private final String prefix;

    /**
     * Creates the source.
     *
     * @param root the copied, unmodifiable map, never {@code null}
     * @param prefix the prefix every key is read under, {@code ""} for the whole map
     */
    TreeConfigSource(Map<String, Object> root, String prefix) {
        this.root = root;
        this.prefix = prefix;
    }

    @Override
    public Optional<String> get(String key) {
        String fullKey = ConfigKeys.join(prefix, key);
        // Checked first, so a bad key fails with the contracts error and not the path error.
        ConfigKeys.requireKey(fullKey, maxKeyDepth());
        Object node = Arr.get(root, fullKey, null);
        if (node == null || node instanceof Map || node instanceof List) {
            return Optional.empty();
        }
        return Optional.of(ConfigValues.nativeText(fullKey, node));
    }

    @Override
    public Set<String> keys(String childPrefix) {
        String fullPrefix = ConfigKeys.joinPrefix(prefix, childPrefix);
        ConfigKeys.requirePrefix(fullPrefix, maxKeyDepth());
        Object node = fullPrefix.isEmpty() ? root : Arr.get(root, fullPrefix, null);
        Set<String> names = new TreeSet<>();
        if (node instanceof Map<?, ?> map) {
            for (Object name : map.keySet()) {
                names.add((String) name);
            }
        } else if (node instanceof List<?> list) {
            for (int index = 0; index < list.size(); index++) {
                names.add(Integer.toString(index));
            }
        }
        return Collections.unmodifiableSet(names);
    }

    @Override
    public String prefix() {
        return prefix;
    }

    @Override
    public ConfigSource snapshot(String childPrefix) {
        String fullPrefix = ConfigKeys.joinPrefix(prefix, childPrefix);
        ConfigKeys.requirePrefix(fullPrefix, maxKeyDepth());
        return new TreeConfigSource(root, fullPrefix);
    }

    @Override
    public String toString() {
        return "TreeConfigSource(prefix=" + prefix + ")";
    }
}
