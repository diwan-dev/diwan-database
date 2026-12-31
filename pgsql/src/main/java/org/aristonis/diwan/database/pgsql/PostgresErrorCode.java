// --- about start ---
// desc: The error codes of the PostgreSQL module, in the diwan.database namespace.
// outline: namespace, caseName, kind, contextKeys
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import org.aristonis.diwan.contracts.error.ErrorCode;
import org.aristonis.diwan.contracts.error.ErrorKind;

/**
 * The error codes of the PostgreSQL module of diwan-database, in the {@code diwan.database}
 * namespace.
 *
 * <p>A shipped code (its name, kind and context keys) changes or goes away only on purpose, as a
 * breaking change, and a removed code is never reused. New codes are added at the end. The names
 * stay unique across every diwan-database code enum.
 *
 * <p>The list grows with each release, so a {@code switch} over it needs a default branch.
 */
public enum PostgresErrorCode implements ErrorCode {

    /** search_path names no existing schema; kind CONFIG, no context keys. */
    SEARCH_PATH_EMPTY(ErrorKind.CONFIG);

    private static final String NAMESPACE = "diwan.database";

    private final ErrorKind kind;
    private final Set<String> contextKeys;

    PostgresErrorCode(ErrorKind kind, String... keys) {
        this.kind = kind;
        this.contextKeys = Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(keys)));
    }

    @Override
    public String namespace() {
        return NAMESPACE;
    }

    /**
     * Returns the constant name of this code.
     *
     * @return the constant name; never null
     */
    @Override
    public String caseName() {
        return name();
    }

    @Override
    public ErrorKind kind() {
        return kind;
    }

    @Override
    public Set<String> contextKeys() {
        return contextKeys;
    }
}
