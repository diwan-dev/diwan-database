// --- about start ---
// desc: The error codes of the Android module of diwan-database, in the diwan.database namespace.
// outline: namespace, caseName, kind, contextKeys
// --- about end ---
package org.aristonis.diwan.database.android;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import org.aristonis.diwan.contracts.error.ErrorCode;
import org.aristonis.diwan.contracts.error.ErrorKind;

/**
 * The error codes of the Android module of diwan-database, in the {@code diwan.database}
 * namespace.
 *
 * <p>A shipped code (its name, kind and context keys) changes or goes away only on purpose, as a
 * breaking change, and a removed code is never reused. New codes are added at the end. The names
 * stay unique across every diwan-database code enum.
 *
 * <p>The list grows with each release, so a {@code switch} over it needs a default branch.
 */
public enum AndroidErrorCode implements ErrorCode {

    /** An Android cursor was used off its owner thread; kind USAGE, no context keys. */
    CURSOR_WRONG_THREAD(ErrorKind.USAGE),
    /** A transaction was begun while one is open; kind USAGE, no context keys. */
    TRANSACTION_ALREADY_ACTIVE(ErrorKind.USAGE),
    /** Raw SQL left a transaction that would not end within the bound; kind USAGE, keys {@code attempts}. */
    EXTERNAL_TRANSACTION_NOT_ENDED(ErrorKind.USAGE, "attempts"),
    /** A transaction was ended off its owner thread; kind USAGE, no context keys. */
    TRANSACTION_WRONG_THREAD(ErrorKind.USAGE);

    private static final String NAMESPACE = "diwan.database";

    private final ErrorKind kind;
    private final Set<String> contextKeys;

    AndroidErrorCode(ErrorKind kind, String... keys) {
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
