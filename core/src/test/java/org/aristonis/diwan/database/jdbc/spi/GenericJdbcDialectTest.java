// --- about start ---
// desc: Tests that the generic dialect reports nothing special and keeps the standard JDBC
//   behaviour.
// --- about end ---
package org.aristonis.diwan.database.jdbc.spi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.aristonis.diwan.database.driver.ConstraintDetails;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.junit.jupiter.api.Test;

class GenericJdbcDialectTest {

    private final JdbcDialect dialect = GenericJdbcDialect.INSTANCE;

    @Test
    void isNamedGenericAndHasNoCapabilitiesLockWaitOrSettings() {
        assertEquals("generic", dialect.name());
        assertTrue(dialect.capabilities().isEmpty());
        assertFalse(dialect.lockWait().isPresent());
        assertFalse(dialect.transactionSettings().isPresent());
    }

    @Test
    void translatorAddsNoKindsAndNoDataReasonOrCodeName() {
        SQLException failure = new SQLException("boom", "22001", 7);
        Set<DriverFailureKind> kinds = EnumSet.noneOf(DriverFailureKind.class);

        dialect.failures().addKinds(failure, kinds);

        assertTrue(kinds.isEmpty());
        assertFalse(dialect.failures().dataReason(failure).isPresent());
        assertFalse(dialect.failures().codeName(7).isPresent());
    }

    @Test
    void translatorReadsNoConstraintDetails() {
        SQLException failure = new SQLException("UNIQUE constraint failed: users.email", "23505");

        ConstraintDetails details = dialect.failures().constraint(failure, EnumSet.noneOf(DriverFailureKind.class));

        assertFalse(details.key().isPresent());
        assertFalse(details.table().isPresent());
        assertTrue(details.columns().isEmpty());
    }

    @Test
    void translatorTreatsClassZeroEightAsLostAndEveryFailureAsAServerAnswer() {
        assertTrue(dialect.failures().isConnectionLost("08006"));
        assertFalse(dialect.failures().isConnectionLost("23505"));
        assertTrue(dialect.failures().isServerAnswer(new SQLException("x")));
    }

    @Test
    void splitScriptReturnsTheWholeScript() {
        assertEquals(List.of("a; b"), dialect.splitScript("a; b"));
    }

    @Test
    void bindCallsSetObject() throws SQLException {
        List<Object> calls = new ArrayList<>();
        PreparedStatement statement = (PreparedStatement) Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[] {PreparedStatement.class}, (proxy, method, args) -> {
                    if (method.getName().equals("setObject")) {
                        calls.add(args[0]);
                        calls.add(args[1]);
                    }
                    return null;
                });

        dialect.bind(statement, 3, "x");

        assertEquals(List.of(3, "x"), calls);
    }

    @Test
    void keepsTheStandardDefaultsForEverythingElse() throws SQLException {
        Object raw = new Object();

        assertTrue(dialect.readsTemporalTypes());
        assertFalse(dialect.isExactNumeric("NUMERIC"));
        assertSame(raw, dialect.readValue(raw));
        assertFalse(dialect.hasForeignTransaction(null));
        assertFalse(dialect.commitsBySwitchingAutoCommit());
        assertNotNull(dialect.failures());
    }
}
