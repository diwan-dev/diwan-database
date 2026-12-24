// --- about start ---
// desc: Runs work inside a transaction and returns its result.
// outline: run
// --- about end ---
package org.aristonis.diwan.database;

/**
 * Runs work inside a transaction and returns its result.
 *
 * <p>One callback type serves every transaction call, because a {@code Consumer} overload beside a
 * {@code Function} one would make {@code tx -> tx.insert(...)} ambiguous to the compiler. A callback
 * with no result returns {@code null}.
 *
 * @param <T> the type of the result
 */
@FunctionalInterface
public interface TransactionCallback<T> {

    /**
     * Runs the work on the connection of the transaction.
     *
     * @apiNote Pass {@code connection} on to every layer the work calls. The root connection
     *     joins the transaction only on a thread bound to it; otherwise it is refused or runs
     *     outside the transaction. Any failure rolls the transaction back and reaches the caller
     *     unchanged, also a checked exception thrown from a language that does not check
     *     exceptions, such as Kotlin.
     * @param connection the connection that belongs to the transaction, never {@code null}
     * @return the result of the work, may be {@code null}
     */
    T run(Connection connection);
}
