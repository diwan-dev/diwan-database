// --- about start ---
// desc: Test helper that builds configs and managers for the manager and seeding tests.
// --- about end ---
package org.aristonis.diwan.database.manager;

import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.database.fixtures.TestConfigs;

/** Builds configs and managers for the manager and seeding tests. */
public final class ManagerFixtures {

    /** The driver name every fixture connection uses. */
    public static final String DRIVER = "fake";

    private ManagerFixtures() {
    }

    /** Builds a config whose first name is the default, every connection on the fake driver. */
    public static DatabaseConfig config(String... names) {
        Map<String, Map<String, String>> byName = new LinkedHashMap<>();
        for (String name : names) {
            byName.put(name, TestConfigs.map("driver", DRIVER));
        }
        return TestConfigs.connections(names[0], byName);
    }

    /** Builds a manager over the named connections and one connector. */
    public static DatabaseManager manager(FakeConnector connector, String... names) {
        return DatabaseManager.builder().config(config(names)).connector(connector).build();
    }
}
