// --- about start ---
// desc: Builds SQL exceptions that look to the dialect like ones the PostgreSQL server sent or
//   the driver raised itself, without a server.
// outline: answered, raised, ServerSideException
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import java.sql.SQLException;

/**
 * Test failures shaped like the driver's own exception: it exposes the server's error message by
 * name, and that message is {@code null} for a failure the driver raised on the client side.
 */
final class PostgresServerFailure {

    private PostgresServerFailure() {
    }

    /**
     * Builds a failure that carries a server error message.
     *
     * @param state the SQL state, may be {@code null}
     * @return the failure
     */
    static SQLException answered(String state) {
        return new ServerSideException(state, new Object());
    }

    /**
     * Builds a failure the driver raised on the client side, with no server error message.
     *
     * @param state the SQL state, may be {@code null}
     * @return the failure
     */
    static SQLException raised(String state) {
        return new ServerSideException(state, null);
    }

    /** Stands in for the driver's exception, which exposes the server's error message by name. */
    public static final class ServerSideException extends SQLException {

        private static final long serialVersionUID = 1L;

        private final transient Object serverMessage;

        ServerSideException(String state, Object serverMessage) {
            super("raw text", state);
            this.serverMessage = serverMessage;
        }

        /**
         * Gives the server error message.
         *
         * @return the message, or {@code null} for a failure the driver raised itself
         */
        public Object getServerErrorMessage() {
            return serverMessage;
        }
    }
}
