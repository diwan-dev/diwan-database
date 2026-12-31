// --- about start ---
// desc: Tests how the xerial failure rules decide a constraint kind: the extended result code
//   first, then the lead token, then the start of the message text.
// --- about end ---
package org.aristonis.diwan.database.sqlite.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.jdbc.JdbcFailures;
import org.junit.jupiter.api.Test;
import org.sqlite.SQLiteErrorCode;
import org.sqlite.SQLiteException;

class XerialFailuresTest {

    private static final Set<DriverFailureKind> NONE = EnumSet.noneOf(DriverFailureKind.class);
    private static final String FOREIGN_KEY_TEXT = "[SQLITE_CONSTRAINT_FOREIGNKEY] FOREIGN KEY constraint failed";

    private static Set<DriverFailureKind> kinds(SQLException failure) {
        return JdbcFailures.translate(failure, XerialDialect.INSTANCE).kinds();
    }

    private static Set<DriverFailureKind> kindsOf(DriverFailureKind kind) {
        return EnumSet.of(kind);
    }

    @Test
    void anExtendedUniqueCodeWinsOverAContradictingMessage() {
        SQLException failure = new SQLiteException(FOREIGN_KEY_TEXT, SQLiteErrorCode.SQLITE_CONSTRAINT_UNIQUE);

        assertEquals(kindsOf(DriverFailureKind.UNIQUE_VIOLATION), kinds(failure));
    }

    @Test
    void everyExtendedConstraintCodeDecidesAloneEvenWithAContradictingMessage() {
        String contradiction = "[SQLITE_CONSTRAINT_UNIQUE] UNIQUE constraint failed: t.a";

        assertEquals(kindsOf(DriverFailureKind.FOREIGN_KEY_VIOLATION), kinds(
                new SQLiteException(contradiction, SQLiteErrorCode.SQLITE_CONSTRAINT_FOREIGNKEY)));
        assertEquals(kindsOf(DriverFailureKind.NOT_NULL_VIOLATION), kinds(
                new SQLiteException(contradiction, SQLiteErrorCode.SQLITE_CONSTRAINT_NOTNULL)));
        assertEquals(kindsOf(DriverFailureKind.CHECK_VIOLATION), kinds(
                new SQLiteException(contradiction, SQLiteErrorCode.SQLITE_CONSTRAINT_CHECK)));
        assertEquals(kindsOf(DriverFailureKind.UNIQUE_VIOLATION), kinds(
                new SQLiteException("[SQLITE_CONSTRAINT_CHECK] CHECK constraint failed: x",
                        SQLiteErrorCode.SQLITE_CONSTRAINT_PRIMARYKEY)));
    }

    @Test
    void thePrimaryConstraintCodeLetsTheLeadTokenDecide() {
        SQLException failure = new SQLiteException(
                "[SQLITE_CONSTRAINT_NOTNULL] A NOT NULL constraint failed (NOT NULL constraint failed: t.a)",
                SQLiteErrorCode.SQLITE_CONSTRAINT);

        assertEquals(kindsOf(DriverFailureKind.NOT_NULL_VIOLATION), kinds(failure));
    }

    @Test
    void theLeadTokenDecidesEvenWhenTheTextAfterItNamesAnotherKind() {
        SQLException failure = new SQLiteException(
                "[SQLITE_CONSTRAINT_CHECK] A CHECK constraint failed (UNIQUE constraint failed: t.a)",
                SQLiteErrorCode.SQLITE_CONSTRAINT);

        assertEquals(kindsOf(DriverFailureKind.CHECK_VIOLATION), kinds(failure));
    }

    @Test
    void anUnknownLeadTokenGivesNoKindAndNoTextFallback() {
        SQLException failure = new SQLiteException(
                "[SQLITE_CONSTRAINT_FUTURE] UNIQUE constraint failed: t.a", SQLiteErrorCode.SQLITE_CONSTRAINT);

        assertEquals(NONE, kinds(failure));
    }

    @Test
    void aPlainFailureWithTheBareCodeAndNoTokenReadsTheTextAtItsStart() {
        assertEquals(kindsOf(DriverFailureKind.UNIQUE_VIOLATION),
                kinds(new SQLException("UNIQUE constraint failed: t.a", null, 19)));
        assertEquals(kindsOf(DriverFailureKind.FOREIGN_KEY_VIOLATION),
                kinds(new SQLException("FOREIGN KEY constraint failed", null, 19)));
        assertEquals(kindsOf(DriverFailureKind.CHECK_VIOLATION),
                kinds(new SQLException("CHECK constraint failed: positive", null, 19)));
        assertEquals(kindsOf(DriverFailureKind.NOT_NULL_VIOLATION),
                kinds(new SQLException("NOT NULL constraint failed: t.a", null, 19)));
    }

    @Test
    void aMarkerThatIsNotAtTheStartOfTheTextGivesNoKind() {
        assertEquals(NONE, kinds(new SQLException("x: UNIQUE constraint failed", null, 19)));
    }

    @Test
    void aPlainFailureWhoseCodeIsAnExactExtendedCodeStillDecides() {
        assertEquals(kindsOf(DriverFailureKind.UNIQUE_VIOLATION),
                kinds(new SQLException("other text", null, 2067)));
        assertEquals(kindsOf(DriverFailureKind.CHECK_VIOLATION),
                kinds(new SQLException("NOT NULL constraint failed: t.a", null, 275)));
    }

    @Test
    void theLeadTokenIsCaseSensitive() {
        SQLException failure = new SQLException("[sqlite_constraint_unique] x", null, 19);

        assertEquals(NONE, kinds(failure));
    }

    @Test
    void theLeadTokenReadingDoesNotDependOnTheDefaultLocale() {
        Locale saved = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));

            assertEquals(NONE, kinds(new SQLException("[sqlite_constraint_unique] x", null, 19)));
            assertEquals(kindsOf(DriverFailureKind.UNIQUE_VIOLATION), kinds(new SQLException(
                    "[SQLITE_CONSTRAINT_UNIQUE] A UNIQUE constraint failed (UNIQUE constraint failed: t.a)",
                    null, 19)));
            assertEquals(kindsOf(DriverFailureKind.UNIQUE_VIOLATION), kinds(new SQLiteException(
                    "x", SQLiteErrorCode.SQLITE_CONSTRAINT_UNIQUE)));
        } finally {
            Locale.setDefault(saved);
        }
    }

    @Test
    void anOldXerialWithoutTheResultCodeFallsBackToTheLeadToken() {
        SQLException failure = new SQLiteException("[SQLITE_CONSTRAINT_UNIQUE] A UNIQUE constraint failed",
                SQLiteErrorCode.SQLITE_CONSTRAINT) {
            private static final long serialVersionUID = 1L;

            @Override
            public SQLiteErrorCode getResultCode() {
                throw new NoSuchMethodError("getResultCode");
            }
        };

        assertEquals(kindsOf(DriverFailureKind.UNIQUE_VIOLATION), kinds(failure));
    }

    @Test
    void theExtendedCodeOfAXerialExceptionIsRead() {
        assertEquals(2067, XerialCode.extended(
                new SQLiteException("x", SQLiteErrorCode.SQLITE_CONSTRAINT_UNIQUE)));
        assertEquals(19, XerialCode.extended(new SQLiteException("x", SQLiteErrorCode.SQLITE_CONSTRAINT)));
    }

    @Test
    void aFailureThatIsNotAXerialExceptionHasNoExtendedCode() {
        assertEquals(XerialCode.NO_CODE, XerialCode.extended(new SQLException("x", null, 2067)));
        assertEquals(-1, XerialCode.NO_CODE);
    }

    @Test
    void aXerialExceptionWithAMissingOrFailingResultCodeHasNoExtendedCode() {
        SQLiteException missing = new SQLiteException("x", SQLiteErrorCode.SQLITE_CONSTRAINT) {
            private static final long serialVersionUID = 1L;

            @Override
            public SQLiteErrorCode getResultCode() {
                return null;
            }
        };
        SQLiteException failing = new SQLiteException("x", SQLiteErrorCode.SQLITE_CONSTRAINT) {
            private static final long serialVersionUID = 1L;

            @Override
            public SQLiteErrorCode getResultCode() {
                throw new IllegalStateException("broken");
            }
        };

        assertEquals(XerialCode.NO_CODE, XerialCode.extended(missing));
        assertEquals(XerialCode.NO_CODE, XerialCode.extended(failing));
    }

    @Test
    void theConstraintDetailsComeFromTheMessageOnlyForTheKindsThatNeedThem() {
        SQLException unique = new SQLiteException(
                "[SQLITE_CONSTRAINT_UNIQUE] A UNIQUE constraint failed (UNIQUE constraint failed: u.email)",
                SQLiteErrorCode.SQLITE_CONSTRAINT_UNIQUE);
        SQLException foreign = new SQLiteException(
                "[SQLITE_CONSTRAINT_FOREIGNKEY] FOREIGN KEY constraint failed (UNIQUE constraint failed: u.a)",
                SQLiteErrorCode.SQLITE_CONSTRAINT_FOREIGNKEY);

        assertEquals(java.util.Arrays.asList("email"),
                JdbcFailures.translate(unique, XerialDialect.INSTANCE).error().columns());
        assertTrue(JdbcFailures.translate(foreign, XerialDialect.INSTANCE).error().columns().isEmpty());
    }
}
