// --- about start ---
// desc: Keeps back the events of successful statements on one thread until a piece of work ends.
// outline: keep, hold, Delivery
// --- about end ---
package org.aristonis.diwan.database.event;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.internal.TransactionState;

/**
 * The events of successful statements held back on the threads of one connection family. A thread
 * holds them only inside {@link #hold}.
 */
final class HeldQueryEvents {

    /** Sends one event and returns the earlier failure with any new one attached. */
    interface Delivery {

        Throwable deliver(Connection source, QueryExecuted event, Throwable earlier);
    }

    private final ThreadLocal<List<Held>> held = new ThreadLocal<List<Held>>();

    // True when the event was kept, so it must not be sent now.
    boolean keep(Connection source, QueryExecuted event) {
        List<Held> events = held.get();
        if (events == null) {
            return false;
        }
        events.add(new Held(source, event));
        return true;
    }

    <T> T hold(Supplier<T> work, Delivery delivery) {
        if (held.get() != null) {
            return work.get();
        }
        List<Held> events = new ArrayList<>();
        held.set(events);
        T result;
        try {
            result = work.get();
        } catch (Throwable failure) {
            held.remove();
            try {
                ConnectionEvents.throwIfFailed(send(events, delivery));
            } catch (Throwable listenerFailure) {
                TransactionState.combine(failure, listenerFailure);
            }
            throw failure;
        }
        held.remove();
        ConnectionEvents.throwIfFailed(send(events, delivery));
        return result;
    }

    private static Throwable send(List<Held> events, Delivery delivery) {
        Throwable failure = null;
        for (Held entry : events) {
            failure = delivery.deliver(entry.source, entry.event, failure);
        }
        return failure;
    }

    private static final class Held {
        private final Connection source;
        private final QueryExecuted event;

        Held(Connection source, QueryExecuted event) {
            this.source = source;
            this.event = event;
        }
    }
}
