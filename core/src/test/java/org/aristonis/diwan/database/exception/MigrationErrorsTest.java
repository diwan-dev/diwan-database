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
import org.aristonis.diwan.contracts.error.ErrorCode;
import org.aristonis.diwan.database.migrations.MigrationErrorCode;
import org.aristonis.diwan.database.migrations.internal.MigrationErrors;
import org.junit.jupiter.api.Test;

class MigrationErrorsTest {

    private static final String MESSAGE = "the message";

    private static void assertError(
            ErrorCode code, Map<String, Object> context, DiwanDatabaseException error) {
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

        assertError(MigrationErrorCode.MISSING_DIGEST_ALGORITHM, Collections.<String, Object>emptyMap(), error);
        assertSame(cause, error.getCause());
    }

    @Test
    void checksumsUnsupportedCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.checksumsUnsupported(MESSAGE);

        assertError(MigrationErrorCode.CHECKSUMS_UNSUPPORTED, Collections.<String, Object>emptyMap(), error);
        assertNull(error.getCause());
    }

    @Test
    void freshRefusedWithGroupCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.freshRefusedWithGroup(MESSAGE);

        assertError(MigrationErrorCode.FRESH_REFUSED_WITH_GROUP, Collections.<String, Object>emptyMap(), error);
        assertNull(error.getCause());
    }

    @Test
    void invalidStepsCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.invalidSteps(MESSAGE);

        assertError(MigrationErrorCode.INVALID_STEPS, Collections.<String, Object>emptyMap(), error);
        assertNull(error.getCause());
    }

    @Test
    void migrationInTransactionCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.migrationInTransaction(MESSAGE);

        assertError(MigrationErrorCode.MIGRATION_IN_TRANSACTION, Collections.<String, Object>emptyMap(), error);
        assertNull(error.getCause());
    }

    @Test
    void duplicateConnectionNameCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.duplicateConnectionName(MESSAGE, "main");

        assertError(MigrationErrorCode.DUPLICATE_CONNECTION_NAME, context("connection", "main"), error);
        assertNull(error.getCause());
    }

    @Test
    void duplicateMigrationNameCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.duplicateMigrationName(MESSAGE, "create_users");

        assertError(MigrationErrorCode.DUPLICATE_MIGRATION_NAME, context("migration", "create_users"), error);
        assertNull(error.getCause());
    }

    @Test
    void unknownMigrationConnectionCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.unknownMigrationConnection(MESSAGE, "create_users", "reports");

        assertError(MigrationErrorCode.UNKNOWN_MIGRATION_CONNECTION, context("migration", "create_users", "connection", "reports"), error);
        assertNull(error.getCause());
    }

    @Test
    void invalidBatchCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.invalidBatch(MESSAGE);

        assertError(MigrationErrorCode.INVALID_BATCH, Collections.<String, Object>emptyMap(), error);
        assertNull(error.getCause());
    }

    @Test
    void migrationAlreadyRecordedCarriesItsCodeAndContext() {
        DiwanDatabaseException error =
                MigrationErrors.migrationAlreadyRecorded(MESSAGE, "create_users", null);

        assertError(MigrationErrorCode.MIGRATION_ALREADY_RECORDED, context("migration", "create_users"), error);
        assertNull(error.getCause());
    }

    @Test
    void migrationAlreadyRecordedKeepsTheCauseWhenGiven() {
        IllegalStateException cause = new IllegalStateException("root");

        DiwanDatabaseException error = MigrationErrors.migrationAlreadyRecorded(MESSAGE, "create_users", cause);

        assertError(MigrationErrorCode.MIGRATION_ALREADY_RECORDED, context("migration", "create_users"), error);
        assertSame(cause, error.getCause());
    }

    @Test
    void migrationsTableOutdatedCarriesItsCodeAndContext() {
        DiwanDatabaseException error =
                MigrationErrors.migrationsTableOutdated(MESSAGE, "migrations", "checksum", null);

        assertError(MigrationErrorCode.MIGRATIONS_TABLE_OUTDATED, context("table", "migrations", "column", "checksum"), error);
        assertNull(error.getCause());
    }

    @Test
    void migrationsTableOutdatedKeepsTheCauseWhenGiven() {
        IllegalStateException cause = new IllegalStateException("root");

        DiwanDatabaseException error = MigrationErrors.migrationsTableOutdated(MESSAGE, "migrations", "checksum", cause);

        assertError(MigrationErrorCode.MIGRATIONS_TABLE_OUTDATED, context("table", "migrations", "column", "checksum"), error);
        assertSame(cause, error.getCause());
    }

    @Test
    void migrationsTableUnreadableCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.migrationsTableUnreadable(MESSAGE, "migrations");

        assertError(MigrationErrorCode.MIGRATIONS_TABLE_UNREADABLE, context("table", "migrations"), error);
        assertNull(error.getCause());
    }

    @Test
    void invalidMigrationNameCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.invalidMigrationName(MESSAGE);

        assertError(MigrationErrorCode.INVALID_MIGRATION_NAME, Collections.<String, Object>emptyMap(), error);
        assertNull(error.getCause());
    }

    @Test
    void invalidMigrationsTableNameCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.invalidMigrationsTableName(MESSAGE);

        assertError(MigrationErrorCode.INVALID_MIGRATIONS_TABLE_NAME, Collections.<String, Object>emptyMap(), error);
        assertNull(error.getCause());
    }

    @Test
    void invalidMigrationGroupNameCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.invalidMigrationGroupName(MESSAGE);

        assertError(MigrationErrorCode.INVALID_MIGRATION_GROUP_NAME, Collections.<String, Object>emptyMap(), error);
        assertNull(error.getCause());
    }

    @Test
    void invalidMigrationChecksumCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.invalidMigrationChecksum(MESSAGE, "create_users");

        assertError(MigrationErrorCode.INVALID_MIGRATION_CHECKSUM, context("migration", "create_users"), error);
        assertNull(error.getCause());
    }

    @Test
    void seederCycleCarriesItsCodeAndContext() {
        DiwanDatabaseException error = MigrationErrors.seederCycle(MESSAGE, "UsersSeeder");

        assertError(MigrationErrorCode.SEEDER_CYCLE, context("seeder", "UsersSeeder"), error);
        assertNull(error.getCause());
    }
}
