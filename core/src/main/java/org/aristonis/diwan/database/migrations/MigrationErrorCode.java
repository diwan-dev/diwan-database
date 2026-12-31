// --- about start ---
// desc: The error codes of migrations and seeding, in the diwan.database namespace.
// outline: namespace, caseName, kind, contextKeys
// --- about end ---
package org.aristonis.diwan.database.migrations;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import org.aristonis.diwan.contracts.error.ErrorCode;
import org.aristonis.diwan.contracts.error.ErrorKind;

/**
 * The error codes of migrations and seeding in diwan-database, in the {@code diwan.database}
 * namespace. They live beside the migrator so the migrations packages can later move to their own
 * module unchanged.
 *
 * <p>A shipped code (its name, kind and context keys) changes or goes away only on purpose, as a
 * breaking change, and a removed code is never reused. New codes are added at the end. The names
 * stay unique across every diwan-database code enum.
 *
 * <p>The list grows with each release, so a {@code switch} over it needs a default branch.
 */
public enum MigrationErrorCode implements ErrorCode {

    /**
     * A migration failed to run; kind ENVIRONMENT (the cause holds the failure, often a database
     * one), keys {@code migration}, {@code direction} and
     * {@code phase}.
     */
    MIGRATION_FAILED(ErrorKind.ENVIRONMENT, "migration", "direction", "phase"),
    /** Applied migrations differ from the migration files; kind USAGE, key {@code count}. */
    MIGRATION_CHECKSUM_MISMATCH(ErrorKind.USAGE, "count"),
    /** Applied migrations have no matching file; kind CONFIG, key {@code count}. */
    MIGRATIONS_MISSING(ErrorKind.CONFIG, "count"),
    /** The runtime has no SHA-256; kind ENVIRONMENT, no context keys. */
    MISSING_DIGEST_ALGORITHM(ErrorKind.ENVIRONMENT),
    /** The repository keeps no checksums; kind USAGE, no context keys. */
    CHECKSUMS_UNSUPPORTED(ErrorKind.USAGE),
    /** fresh() was called on a grouped migrator; kind USAGE, no context keys. */
    FRESH_REFUSED_WITH_GROUP(ErrorKind.USAGE),
    /** Rollback steps are below 1; kind USAGE, no context keys. */
    INVALID_STEPS(ErrorKind.USAGE),
    /** Migrations were started inside an open transaction; kind USAGE, no context keys. */
    MIGRATION_IN_TRANSACTION(ErrorKind.USAGE),
    /** A connection was added twice to the migrator; kind USAGE, keys {@code connection}. */
    DUPLICATE_CONNECTION_NAME(ErrorKind.USAGE, "connection"),
    /** Two migrations share a name; kind USAGE, keys {@code migration}. */
    DUPLICATE_MIGRATION_NAME(ErrorKind.USAGE, "migration"),
    /**
     * A migration names a connection the migrator lacks; kind USAGE, keys {@code migration}, {@code
     * connection}.
     */
    UNKNOWN_MIGRATION_CONNECTION(ErrorKind.USAGE, "migration", "connection"),
    /** A batch number is below 1; kind USAGE, no context keys. */
    INVALID_BATCH(ErrorKind.USAGE),
    /** The name is already recorded in another group; kind DATA, keys {@code migration}. */
    MIGRATION_ALREADY_RECORDED(ErrorKind.DATA, "migration"),
    /** The migrations table lacks a needed column; kind CONFIG, keys {@code table}, {@code column}. */
    MIGRATIONS_TABLE_OUTDATED(ErrorKind.CONFIG, "table", "column"),
    /** The migrations table holds an empty migration name; kind DATA, keys {@code table}. */
    MIGRATIONS_TABLE_UNREADABLE(ErrorKind.DATA, "table"),
    /** A migration name is blank, too long or has control characters; kind USAGE, no context keys. */
    INVALID_MIGRATION_NAME(ErrorKind.USAGE),
    /** The migrations table name breaks the pattern; kind USAGE, no context keys. */
    INVALID_MIGRATIONS_TABLE_NAME(ErrorKind.USAGE),
    /** The group name breaks the pattern; kind USAGE, no context keys. */
    INVALID_MIGRATION_GROUP_NAME(ErrorKind.USAGE),
    /** A migration declared a bad checksum; kind USAGE, keys {@code migration}. */
    INVALID_MIGRATION_CHECKSUM(ErrorKind.USAGE, "migration"),
    /** Seeders call each other in a cycle; kind USAGE, keys {@code seeder}. */
    SEEDER_CYCLE(ErrorKind.USAGE, "seeder");

    private static final String NAMESPACE = "diwan.database";

    private final ErrorKind kind;
    private final Set<String> contextKeys;

    MigrationErrorCode(ErrorKind kind, String... keys) {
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
