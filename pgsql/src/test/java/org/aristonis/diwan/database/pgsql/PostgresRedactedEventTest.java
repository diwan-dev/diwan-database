// --- about start ---
// desc: Tests that the redacted event of a real PostgreSQL unique violation gives no value away.
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.event.ConnectionListener;
import org.aristonis.diwan.database.event.QueryFailed;
import org.aristonis.diwan.database.exception.QueryException;
import org.aristonis.diwan.database.exception.UniqueConstraintViolationException;
import org.aristonis.diwan.database.pgsql.fixtures.PostgresServer;
import org.junit.jupiter.api.Test;

/** A real unique violation, whose server text repeats the value; skipped when PostgreSQL is not installed. */
class PostgresRedactedEventTest {

    private static final String SECRET = "x@y.test";
    private static final String INSERT = "insert into users (email) values (?)";

    @Test
    void theRedactedEventOfAUniqueViolationGivesNoValueAway() throws IOException {
        Connection db = PostgresServer.newDatabase();
        db.statement("create table users (email text unique)");
        db.insert(INSERT, SECRET);
        List<QueryFailed> failed = new ArrayList<>();
        db.events().addListener(new ConnectionListener() {
            @Override
            public void queryFailed(QueryFailed event) {
                failed.add(event);
            }
        });
        assertThrows(UniqueConstraintViolationException.class, () -> db.insert(INSERT, SECRET));
        QueryException original = failed.get(0).exception();

        QueryException redacted = failed.get(0).redacted().exception();

        assertTrue(printed(original).contains(SECRET));
        assertSame(UniqueConstraintViolationException.class, redacted.getClass());
        assertFalse(printed(redacted).contains(SECRET));
        assertFalse(redacted.getBindings().contains(SECRET));
        assertFalse(serialized(redacted).contains(SECRET));
    }

    private static String printed(Throwable failure) {
        StringWriter text = new StringWriter();
        failure.printStackTrace(new PrintWriter(text));
        return text.toString();
    }

    private static String serialized(Throwable failure) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeObject(failure);
        }
        return new String(bytes.toByteArray(), StandardCharsets.ISO_8859_1);
    }
}
