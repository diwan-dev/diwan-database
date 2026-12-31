// --- about start ---
// desc: Reads the failures of one database into failure kinds, constraint details and data
//   reasons.
// outline: addKinds, constraint, dataReason, codeName, isConnectionLost, hint, isServerAnswer
// --- about end ---
package org.aristonis.diwan.database.jdbc.spi;

import java.sql.SQLException;
import java.util.Optional;
import java.util.Set;
import org.aristonis.diwan.database.driver.ConstraintDetails;
import org.aristonis.diwan.database.driver.DataReason;
import org.aristonis.diwan.database.driver.DriverFailureKind;
import org.aristonis.diwan.database.driver.LostConnectionStates;

/**
 * Reads the failures of one database.
 *
 * <p>The standard SQL state kinds are computed for every dialect; a translator adds only what is
 * special to its database. It reads SQL states and vendor codes, never message text, except where the
 * database offers nothing else.
 */
public interface JdbcFailureTranslator {

    /**
     * Adds the kinds that one link of a failure chain earns from the database's own codes.
     *
     * @param e the failure, never {@code null}
     * @param kinds the kinds found so far, changed in place
     */
    void addKinds(SQLException e, Set<DriverFailureKind> kinds);

    /**
     * Reads the constraint name, table and columns of a constraint failure.
     *
     * @param e the failure, never {@code null}
     * @param kinds the kinds found for the whole failure, never {@code null}
     * @return the details, never {@code null}
     */
    ConstraintDetails constraint(SQLException e, Set<DriverFailureKind> kinds);

    /**
     * Gives the reason of a data exception.
     *
     * @param e the failure, never {@code null}
     * @return the reason, or empty when the failure is not a data exception
     */
    Optional<DataReason> dataReason(SQLException e);

    /**
     * Names a vendor result code.
     *
     * @param vendorCode the vendor code of a failure
     * @return the symbolic name, or empty when the database has none for it
     */
    Optional<String> codeName(int vendorCode);

    /**
     * Tells whether a SQL state means the connection to the server is lost.
     *
     * @param sqlState the SQL state, may be {@code null}
     * @return {@code true} for a connection loss; by default every state of class 08, the connection exceptions of SQL;
     *     a database with further states of its own overrides this
     */
    default boolean isConnectionLost(String sqlState) {
        return LostConnectionStates.isLost(sqlState);
    }

    /**
     * Gives a short sentence the database adds to the message of a failure with a SQL state, such as
     * how to avoid it.
     *
     * @param sqlState the SQL state, may be {@code null}
     * @return the hint, a sentence that starts with a space; empty by default, and when the database
     *     has none for the state
     */
    default Optional<String> hint(String sqlState) {
        return Optional.empty();
    }

    /**
     * Tells whether a failure carries an answer of the server, not an error the driver raised itself.
     *
     * @param e the failure, never {@code null}
     * @return {@code true} when the server answered; {@code true} by default
     */
    default boolean isServerAnswer(SQLException e) {
        return true;
    }
}
