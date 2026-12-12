// --- about start ---
// desc: Tests how the dialect registry picks a dialect from a product name and reports a missing
//   or broken provider.
// --- about end ---
package org.aristonis.diwan.database.jdbc.spi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.ServiceConfigurationError;
import java.util.Set;
import org.aristonis.diwan.database.driver.DriverCapability;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.junit.jupiter.api.Test;

class JdbcDialectsTest {

    private static final class NamedDialect implements JdbcDialect {

        private final String name;

        NamedDialect(String name) {
            this.name = name;
        }

        @Override
        public String name() {
            return name;
        }

        @Override
        public Set<DriverCapability> capabilities() {
            return Collections.emptySet();
        }

        @Override
        public JdbcFailureTranslator failures() {
            return GenericJdbcDialect.INSTANCE.failures();
        }

        @Override
        public Optional<JdbcLockWait> lockWait() {
            return Optional.empty();
        }

        @Override
        public Optional<JdbcTransactionSettings> transactionSettings() {
            return Optional.empty();
        }
    }

    private abstract static class Base implements JdbcDialectProvider {

        private final String supported;
        private final int priority;
        private final JdbcDialect dialect;

        Base(String supported, int priority, String dialectName) {
            this.supported = supported;
            this.priority = priority;
            this.dialect = new NamedDialect(dialectName);
        }

        @Override
        public boolean supports(String productName) {
            return supported.equals(productName);
        }

        @Override
        public int priority() {
            return priority;
        }

        @Override
        public JdbcDialect dialect() {
            return dialect;
        }
    }

    private static final class PostgresLow extends Base {
        PostgresLow() {
            super("postgresql", 0, "low");
        }
    }

    private static final class PostgresHigh extends Base {
        PostgresHigh() {
            super("postgresql", 5, "high");
        }
    }

    private static final class TieA extends Base {
        TieA() {
            super("tie", 1, "a");
        }
    }

    private static final class TieB extends Base {
        TieB() {
            super("tie", 1, "b");
        }
    }

    private static JdbcDialects registry(JdbcDialectProvider... providers) {
        return new JdbcDialects(List.of(providers));
    }

    @Test
    void unknownProductNameGetsTheGenericDialect() {
        JdbcDialects registry = registry(new PostgresLow());

        assertSame(GenericJdbcDialect.INSTANCE, registry.find("H2"));
        assertSame(GenericJdbcDialect.INSTANCE, registry.findLenient("H2"));
    }

    @Test
    void nullProductNameGetsTheGenericDialectWithoutThrowing() {
        JdbcDialects registry = registry();

        assertSame(GenericJdbcDialect.INSTANCE, registry.find(null));
        assertSame(GenericJdbcDialect.INSTANCE, registry.findLenient(null));
    }

    @Test
    void matchesTheProductNameWholeAndIgnoringAsciiCase() {
        JdbcDialects registry = registry(new PostgresLow());

        assertEquals("low", registry.find("PostgreSQL").name());
        assertEquals("low", registry.find("POSTGRESQL").name());
        assertEquals("low", registry.find("postgresql").name());
    }

    @Test
    void doesNotMatchALongSLookalikeLetter() {
        JdbcDialects registry = registry(new PostgresLow());

        assertSame(GenericJdbcDialect.INSTANCE, registry.find("Poſtgre" + "SQL"));
    }

    @Test
    void givesTheSameResultsUnderTurkishDefaultLocale() {
        Locale saved = Locale.getDefault();
        try {
            Locale.setDefault(new Locale("tr", "TR"));
            JdbcDialects registry = registry(new PostgresLow());

            assertEquals("low", registry.find("POSTGRESQL").name());
            assertEquals("low", registry.find("PostgreSQL").name());
            assertSame(GenericJdbcDialect.INSTANCE, registry.find("Poſtgre" + "SQL"));
        } finally {
            Locale.setDefault(saved);
        }
    }

    @Test
    void higherPriorityWins() {
        assertEquals("high", registry(new PostgresLow(), new PostgresHigh()).find("postgresql").name());
        assertEquals("high", registry(new PostgresHigh(), new PostgresLow()).find("postgresql").name());
    }

    @Test
    void equalPriorityGoesByProviderClassNameWhateverTheListOrder() {
        assertEquals("a", registry(new TieA(), new TieB()).find("tie").name());
        assertEquals("a", registry(new TieB(), new TieA()).find("tie").name());
    }

    @Test
    void supportedNameWithoutProviderFailsWithTheMissingArtifact() {
        DiwanDatabaseException postgres = assertThrows(DiwanDatabaseException.class,
                () -> registry().find("PostgreSQL"));
        DiwanDatabaseException sqlite = assertThrows(DiwanDatabaseException.class,
                () -> registry().find("SQLite 3.45"));

        Map<String, Object> expectedPostgres = new LinkedHashMap<>();
        expectedPostgres.put("database", "PostgreSQL");
        expectedPostgres.put("artifact", "diwan-database-pgsql");
        Map<String, Object> expectedSqlite = new LinkedHashMap<>();
        expectedSqlite.put("database", "SQLite 3.45");
        expectedSqlite.put("artifact", "diwan-database-sqlite-jdbc");
        assertEquals(DiwanDatabaseErrorCode.DIALECT_MODULE_MISSING, postgres.errorCode());
        assertEquals(expectedPostgres, postgres.context());
        assertEquals(DiwanDatabaseErrorCode.DIALECT_MODULE_MISSING, sqlite.errorCode());
        assertEquals(expectedSqlite, sqlite.context());
    }

    @Test
    void findLenientNeverThrowsForASupportedNameWithoutProvider() {
        JdbcDialects registry = registry();

        assertSame(GenericJdbcDialect.INSTANCE, registry.findLenient("PostgreSQL"));
        assertSame(GenericJdbcDialect.INSTANCE, registry.findLenient("SQLite"));
    }

    @Test
    void providerThatFailsToLoadGivesAProviderFailedError() {
        ServiceConfigurationError failure = new ServiceConfigurationError(
                JdbcDialectProvider.class.getName() + ": Provider com.example.Broken not found");
        Iterable<JdbcDialectProvider> broken = () -> new Iterator<JdbcDialectProvider>() {
            @Override
            public boolean hasNext() {
                throw failure;
            }

            @Override
            public JdbcDialectProvider next() {
                throw failure;
            }
        };

        DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                () -> JdbcDialects.create(Collections.emptyList(), broken));

        assertEquals(DiwanDatabaseErrorCode.DIALECT_PROVIDER_FAILED, error.errorCode());
        assertSame(failure, error.getCause());
        assertNotNull(error.context().get("provider"));
    }

    @Test
    void anUnknownSqliteLookalikeNameIsGenericButTheSupportedNamesFailFast() {
        JdbcDialects registry = registry();

        assertSame(GenericJdbcDialect.INSTANCE, registry.find("sqlite3"));
        assertSame(GenericJdbcDialect.INSTANCE, registry.find("sqlitex"));
        assertEquals(DiwanDatabaseErrorCode.DIALECT_MODULE_MISSING,
                assertThrows(DiwanDatabaseException.class, () -> registry.find("SQLite 3.45")).errorCode());
        assertEquals(DiwanDatabaseErrorCode.DIALECT_MODULE_MISSING,
                assertThrows(DiwanDatabaseException.class, () -> registry.find("PostgreSQL")).errorCode());
    }
}
