// --- about start ---
// desc: Streams the rows of one Android cursor, reading one row ahead, without a transaction.
// outline: iterator, hasNext, next, close, isClosed
// --- about end ---
package org.aristonis.diwan.database.android;

import android.database.Cursor;
import java.util.Collections;
import java.util.Iterator;
import java.util.Map;
import java.util.NoSuchElementException;
import org.aristonis.diwan.database.driver.RowCursor;
import org.aristonis.diwan.database.exception.internal.ConnectionErrors;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;

/**
 * Streams the rows of one Android {@link Cursor}, reading one row ahead, without a transaction.
 *
 * <p>The cursor holds a window of rows; when the loop passes its end, Android refills the window by
 * running the query again from the new position. Rows inserted, deleted or reordered by the loop or
 * by anyone else in the meantime can therefore be skipped or read twice. For big tables, or tables
 * that change while they are read, use {@code lazyById} or {@code chunkById}, which page by key.
 *
 * <p>The cursor belongs to the thread that opened it: {@link #hasNext()}, {@link #next()} and
 * {@link #close()} from any other thread throw a {@link DiwanDatabaseException} with code
 * {@code CURSOR_WRONG_THREAD}.
 */
final class AndroidRowCursor implements RowCursor {

    private enum State { OPEN, CONSUMED, CLOSED }

    private final Cursor cursor;
    private final String[] labels;
    private final Thread owner;
    private State state = State.OPEN;
    private boolean isIterated;
    private Map<String, Object> ahead;

    AndroidRowCursor(Cursor cursor, String[] labels, Thread owner) {
        this.cursor = cursor;
        this.labels = labels.clone();
        this.owner = owner;
    }

    @Override
    public Iterator<Map<String, Object>> iterator() {
        if (isIterated) {
            throw ConnectionErrors.cursorAlreadyIterated("A cursor can be iterated only once");
        }
        isIterated = true;
        return this;
    }

    @Override
    public boolean hasNext() {
        requireOwner();
        if (state != State.OPEN) {
            return false;
        }
        if (ahead != null) {
            return true;
        }
        boolean hasRow;
        try {
            hasRow = cursor.moveToNext();
            if (hasRow) {
                ahead = Collections.unmodifiableMap(AndroidSqliteSession.readRow(cursor, labels));
            }
        } catch (RuntimeException e) {
            throw AndroidSqliteSession.translate(e);
        }
        if (!hasRow) {
            state = State.CONSUMED;
            release();
        }
        return hasRow;
    }

    @Override
    public Map<String, Object> next() {
        requireOwner();
        if (state == State.CLOSED) {
            throw ConnectionErrors.cursorClosed("The cursor is closed");
        }
        if (!hasNext()) {
            throw new NoSuchElementException("The cursor has no more rows");
        }
        Map<String, Object> row = ahead;
        ahead = null;
        return row;
    }

    @Override
    public void close() {
        requireOwner();
        if (state != State.OPEN) {
            return;
        }
        state = State.CLOSED;
        ahead = null;
        release();
    }

    @Override
    public boolean isClosed() {
        return state != State.OPEN;
    }

    // A cursor also refuses any thread but its owner.
    @Override
    public boolean isRefusal(DiwanDatabaseException failure) {
        return RowCursor.super.isRefusal(failure)
                || failure.errorCode() == AndroidErrorCode.CURSOR_WRONG_THREAD;
    }

    private void release() {
        try {
            cursor.close();
        } catch (RuntimeException e) {
            throw AndroidSqliteSession.translate(e);
        }
    }

    private void requireOwner() {
        if (owner != Thread.currentThread()) {
            throw AndroidErrors.cursorWrongThread("The cursor belongs to thread " + owner.getName()
                    + "; use it only on that thread");
        }
    }
}
