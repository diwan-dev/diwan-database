// --- about start ---
// desc: Translates the SQL failure of a lock wait or transaction settings step like any other
//   failure of its JdbcSession.
// outline: beforeBegin, afterBegin, restore
// --- about end ---
package org.aristonis.diwan.database.jdbc;

import java.util.function.Consumer;
import org.aristonis.diwan.database.driver.LockWaitGuard;
import org.aristonis.diwan.database.jdbc.spi.JdbcLockWait;

/** The guard of a dialect, with its SQL failures reported as failures of the session. */
final class JdbcTranslatingGuard implements LockWaitGuard {

    private final JdbcSession session;
    private final LockWaitGuard delegate;
    /** Called with this guard after a restore succeeded, or {@code null}. */
    private final Consumer<LockWaitGuard> onRestored;

    JdbcTranslatingGuard(JdbcSession session, LockWaitGuard delegate) {
        this(session, delegate, null);
    }

    JdbcTranslatingGuard(JdbcSession session, LockWaitGuard delegate,
            Consumer<LockWaitGuard> onRestored) {
        this.session = session;
        this.delegate = delegate;
        this.onRestored = onRestored;
    }

    @Override
    public void beforeBegin() {
        try {
            delegate.beforeBegin();
        } catch (JdbcLockWait.Failure e) {
            throw session.translate(e.sqlException());
        }
    }

    @Override
    public void afterBegin() {
        try {
            delegate.afterBegin();
        } catch (JdbcLockWait.Failure e) {
            throw session.translate(e.sqlException());
        }
    }

    @Override
    public void restore() {
        try {
            delegate.restore();
        } catch (JdbcLockWait.Failure e) {
            throw session.translate(e.sqlException());
        }
        if (onRestored != null) {
            onRestored.accept(this);
        }
    }
}
