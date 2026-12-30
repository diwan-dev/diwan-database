// --- about start ---
// desc: Test helper that looks for a known value everywhere a failure can be read from.
// --- about end ---
package org.aristonis.diwan.database;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import org.aristonis.diwan.contracts.error.DiwanException;
import org.aristonis.diwan.database.event.QueryFailed;
import org.aristonis.diwan.database.exception.DriverException;
import org.aristonis.diwan.database.exception.QueryException;

/** Walks the whole graph of a failure: causes, suppressed and next exceptions, and the serial form. */
final class ReachableValues {

    private ReachableValues() {
    }

    /** Returns every throwable reachable from the start, each once. */
    static List<Throwable> throwables(Throwable start) {
        List<Throwable> found = new ArrayList<>();
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        List<Throwable> pending = new ArrayList<>();
        pending.add(start);
        while (!pending.isEmpty()) {
            Throwable current = pending.remove(0);
            if (current == null || !seen.add(current)) {
                continue;
            }
            found.add(current);
            pending.add(current.getCause());
            Collections.addAll(pending, current.getSuppressed());
            if (current instanceof SQLException) {
                pending.add(((SQLException) current).getNextException());
            }
        }
        return found;
    }

    /** Returns a description of each place the value can be read from; empty when there is none. */
    static List<String> find(Throwable start, String value) {
        List<String> places = new ArrayList<>();
        for (Throwable link : throwables(start)) {
            String type = link.getClass().getSimpleName();
            check(places, type + ".getMessage", link.getMessage(), value);
            check(places, type + ".toString", link.toString(), value);
            if (link instanceof QueryException) {
                check(places, type + ".getBindings", ((QueryException) link).getBindings(), value);
            }
            if (link instanceof DriverException) {
                check(places, type + ".databaseMessage", ((DriverException) link).databaseMessage(), value);
            }
            if (link instanceof DiwanException) {
                check(places, type + ".context", ((DiwanException) link).context().values(), value);
            }
        }
        StringWriter trace = new StringWriter();
        start.printStackTrace(new PrintWriter(trace));
        check(places, "stack trace", trace, value);
        check(places, "serial form", serialized(start), value);
        return places;
    }

    /** Looks in the event's own accessors and in everything its exception reaches. */
    static List<String> find(QueryFailed event, String value) {
        List<String> places = find(event.exception(), value);
        check(places, "event.bindings", event.bindings(), value);
        check(places, "event.toString", event, value);
        return places;
    }

    private static void check(List<String> places, String where, Object text, String value) {
        if (String.valueOf(text).contains(value)) {
            places.add(where);
        }
    }

    private static String serialized(Throwable failure) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeObject(failure);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return new String(bytes.toByteArray(), StandardCharsets.ISO_8859_1);
    }
}
