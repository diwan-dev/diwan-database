// --- about start ---
// desc: Tests that no error code name is used by two of the diwan-database code enums.
// --- about end ---
package org.aristonis.diwan.database.testing;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.aristonis.diwan.contracts.error.ErrorCode;
import org.aristonis.diwan.database.eloquent.exception.EloquentErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseDriverErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.migrations.MigrationErrorCode;
import org.aristonis.diwan.database.pgsql.PostgresErrorCode;
import org.aristonis.diwan.database.sqlite.SqliteErrorCode;
import org.junit.jupiter.api.Test;

class ErrorCodeNamesTest {

    private static final List<Class<? extends ErrorCode>> ENUMS = List.of(
            DiwanDatabaseErrorCode.class,
            MigrationErrorCode.class,
            DiwanDatabaseDriverErrorCode.class,
            EloquentErrorCode.class,
            TestingErrorCode.class,
            SqliteErrorCode.class,
            PostgresErrorCode.class);

    @Test
    void noCaseNameAppearsInTwoCodeEnums() {
        Map<String, String> owners = new HashMap<>();
        StringBuilder duplicates = new StringBuilder();

        for (Class<? extends ErrorCode> type : ENUMS) {
            for (ErrorCode constant : type.getEnumConstants()) {
                String previous = owners.put(constant.caseName(), type.getSimpleName());
                if (previous != null) {
                    duplicates.append(constant.caseName()).append(" in ").append(previous).append(" and ")
                            .append(type.getSimpleName()).append("; ");
                }
            }
        }

        assertTrue(duplicates.length() == 0, "duplicate case names: " + duplicates);
    }
}
