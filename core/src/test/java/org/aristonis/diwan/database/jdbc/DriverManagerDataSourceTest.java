// --- about start ---
// desc: Tests the driver-manager data source for masked string form, masked connection errors and
//   their causes, and unwrap.
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.DriverPropertyInfo;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.util.Properties;
import java.util.function.Function;
import java.util.logging.Logger;
import javax.sql.DataSource;
import org.aristonis.diwan.database.exception.DatabaseConfigException;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.junit.jupiter.api.Test;

class DriverManagerDataSourceTest {

    private static final String UNKNOWN_URL = "jdbc:diwan-no-such-driver://host/db";
    private static final String FAILING_PREFIX = "jdbc:diwan-failing:";

    @Test
    void toStringHidesThePassword() {
        DriverManagerDataSource source = new DriverManagerDataSource(UNKNOWN_URL, "app", "s3cret-value");

        String text = source.toString();

        assertFalse(text.contains("s3cret-value"), text);
        assertTrue(text.contains("app"), text);
        assertTrue(text.contains("DriverManagerDataSource"), text);
    }

    @Test
    void toStringMasksAPasswordParameterInTheUrl() {
        DriverManagerDataSource source = new DriverManagerDataSource(
                "jdbc:diwan://h/db?user=a&password=s3cret-value&ssl=true", null, null);

        String text = source.toString();

        assertFalse(text.contains("s3cret-value"), text);
        assertTrue(text.contains("password=***&ssl=true"), text);
    }

    @Test
    void failsWithAnUnknownUrlWithoutLeakingThePassword() {
        DriverManagerDataSource source = new DriverManagerDataSource(UNKNOWN_URL, "app", "s3cret-value");

        SQLException e = assertThrows(SQLException.class, source::getConnection);
        SQLException other = assertThrows(SQLException.class, () -> source.getConnection("u", "s3cret-value"));

        assertFalse(String.valueOf(e.getMessage()).contains("s3cret-value"));
        assertFalse(String.valueOf(other.getMessage()).contains("s3cret-value"));
    }

    @Test
    void rejectsANullOrEmptyUrl() {
        assertThrows(NullPointerException.class, () -> new DriverManagerDataSource(null, "a", "b"));
        assertEquals(DiwanDatabaseErrorCode.INVALID_CONFIG,
                assertThrows(DatabaseConfigException.class, () -> new DriverManagerDataSource("", "a", "b")).errorCode());
    }

    @Test
    void unsupportedDataSourceFeaturesBehaveSensibly() throws SQLException {
        DataSource source = new DriverManagerDataSource(UNKNOWN_URL, null, null);

        assertNull(source.getLogWriter());
        assertEquals(0, source.getLoginTimeout());
        assertThrows(SQLFeatureNotSupportedException.class, source::getParentLogger);
        assertThrows(SQLFeatureNotSupportedException.class, () -> source.setLogWriter(null));
        assertThrows(SQLFeatureNotSupportedException.class, () -> source.setLoginTimeout(5));
    }

    @Test
    void unwrapReturnsItselfForItsOwnTypesAndFailsForOthers() throws SQLException {
        DataSource source = new DriverManagerDataSource(UNKNOWN_URL, null, null);

        assertTrue(source.isWrapperFor(DataSource.class));
        assertSame(source, source.unwrap(DataSource.class));
        assertFalse(source.isWrapperFor(Runnable.class));
        assertThrows(SQLException.class, () -> source.unwrap(Runnable.class));
    }

    @Test
    void toStringMasksUserInfoAndAlternatePasswordKeys() {
        String text = new DriverManagerDataSource("jdbc:diwan://app:s3cret-value@h/db?pwd=s3cret-two&passwd=s3cret-three",
                null, null).toString();

        assertFalse(text.contains("s3cret"), text);
        assertTrue(text.contains("app:***@h"), text);
    }

    @Test
    void theConnectionErrorMasksSecretsInTheUrlAndKeepsTheSqlState() {
        DriverManagerDataSource source = new DriverManagerDataSource(
                "jdbc:diwan-no-such-driver://app:s3cret-value@h/db?pwd=s3cret-two", null, null);

        SQLException e = assertThrows(SQLException.class, source::getConnection);

        assertFalse(String.valueOf(e.getMessage()).contains("s3cret"), e.getMessage());
        assertTrue(e.getMessage().contains("***"), e.getMessage());
        assertEquals("08001", e.getSQLState());
    }

    @Test
    void theConnectionErrorMasksTheQuotedUrlAndKeepsTheRestOfTheMessage() throws SQLException {
        String url = FAILING_PREFIX + "//u:a b@h/db?password=my pass";

        SQLException e = failureOf(url,
                quoted -> new SQLException("cannot open " + quoted + " after 3 tries"));

        assertEquals("cannot open " + FAILING_PREFIX + "//u:***@h/db?password=*** after 3 tries",
                e.getMessage());
    }

    @Test
    void theConnectionErrorKeepsACauseThatHoldsNoSecret() throws SQLException {
        Exception cause = new IllegalStateException("Connection to h:5432 refused");

        SQLException e = failureOf(FAILING_PREFIX + "//h/db",
                quoted -> new SQLException("failed", cause));

        assertSame(cause, e.getCause());
    }

    @Test
    void theConnectionErrorDropsACauseThatQuotesTheUrl() throws SQLException {
        String url = FAILING_PREFIX + "//u:a b@h/db";

        SQLException e = failureOf(url, quoted -> {
            Exception root = new IllegalArgumentException("bad " + quoted);
            return new SQLException("failed", new IllegalStateException("outer", root));
        });

        assertNull(e.getCause());
    }

    @Test
    void theConnectionErrorDropsACauseWhoseNextExceptionHoldsASecret() throws SQLException {
        SQLException cause = new SQLException("outer");
        cause.setNextException(new SQLException("password=s3cret-value"));

        SQLException e = failureOf(FAILING_PREFIX + "//h/db",
                quoted -> new SQLException("failed", cause));

        assertNull(e.getCause());
    }

    private static SQLException failureOf(String url, Function<String, SQLException> failure)
            throws SQLException {
        Driver driver = new FailingDriver(failure);
        DriverManager.registerDriver(driver);
        try {
            return assertThrows(SQLException.class,
                    new DriverManagerDataSource(url, null, null)::getConnection);
        } finally {
            DriverManager.deregisterDriver(driver);
        }
    }

    private record FailingDriver(Function<String, SQLException> failure) implements Driver {

        @Override
        public Connection connect(String url, Properties info) throws SQLException {
            if (!acceptsURL(url)) {
                return null;
            }
            throw failure.apply(url);
        }

        @Override
        public boolean acceptsURL(String url) {
            return url.startsWith(FAILING_PREFIX);
        }

        @Override
        public DriverPropertyInfo[] getPropertyInfo(String url, Properties info) {
            return new DriverPropertyInfo[0];
        }

        @Override
        public int getMajorVersion() {
            return 1;
        }

        @Override
        public int getMinorVersion() {
            return 0;
        }

        @Override
        public boolean jdbcCompliant() {
            return false;
        }

        @Override
        public Logger getParentLogger() throws SQLFeatureNotSupportedException {
            throw new SQLFeatureNotSupportedException("no parent logger");
        }
    }
}
