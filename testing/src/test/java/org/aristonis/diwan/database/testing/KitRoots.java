// --- about start ---
// desc: Test helper that opens the root connection of a run for tests outside the kit package.
// outline: KitRoots, Root, open, connection, close
// --- about end ---
package org.aristonis.diwan.database.testing;

import javax.sql.DataSource;
import org.aristonis.diwan.database.Connection;

/** Opens root connections the way a template-mode run does, for tests in the engine packages. */
public final class KitRoots {

    private KitRoots() {
    }

    /**
     * Opens the one root connection of a run over a data source.
     *
     * @param root the root data source, never {@code null}
     * @return the open root, to close after the test, never {@code null}
     */
    public static Root open(DataSource root) {
        return new Root(RunConnection.open(root));
    }

    /** A root connection that holds its locks until it is closed. */
    public static final class Root implements AutoCloseable {

        private final RunConnection run;

        private Root(RunConnection run) {
            this.run = run;
        }

        /**
         * Returns the Diwan connection of the root.
         *
         * @return the connection, never {@code null}
         */
        public Connection connection() {
            return run.connection();
        }

        /** Closes the root connection, which frees the locks held on it. */
        @Override
        public void close() {
            run.close();
        }
    }
}
