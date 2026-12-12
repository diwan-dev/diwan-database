// --- about start ---
// desc: Tests which translation rules apply when the product name is unknown, known, or its
//   registry fails.
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.ServiceConfigurationError;
import java.util.Set;
import java.util.function.Supplier;
import org.aristonis.diwan.database.driver.ConstraintDetails;
import org.aristonis.diwan.database.driver.DataReason;
import org.aristonis.diwan.database.driver.DriverCapability;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.exception.DriverException;
import org.aristonis.diwan.database.jdbc.spi.GenericJdbcDialect;
import org.aristonis.diwan.database.jdbc.spi.JdbcDialect;
import org.aristonis.diwan.database.jdbc.spi.JdbcDialectProvider;
import org.aristonis.diwan.database.jdbc.spi.JdbcDialects;
import org.aristonis.diwan.database.jdbc.spi.JdbcFailureTranslator;
import org.aristonis.diwan.database.jdbc.spi.JdbcLockWait;
import org.aristonis.diwan.database.jdbc.spi.JdbcTransactionSettings;
import org.aristonis.diwan.database.sqlite.jdbc.XerialDialect;
import org.junit.jupiter.api.Test;

class JdbcFailuresDialectSeamTest {

    private static final Supplier<JdbcDialects> NEVER_ASKED = () -> {
        throw new AssertionError("the registry must not be asked");
    };

    private static DiwanDatabaseException registryFailure() {
        ServiceConfigurationError broken = new ServiceConfigurationError(
                JdbcDialectProvider.class.getName() + ": Provider com.example.Broken not found");
        Iterable<JdbcDialectProvider> discovered = () -> new Iterator<JdbcDialectProvider>() {
            @Override
            public boolean hasNext() {
                throw broken;
            }

            @Override
            public JdbcDialectProvider next() {
                throw broken;
            }
        };
        return assertThrows(DiwanDatabaseException.class,
                () -> JdbcDialects.create(Collections.<JdbcDialectProvider>emptyList(), discovered));
    }

    private static JdbcConnectionProvider acquireFailingWith(String state) {
        return new JdbcConnectionProvider() {
            @Override
            public Connection acquire() throws SQLException {
                throw new SQLException("raw", state, 0);
            }

            @Override
            public void release(Connection connection) {
                fail("nothing was acquired");
            }
        };
    }

    /** A dialect with the generic rules whose translator also reads one extra state as a lost connection. */
    private static JdbcDialect dialectLosingOn(String lostState) {
        JdbcFailureTranslator generic = GenericJdbcDialect.INSTANCE.failures();
        JdbcFailureTranslator rules = new JdbcFailureTranslator() {
            @Override
            public void addKinds(SQLException e, Set<DriverFailureKind> kinds) {
                generic.addKinds(e, kinds);
            }

            @Override
            public ConstraintDetails constraint(SQLException e, Set<DriverFailureKind> kinds) {
                return generic.constraint(e, kinds);
            }

            @Override
            public Optional<DataReason> dataReason(SQLException e) {
                return generic.dataReason(e);
            }

            @Override
            public Optional<String> codeName(int vendorCode) {
                return generic.codeName(vendorCode);
            }

            @Override
            public boolean isConnectionLost(String sqlState) {
                return lostState.equals(sqlState);
            }
        };
        return new JdbcDialect() {
            @Override
            public String name() {
                return "lossy";
            }

            @Override
            public Set<DriverCapability> capabilities() {
                return Collections.emptySet();
            }

            @Override
            public JdbcFailureTranslator failures() {
                return rules;
            }

            @Override
            public Optional<JdbcLockWait> lockWait() {
                return Optional.empty();
            }

            @Override
            public Optional<JdbcTransactionSettings> transactionSettings() {
                return Optional.empty();
            }
        };
    }

    @Test
    void aConnectFailureUsesTheRulesOfTheKnownDialect() {
        JdbcDriver driver = new JdbcDriver(acquireFailingWith("XX123"), dialectLosingOn("XX123"));

        DriverException onOpen = assertThrows(DriverException.class, driver::open);
        DriverException onInfo = assertThrows(DriverException.class, driver::info);

        assertTrue(onOpen.kinds().contains(DriverFailureKind.CONNECTION_LOST));
        assertTrue(onInfo.kinds().contains(DriverFailureKind.CONNECTION_LOST));
    }

    @Test
    void aConnectFailureWithNoKnownDialectIsReadGenerically() {
        JdbcDriver driver = new JdbcDriver(acquireFailingWith("XX123"), NEVER_ASKED);

        DriverException onOpen = assertThrows(DriverException.class, driver::open);
        DriverException onInfo = assertThrows(DriverException.class, driver::info);

        assertFalse(onOpen.kinds().contains(DriverFailureKind.CONNECTION_LOST));
        assertFalse(onInfo.kinds().contains(DriverFailureKind.CONNECTION_LOST));
    }

    @Test
    void aClassZeroEightConnectFailureWithNoKnownDialectIsALostConnection() {
        JdbcDriver driver = new JdbcDriver(acquireFailingWith("08001"), NEVER_ASKED);

        DriverException failure = assertThrows(DriverException.class, driver::open);

        assertTrue(failure.kinds().contains(DriverFailureKind.CONNECTION_LOST));
    }

    @Test
    void aNullProductNameNeverAsksTheRegistry() {
        DriverException translated = JdbcFailures.translate(new SQLException("raw", "23505", 0), null, NEVER_ASKED);

        assertTrue(translated.isUniqueViolation());
    }

    @Test
    void aFailingRegistryKeepsTheTranslationAndAttachesTheRegistryFailure() {
        DiwanDatabaseException registry = registryFailure();
        SQLException original = new SQLException("raw", "23505", 0);

        DriverException translated = JdbcFailures.translate(original, "PostgreSQL", () -> {
            throw registry;
        });

        assertTrue(translated.isUniqueViolation());
        assertSame(original, translated.getCause());
        assertEquals(Collections.singletonList(registry), Arrays.asList(translated.getSuppressed()));
    }

    @Test
    void aFirstAcquireThatFailsIsTranslatedGenericallyWithoutTheRegistry() {
        JdbcConnectionProvider provider = new JdbcConnectionProvider() {
            @Override
            public Connection acquire() throws SQLException {
                throw new SQLException("raw", "40P01", 0);
            }

            @Override
            public void release(Connection connection) {
                fail("nothing was acquired");
            }
        };

        DriverException failure = assertThrows(DriverException.class,
                () -> new JdbcDriver(provider, NEVER_ASKED).open());

        assertFalse(failure.isConcurrencyFailure());
    }

    @Test
    void markerTextDoesNotOverrideADifferentSqlStateOnGenericPaths() {
        SQLException failure = new SQLException(
                "[SQLITE_CONSTRAINT_UNIQUE] A UNIQUE constraint failed (UNIQUE constraint failed: t.a)", "23502", 19);

        for (String product : Arrays.asList("H2", null)) {
            List<DriverFailureKind> kinds = new ArrayList<>(JdbcFailures.translate(failure, product).kinds());

            assertTrue(kinds.contains(DriverFailureKind.NOT_NULL_VIOLATION), String.valueOf(product));
            assertFalse(kinds.contains(DriverFailureKind.UNIQUE_VIOLATION), String.valueOf(product));
        }
    }

    @Test
    void theCoreRegistryServesTheLoadedProvidersOnTheirExactNamesOnly() {
        JdbcDialects registry = CoreDialects.registry();

        assertSame(GenericJdbcDialect.INSTANCE, registry.find("sqlite3"));
        assertSame(GenericJdbcDialect.INSTANCE, registry.find("sqlitex"));
        assertSame(XerialDialect.INSTANCE, registry.find("SQLite 3.45"));
    }

    @Test
    void aRegistryWithoutProvidersFailsFastForSqliteAndNamesTheSqliteJdbcModule() {
        JdbcDialects registry = JdbcDialects.create(Collections.<JdbcDialectProvider>emptyList(),
                Collections.<JdbcDialectProvider>emptyList());

        DiwanDatabaseException failure = assertThrows(DiwanDatabaseException.class,
                () -> registry.find("SQLite"));

        assertEquals(DiwanDatabaseErrorCode.DIALECT_MODULE_MISSING, failure.errorCode());
        assertEquals("diwan-database-sqlite-jdbc", failure.context().get("artifact"));
    }

    @Test
    void theCoreRegistryFailsFastForPostgreSqlAndTranslatesItGenerically() {
        JdbcDialects registry = CoreDialects.registry();

        DiwanDatabaseException failure = assertThrows(DiwanDatabaseException.class,
                () -> registry.find("PostgreSQL"));

        assertEquals(DiwanDatabaseErrorCode.DIALECT_MODULE_MISSING, failure.errorCode());
        assertEquals("diwan-database-pgsql", failure.context().get("artifact"));
        assertSame(GenericJdbcDialect.INSTANCE, registry.findLenient("PostgreSQL"));
    }

    @Test
    void aPostgreSqlConcurrencyStateIsGenericWithAndWithoutTheProductName() {
        SQLException failure = new SQLException("raw", "40P01", 0);

        assertFalse(JdbcFailures.translate(failure, (String) null).isConcurrencyFailure());
        assertFalse(JdbcFailures.translate(failure, "PostgreSQL").isConcurrencyFailure());
    }

    @Test
    void aDialectInHandTranslatesWithItsOwnRulesAndRejectsNull() {
        SQLException failure = new SQLException("raw", "23505", 0);

        assertTrue(JdbcFailures.translate(failure, GenericJdbcDialect.INSTANCE).isUniqueViolation());
        assertThrows(NullPointerException.class, () -> JdbcFailures.translate(failure, (JdbcDialect) null));
    }
}
