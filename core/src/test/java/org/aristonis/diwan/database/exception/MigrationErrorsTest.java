// --- about start ---
// desc: Tests that migration errors build the matching code, context and cause.
// --- about end ---
package org.aristonis.diwan.database.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.database.exception.internal.MigrationErrors;
import org.junit.jupiter.api.Test;

class MigrationErrorsTest {

    private static final String MESSAGE = "the message";

    private static void assertError(
            DiwanDatabaseErrorCode code, Map<String, Object> context, DiwanDatabaseException error) {
        assertEquals(code, error.errorCode());
        assertEquals(context, error.context());
        assertEquals(code.namespace() + "." + code.caseName() + ": " + MESSAGE, error.getMessage());
    }

    private static Map<String, Object> context(Object... pairs) {
        Map<String, Object> context = new LinkedHashMap<String, Object>();
        for (int i = 0; i < pairs.length; i += 2) {
            context.put((String) pairs[i], pairs[i + 1]);
        }
        return context;
    }

    @Test
    void missingDigestAlgorithmKeepsTheCause() {
        IllegalStateException cause = new IllegalStateException("root");

        DiwanDatabaseException error = MigrationErrors.missingDigestAlgorithm(MESSAGE, cause);

        assertError(DiwanDatabaseErrorCode.MISSING_DIGEST_ALGORITHM, Collections.<String, Object>emptyMap(), error);
        assertSame(cause, error.getCause());
    }

    @Test
    void checksumsUnsupportedCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.checksumsUnsupported(MESSAGE);

        assertError(DiwanDatabaseErrorCode.CHECKSUMS_UNSUPPORTED, Collections.<String, Object>emptyMap(), error);
        assertNull(error.getCause());
    }

    @Test
    void invalidLockWaitCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.invalidLockWait(MESSAGE);

        assertError(DiwanDatabaseErrorCode.INVALID_LOCK_WAIT, Collections.<String, Object>emptyMap(), error);
        assertNull(error.getCause());
    }

    @Test
    void migrationLockAlreadyHeldCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.migrationLockAlreadyHeld(MESSAGE);

        assertError(DiwanDatabaseErrorCode.MIGRATION_LOCK_ALREADY_HELD, Collections.<String, Object>emptyMap(), error);
        assertNull(error.getCause());
    }

    @Test
    void migrationLockFailedCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.migrationLockFailed(MESSAGE);

        assertError(DiwanDatabaseErrorCode.MIGRATION_LOCK_FAILED, Collections.<String, Object>emptyMap(), error);
        assertNull(error.getCause());
    }

    @Test
    void migrationLockFailedKeepsTheCauseWhenGiven() {
        IllegalStateException cause = new IllegalStateException("root");

        DiwanDatabaseException error = MigrationErrors.migrationLockFailed(MESSAGE, cause);

        assertError(DiwanDatabaseErrorCode.MIGRATION_LOCK_FAILED, Collections.<String, Object>emptyMap(), error);
        assertSame(cause, error.getCause());
    }

    @Test
    void migrationLockInterruptedCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.migrationLockInterrupted(MESSAGE);

        assertError(DiwanDatabaseErrorCode.MIGRATION_LOCK_INTERRUPTED, Collections.<String, Object>emptyMap(), error);
        assertNull(error.getCause());
    }

    @Test
    void migrationLockInterruptedKeepsTheCauseWhenGiven() {
        IllegalStateException cause = new IllegalStateException("root");

        DiwanDatabaseException error = MigrationErrors.migrationLockInterrupted(MESSAGE, cause);

        assertError(DiwanDatabaseErrorCode.MIGRATION_LOCK_INTERRUPTED, Collections.<String, Object>emptyMap(), error);
        assertSame(cause, error.getCause());
    }

    @Test
    void migrationLockReleaseFailedCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.migrationLockReleaseFailed(MESSAGE);

        assertError(DiwanDatabaseErrorCode.MIGRATION_LOCK_RELEASE_FAILED, Collections.<String, Object>emptyMap(), error);
        assertNull(error.getCause());
    }

    @Test
    void migrationLockReleaseFailedKeepsTheCauseWhenGiven() {
        IllegalStateException cause = new IllegalStateException("root");

        DiwanDatabaseException error = MigrationErrors.migrationLockReleaseFailed(MESSAGE, cause);

        assertError(DiwanDatabaseErrorCode.MIGRATION_LOCK_RELEASE_FAILED, Collections.<String, Object>emptyMap(), error);
        assertSame(cause, error.getCause());
    }

    @Test
    void migrationLockTimeoutCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.migrationLockTimeout(MESSAGE, 250L);

        assertError(DiwanDatabaseErrorCode.MIGRATION_LOCK_TIMEOUT, context("waitMillis", 250L), error);
        assertNull(error.getCause());
    }

    @Test
    void migrationLockLostCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.migrationLockLost(MESSAGE);

        assertError(DiwanDatabaseErrorCode.MIGRATION_LOCK_LOST, Collections.<String, Object>emptyMap(), error);
        assertNull(error.getCause());
    }

    @Test
    void migrationLockPoolHintCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.migrationLockPoolHint(MESSAGE);

        assertError(DiwanDatabaseErrorCode.MIGRATION_LOCK_POOL_HINT, Collections.<String, Object>emptyMap(), error);
        assertNull(error.getCause());
    }

    @Test
    void freshRefusedWithGroupCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.freshRefusedWithGroup(MESSAGE);

        assertError(DiwanDatabaseErrorCode.FRESH_REFUSED_WITH_GROUP, Collections.<String, Object>emptyMap(), error);
        assertNull(error.getCause());
    }

    @Test
    void invalidStepsCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.invalidSteps(MESSAGE);

        assertError(DiwanDatabaseErrorCode.INVALID_STEPS, Collections.<String, Object>emptyMap(), error);
        assertNull(error.getCause());
    }

    @Test
    void migrationInTransactionCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.migrationInTransaction(MESSAGE);

        assertError(DiwanDatabaseErrorCode.MIGRATION_IN_TRANSACTION, Collections.<String, Object>emptyMap(), error);
        assertNull(error.getCause());
    }

    @Test
    void duplicateConnectionNameCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.duplicateConnectionName(MESSAGE, "main");

        assertError(DiwanDatabaseErrorCode.DUPLICATE_CONNECTION_NAME, context("connection", "main"), error);
        assertNull(error.getCause());
    }

    @Test
    void duplicateMigrationNameCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.duplicateMigrationName(MESSAGE, "create_users");

        assertError(DiwanDatabaseErrorCode.DUPLICATE_MIGRATION_NAME, context("migration", "create_users"), error);
        assertNull(error.getCause());
    }

    @Test
    void unknownMigrationConnectionCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.unknownMigrationConnection(MESSAGE, "create_users", "reports");

        assertError(DiwanDatabaseErrorCode.UNKNOWN_MIGRATION_CONNECTION, context("migration", "create_users", "connection", "reports"), error);
        assertNull(error.getCause());
    }

    @Test
    void invalidBatchCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.invalidBatch(MESSAGE);

        assertError(DiwanDatabaseErrorCode.INVALID_BATCH, Collections.<String, Object>emptyMap(), error);
        assertNull(error.getCause());
    }

    @Test
    void migrationAlreadyRecordedCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.migrationAlreadyRecorded(MESSAGE, "create_users");

        assertError(DiwanDatabaseErrorCode.MIGRATION_ALREADY_RECORDED, context("migration", "create_users"), error);
        assertNull(error.getCause());
    }

    @Test
    void migrationAlreadyRecordedKeepsTheCauseWhenGiven() {
        IllegalStateException cause = new IllegalStateException("root");

        DiwanDatabaseException error = MigrationErrors.migrationAlreadyRecorded(MESSAGE, "create_users", cause);

        assertError(DiwanDatabaseErrorCode.MIGRATION_ALREADY_RECORDED, context("migration", "create_users"), error);
        assertSame(cause, error.getCause());
    }

    @Test
    void migrationsTableOutdatedCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.migrationsTableOutdated(MESSAGE, "migrations", "checksum");

        assertError(DiwanDatabaseErrorCode.MIGRATIONS_TABLE_OUTDATED, context("table", "migrations", "column", "checksum"), error);
        assertNull(error.getCause());
    }

    @Test
    void migrationsTableOutdatedKeepsTheCauseWhenGiven() {
        IllegalStateException cause = new IllegalStateException("root");

        DiwanDatabaseException error = MigrationErrors.migrationsTableOutdated(MESSAGE, "migrations", "checksum", cause);

        assertError(DiwanDatabaseErrorCode.MIGRATIONS_TABLE_OUTDATED, context("table", "migrations", "column", "checksum"), error);
        assertSame(cause, error.getCause());
    }

    @Test
    void migrationsTableUnreadableCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.migrationsTableUnreadable(MESSAGE, "migrations");

        assertError(DiwanDatabaseErrorCode.MIGRATIONS_TABLE_UNREADABLE, context("table", "migrations"), error);
        assertNull(error.getCause());
    }

    @Test
    void invalidMigrationNameCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.invalidMigrationName(MESSAGE);

        assertError(DiwanDatabaseErrorCode.INVALID_MIGRATION_NAME, Collections.<String, Object>emptyMap(), error);
        assertNull(error.getCause());
    }

    @Test
    void invalidMigrationsTableNameCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.invalidMigrationsTableName(MESSAGE);

        assertError(DiwanDatabaseErrorCode.INVALID_MIGRATIONS_TABLE_NAME, Collections.<String, Object>emptyMap(), error);
        assertNull(error.getCause());
    }

    @Test
    void invalidMigrationGroupNameCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.invalidMigrationGroupName(MESSAGE);

        assertError(DiwanDatabaseErrorCode.INVALID_MIGRATION_GROUP_NAME, Collections.<String, Object>emptyMap(), error);
        assertNull(error.getCause());
    }

    @Test
    void invalidMigrationChecksumCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.invalidMigrationChecksum(MESSAGE, "create_users");

        assertError(DiwanDatabaseErrorCode.INVALID_MIGRATION_CHECKSUM, context("migration", "create_users"), error);
        assertNull(error.getCause());
    }
}
