// --- about start ---
// desc: Carries what a template engine needs to build the copies of one run, as a value.
// outline: TemplateRequest, name, root, schema, strategy, directory, isDroppingStale
// --- about end ---
package org.aristonis.diwan.database.testing.spi;

import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.schema.CopyStrategy;
import org.aristonis.diwan.database.schema.Schema;

/**
 * What a {@link TemplateCopiesProvider} gets to build the copies of one run: the names, the run's
 * root connection and the options the test class gave. Immutable.
 */
@Internal
public final class TemplateRequest {

    private final TemplateName name;
    private final Connection root;
    private final Function<Connection, Schema> schema;
    private final Optional<CopyStrategy> strategy;
    private final Optional<Path> directory;
    private final boolean isDroppingStale;

    /**
     * Creates a request.
     *
     * @param name the names of the template and its copies, never {@code null}
     * @param root the run's root connection, never {@code null}
     * @param schema builds the schema builder of a connection, never {@code null}
     * @param strategy the copy strategy the test class chose, never {@code null}
     * @param directory where file databases keep the template and copies, never {@code null}
     * @param isDroppingStale whether stale databases of earlier runs are dropped
     * @throws NullPointerException if an object argument is {@code null}
     */
    public TemplateRequest(TemplateName name, Connection root, Function<Connection, Schema> schema,
            Optional<CopyStrategy> strategy, Optional<Path> directory, boolean isDroppingStale) {
        this.name = Objects.requireNonNull(name, "name");
        this.root = Objects.requireNonNull(root, "root");
        this.schema = Objects.requireNonNull(schema, "schema");
        this.strategy = Objects.requireNonNull(strategy, "strategy");
        this.directory = Objects.requireNonNull(directory, "directory");
        this.isDroppingStale = isDroppingStale;
    }

    /**
     * Returns the names of the template and its copies.
     *
     * @return the names, never {@code null}
     */
    public TemplateName name() {
        return name;
    }

    /**
     * Returns the run's root connection.
     *
     * @return the connection, never {@code null}
     */
    public Connection root() {
        return root;
    }

    /**
     * Returns the function that builds the schema builder of a connection.
     *
     * @return the function, never {@code null}
     */
    public Function<Connection, Schema> schema() {
        return schema;
    }

    /**
     * Returns the copy strategy the test class chose.
     *
     * @return the strategy, empty for the engine's default
     */
    public Optional<CopyStrategy> strategy() {
        return strategy;
    }

    /**
     * Returns where file databases keep the template and copies.
     *
     * @return the directory, empty when none was set
     */
    public Optional<Path> directory() {
        return directory;
    }

    /**
     * Tells whether stale databases of earlier runs are dropped.
     *
     * @return {@code true} if they are
     */
    public boolean isDroppingStale() {
        return isDroppingStale;
    }
}
