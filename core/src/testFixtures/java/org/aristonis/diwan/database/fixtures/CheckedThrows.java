// --- about start ---
// desc: Test helper that throws a checked exception where the compiler allows none.
// outline: CheckedThrows, sneakyThrow
// --- about end ---
package org.aristonis.diwan.database.fixtures;

/** Static helper for tests that need a checked exception to leave code that declares none. */
public final class CheckedThrows {

    private CheckedThrows() {
    }

    /**
     * Throws the failure as it is, without the compiler's checked-exception rule.
     *
     * @param <T> the result type the calling expression needs
     * @param failure the exception or error to throw, never {@code null}
     * @return never; the type lets the call stand where a value is expected
     */
    public static <T> T sneakyThrow(Throwable failure) {
        return CheckedThrows.<RuntimeException, T>throwAs(failure);
    }

    @SuppressWarnings("unchecked")
    private static <E extends Throwable, T> T throwAs(Throwable failure) throws E {
        throw (E) failure;
    }
}
