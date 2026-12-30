// --- about start ---
// desc: Tests which failed connection attempts are reported as no connection to hand out.
// outline: JdbcConnectFailureTest
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.aristonis.diwan.contracts.error.ErrorKind;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.driver.DriverSession;
import org.aristonis.diwan.database.exception.DiwanDatabaseDriverErrorCode;
import org.aristonis.diwan.database.exception.DriverException;
import org.aristonis.diwan.database.exception.QueryException;
import org.aristonis.diwan.database.jdbc.spi.GenericJdbcDialect;
import org.junit.jupiter.api.Test;

/** Which failed connection attempts are reported as no connection to hand out. */
class JdbcConnectFailureTest {

    private static final String FULL_SERVER_STATE = "53300";
    private static final String PRODUCT = "Fake";

    /** Hands out fake connections until told to fail. */
    private static final class Provider implements JdbcConnectionProvider {
        private final AtomicInteger acquires = new AtomicInteger();
        private SQLException acquireFailure;
        private SQLException releaseFailure;
        private Connection connection = FakeJdbcSource.connection(PRODUCT, "p", new ArrayList<>());

        @Override
        public Connection acquire() throws SQLException {
            acquires.incrementAndGet();
            if (acquireFailure != null) {
                throw acquireFailure;
            }
            return connection;
        }

        @Override
        public void release(Connection released) throws SQLException {
            if (releaseFailure != null) {
                throw releaseFailure;
            }
        }
    }

    private static Provider failing(SQLException failure) {
        Provider provider = new Provider();
        provider.acquireFailure = failure;
        return provider;
    }

    private static DriverException openFailure(SQLException failure) {
        JdbcDriver driver = new JdbcDriver(failing(failure));
        return assertThrows(DriverException.class, driver::open);
    }

    private static SQLException fullServer() {
        return new SQLException("raw", FULL_SERVER_STATE, 0);
    }

    private static SQLException exhaustedPool() {
        return new SQLTransientConnectionException("timed out");
    }

    // The shape of a pool that gave up after its own connection attempts failed.
    private static SQLException poolAfterFailedConnect(String state) {
        SQLException last = new SQLException("raw", state, 0);
        SQLException timedOut = new SQLTransientConnectionException("timed out", state, 0, last);
        timedOut.setNextException(last);
        return timedOut;
    }

    private static void assertUnavailable(DriverException failure) {
        assertTrue(failure.kinds().contains(DriverFailureKind.CONNECTION_UNAVAILABLE), failure.getMessage());
        assertEquals(DiwanDatabaseDriverErrorCode.CONNECTION_UNAVAILABLE, failure.errorCode());
        assertEquals(ErrorKind.TRANSIENT, failure.errorCode().kind());
        assertEquals("DWN-CNX-0002", failure.error().code());
    }

    private static void assertNotUnavailable(DriverException failure) {
        assertFalse(failure.kinds().contains(DriverFailureKind.CONNECTION_UNAVAILABLE), failure.getMessage());
    }

    private static Connection throwingOn(String methodName, SQLException failure) {
        Connection real = FakeJdbcSource.connection(PRODUCT, "p", new ArrayList<>());
        return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                new Class<?>[] {Connection.class}, (proxy, method, args) -> {
                    if (method.getName().equals(methodName)) {
                        throw failure;
                    }
                    try {
                        return method.invoke(real, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }

    @Test
    void aServerWithNoFreeSlotIsUnavailable() {
        DriverException failure = openFailure(fullServer());

        assertUnavailable(failure);
        assertEquals(FULL_SERVER_STATE, failure.sqlState().orElseThrow());
    }

    @Test
    void theFullServerStateDeeperInTheChainCounts() {
        SQLException wrapper = new SQLException("wrapped");
        wrapper.initCause(fullServer());

        assertUnavailable(openFailure(wrapper));
    }

    @Test
    void aPoolThatGaveUpOnAFullServerIsUnavailable() {
        assertUnavailable(openFailure(poolAfterFailedConnect(FULL_SERVER_STATE)));
    }

    @Test
    void anExhaustedPoolIsUnavailable() {
        assertUnavailable(openFailure(exhaustedPool()));
    }

    @Test
    void aTransientFailureWithACauseStaysAsItIs() {
        assertNotUnavailable(openFailure(
                new SQLTransientConnectionException("timed out", new IllegalStateException("bad path"))));
    }

    @Test
    void aTransientFailureWithANextExceptionStaysAsItIs() {
        SQLException failure = exhaustedPool();
        failure.setNextException(new SQLException("bad path"));

        assertNotUnavailable(openFailure(failure));
    }

    @Test
    void aTransientFailureWithAnotherStateStaysAsItIs() {
        assertNotUnavailable(openFailure(new SQLTransientConnectionException("timed out", "HY000")));
    }

    @Test
    void aPlainFailureWithoutAStateStaysAsItIs() {
        assertNotUnavailable(openFailure(new SQLException("no such file")));
    }

    @Test
    void aWrappedWrongLoginStaysAsItIs() {
        DriverException failure = openFailure(poolAfterFailedConnect("28P01"));

        assertNotUnavailable(failure);
        assertEquals("28P01", failure.sqlState().orElseThrow());
    }

    @Test
    void aWrappedUnknownDatabaseStaysAsItIs() {
        DriverException failure = openFailure(poolAfterFailedConnect("3D000"));

        assertNotUnavailable(failure);
        assertEquals("3D000", failure.sqlState().orElseThrow());
    }

    @Test
    void aWrappedLostConnectionStaysLost() {
        DriverException failure = openFailure(poolAfterFailedConnect("08001"));

        assertNotUnavailable(failure);
        assertTrue(failure.kinds().contains(DriverFailureKind.CONNECTION_LOST));
    }

    @Test
    void aLostConnectionBesideTheFullServerStateStaysLost() {
        SQLException failure = fullServer();
        failure.setNextException(new SQLException("raw", "08006", 0));

        DriverException translated = openFailure(failure);

        assertNotUnavailable(translated);
        assertTrue(translated.kinds().contains(DriverFailureKind.CONNECTION_LOST));
    }

    @Test
    void aFirstReadOfTheDescriptionReportsNoFreeConnection() {
        JdbcDriver driver = new JdbcDriver(failing(exhaustedPool()));

        assertUnavailable(assertThrows(DriverException.class, driver::info));
    }

    @Test
    void aLaterConnectReportsNoFreeConnectionOnceTheDialectIsKnown() {
        Provider provider = new Provider();
        JdbcDriver driver = new JdbcDriver(provider);
        driver.info();
        provider.acquireFailure = fullServer();

        assertUnavailable(assertThrows(DriverException.class, driver::open));
    }

    @Test
    void anExplicitDialectReportsNoFreeConnection() {
        JdbcDriver driver = new JdbcDriver(failing(exhaustedPool()), GenericJdbcDialect.INSTANCE);

        assertUnavailable(assertThrows(DriverException.class, driver::open));
    }

    @Test
    void theDriverDescriptionOfAConnectionReportsTheCode() {
        org.aristonis.diwan.database.Connection db = org.aristonis.diwan.database.Connection.builder()
                .name("main").driver(new JdbcDriver(failing(exhaustedPool()))).build();

        QueryException failure = assertThrows(QueryException.class, db::getDriverInfo);

        assertEquals(DiwanDatabaseDriverErrorCode.CONNECTION_UNAVAILABLE, failure.errorCode());
    }

    @Test
    void aTransactionThatCannotConnectIsNotRetriedAndThePolicyIsNotAsked() {
        Provider provider = failing(exhaustedPool());
        List<Object> asked = new ArrayList<>();
        AtomicInteger runs = new AtomicInteger();
        org.aristonis.diwan.database.Connection db = org.aristonis.diwan.database.Connection.builder()
                .name("main").driver(new JdbcDriver(provider))
                .retryPolicy(attempt -> asked.add(attempt))
                .build();

        QueryException failure = assertThrows(QueryException.class,
                () -> db.transaction(tx -> runs.incrementAndGet(), 3));

        assertEquals(DiwanDatabaseDriverErrorCode.CONNECTION_UNAVAILABLE, failure.errorCode());
        assertEquals(1, provider.acquires.get());
        assertEquals(0, runs.get());
        assertTrue(asked.isEmpty());
    }

    @Test
    void aMetadataFailureKeepsItsKinds() {
        for (SQLException raised : new SQLException[] {fullServer(), exhaustedPool()}) {
            Provider provider = new Provider();
            provider.connection = throwingOn("getMetaData", raised);
            JdbcDriver driver = new JdbcDriver(provider);

            assertNotUnavailable(assertThrows(DriverException.class, driver::info));
        }
    }

    @Test
    void aReleaseFailureKeepsItsKinds() {
        for (SQLException raised : new SQLException[] {fullServer(), exhaustedPool()}) {
            Provider provider = new Provider();
            provider.releaseFailure = raised;
            JdbcDriver driver = new JdbcDriver(provider);

            assertNotUnavailable(assertThrows(DriverException.class, driver::info));
        }
    }

    @Test
    void aStatementFailureKeepsItsKinds() {
        Provider provider = new Provider();
        provider.connection = throwingOn("prepareStatement", fullServer());

        try (DriverSession session = new JdbcDriver(provider).open()) {
            assertNotUnavailable(assertThrows(DriverException.class,
                    () -> session.query("select 1", new ArrayList<>())));
        }
    }
}
