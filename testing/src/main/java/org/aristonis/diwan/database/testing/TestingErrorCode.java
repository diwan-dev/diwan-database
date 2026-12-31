// --- about start ---
// desc: The error codes of the Testing module of diwan-database, in the diwan.database namespace.
// outline: namespace, caseName, kind, contextKeys
// --- about end ---
package org.aristonis.diwan.database.testing;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import org.aristonis.diwan.contracts.error.ErrorCode;
import org.aristonis.diwan.contracts.error.ErrorKind;

/**
 * The error codes of the Testing module of diwan-database, in the {@code diwan.database}
 * namespace.
 *
 * <p>A shipped code (its name, kind and context keys) changes or goes away only on purpose, as a
 * breaking change, and a removed code is never reused. New codes are added at the end. The names
 * stay unique across every diwan-database code enum.
 *
 * <p>The list grows with each release, so a {@code switch} over it needs a default branch.
 */
public enum TestingErrorCode implements ErrorCode {

    /** A test option does not fit the chosen refresh mode or driver; kind USAGE, no context keys. */
    OPTION_NOT_APPLICABLE(ErrorKind.USAGE),
    /** The mode or option cannot run tests in parallel; kind USAGE, no context keys. */
    PARALLEL_RUN_UNSUPPORTED(ErrorKind.USAGE),
    /** A connection was migrated with a different migration list; kind USAGE, keys {@code connection}. */
    MIGRATION_LIST_CONFLICT(ErrorKind.USAGE, "connection"),
    /** A template was set up with other options; kind USAGE, keys {@code template}. */
    TEMPLATE_OPTIONS_CONFLICT(ErrorKind.USAGE, "template"),
    /** Template mode on in-memory SQLite needs a directory; kind USAGE, no context keys. */
    TEMPLATE_DIRECTORY_REQUIRED(ErrorKind.USAGE),
    /** Template mode does not support this driver; kind USAGE, keys {@code driver}. */
    TEMPLATE_DRIVER_UNSUPPORTED(ErrorKind.USAGE, "driver"),
    /** Two template engines claim one driver; kind CONFIG, keys {@code driver}, {@code providers}. */
    TEMPLATE_PROVIDER_CONFLICT(ErrorKind.CONFIG, "driver", "providers"),
    /** A template engine could not be loaded; kind CONFIG, keys {@code provider}. */
    TEMPLATE_PROVIDER_FAILED(ErrorKind.CONFIG, "provider"),
    /** A copy number is negative; kind USAGE, no context keys. */
    INVALID_COPY_NUMBER(ErrorKind.USAGE),
    /** A run id has the wrong shape; kind USAGE, no context keys. */
    INVALID_RUN_ID(ErrorKind.USAGE),
    /** A generated database name failed the safety check; kind INTERNAL, no context keys. */
    UNSAFE_DATABASE_NAME(ErrorKind.INTERNAL),
    /** perDatabase returned null; kind USAGE, keys {@code database}. */
    PER_DATABASE_RETURNED_NULL(ErrorKind.USAGE, "database"),
    /**
     * perDatabase opened another database or file than the one named; kind USAGE, no context keys.
     */
    PER_DATABASE_WRONG_PATH(ErrorKind.USAGE),
    /** A copy is not in the template directory; kind USAGE, no context keys. */
    COPY_OUTSIDE_TEMPLATE_DIRECTORY(ErrorKind.USAGE),
    /** A template file or directory step failed on disk; kind ENVIRONMENT, no context keys. */
    TEMPLATE_FILE_FAILED(ErrorKind.ENVIRONMENT),
    /** The run lock file could not be held or released; kind ENVIRONMENT, no context keys. */
    TEMPLATE_LOCK_FAILED(ErrorKind.ENVIRONMENT),
    /** The PostgreSQL role lacks CREATEDB; kind CONFIG, no context keys. */
    ROLE_CANNOT_CREATE_DATABASE(ErrorKind.CONFIG),
    /** A session is open on the template database; kind USAGE, no context keys. */
    TEMPLATE_IN_USE(ErrorKind.USAGE),
    /**
     * The thread was interrupted while waiting for a database (flag restored); kind ENVIRONMENT, no context
     * keys.
     */
    WAIT_INTERRUPTED(ErrorKind.ENVIRONMENT),
    /** An assertion got no values to compare; kind USAGE, no context keys. */
    EMPTY_COMPARISON_VALUES(ErrorKind.USAGE),
    /** No manager was opened on the copy; kind USAGE, no context keys. */
    TEST_MANAGER_NOT_OPENED(ErrorKind.USAGE);

    private static final String NAMESPACE = "diwan.database";

    private final ErrorKind kind;
    private final Set<String> contextKeys;

    TestingErrorCode(ErrorKind kind, String... keys) {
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
