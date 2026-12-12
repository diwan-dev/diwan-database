// --- about start ---
// desc: Tests that migration exceptions carry their code, kind and context.
// --- about end ---
package org.aristonis.diwan.database.migrations;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.ForeignKeyCheckException;
import org.aristonis.diwan.database.exception.ForeignKeysOffRequiredException;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.aristonis.diwan.contracts.error.ErrorKind;
import org.junit.jupiter.api.Test;

class MigrationExceptionCodesTest {

    @Test
    void migrationFailedCarriesItsCodeKindAndContext() {
        MigrationFailedException failure = new MigrationFailedException("m1",
                MigrationFailedException.Direction.UP, MigrationFailedException.Phase.RECORD,
                Collections.<MigrationResult>emptyList(), new IllegalStateException("x"));

        Map<String, Object> expected = new LinkedHashMap<>();
        expected.put("migration", "m1");
        expected.put("direction", "UP");
        expected.put("phase", "RECORD");
        assertEquals(MigrationErrorCode.MIGRATION_FAILED, failure.errorCode());
        assertEquals(ErrorKind.ENVIRONMENT, failure.errorCode().kind());
        assertEquals(expected, failure.context());
    }

    @Test
    void foreignKeyCheckCarriesItsCodeKindAndContext() {
        ForeignKeyCheckException failure = new ForeignKeyCheckException("posts", "users", 2);

        Map<String, Object> expected = new LinkedHashMap<>();
        expected.put("table", "posts");
        expected.put("referencedTable", "users");
        expected.put("rowCount", Integer.valueOf(2));
        assertEquals(DiwanDatabaseErrorCode.FOREIGN_KEY_CHECK_FAILED, failure.errorCode());
        assertEquals(ErrorKind.DATA, failure.errorCode().kind());
        assertEquals(expected, failure.context());
    }

    @Test
    void foreignKeysOffRequiredCarriesItsCodeKindAndContext() {
        ForeignKeysOffRequiredException failure = new ForeignKeysOffRequiredException("users", "rebuild needed");

        assertEquals(DiwanDatabaseErrorCode.FOREIGN_KEYS_OFF_REQUIRED, failure.errorCode());
        assertEquals(ErrorKind.USAGE, failure.errorCode().kind());
        assertEquals(Collections.singletonMap("table", "users"), failure.context());
        assertEquals("diwan.database.FOREIGN_KEYS_OFF_REQUIRED: rebuild needed", failure.getMessage());
    }

    @Test
    void migrationChecksumCarriesItsCodeKindAndContext() {
        MigrationChecksumException failure = new MigrationChecksumException(Arrays.asList(
                new MigrationChecksumException.Mismatch("a", "v1", "v2"),
                new MigrationChecksumException.Mismatch("b", "v1", "v2")));

        assertEquals(MigrationErrorCode.MIGRATION_CHECKSUM_MISMATCH, failure.errorCode());
        assertEquals(ErrorKind.USAGE, failure.errorCode().kind());
        assertEquals(Collections.singletonMap("count", Integer.valueOf(2)), failure.context());
    }

    @Test
    void missingMigrationsCarriesItsCodeKindAndContext() {
        MissingMigrationsException failure = new MissingMigrationsException(Arrays.asList("x", "y", "z"));

        assertEquals(MigrationErrorCode.MIGRATIONS_MISSING, failure.errorCode());
        assertEquals(ErrorKind.CONFIG, failure.errorCode().kind());
        assertEquals(Collections.singletonMap("count", Integer.valueOf(3)), failure.context());
    }
}
