// --- about start ---
// desc: Tests that the redacted event of a real SQLite unique violation gives no value away.
// --- about end ---
package org.aristonis.diwan.database.sqlite.jdbc;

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
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.event.ConnectionListener;
import org.aristonis.diwan.database.event.QueryFailed;
import org.aristonis.diwan.database.exception.QueryException;
import org.aristonis.diwan.database.exception.UniqueConstraintViolationException;
import org.aristonis.diwan.database.jdbc.DriverManagerDataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A real unique violation on a connection that shows bound values in its errors. */
class SqliteRedactedEventTest {

    private static final String SECRET = "x@y.test";
    private static final String INSERT = "insert into users (email) values (?)";

    @TempDir
    Path folder;

    @Test
    void theRedactedEventOfAUniqueViolationGivesNoValueAway() throws IOException {
        DataSource source = new DriverManagerDataSource("jdbc:sqlite:" + folder.resolve("app.db"), null, null);
        Connection db = Connection.builder().name("main").dataSource(source).showBindingsInErrors(true).build();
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
        assertTrue(original.getMessage().contains(SECRET));

        QueryException redacted = failed.get(0).redacted().exception();

        assertSame(UniqueConstraintViolationException.class, redacted.getClass());
        assertFalse(redacted.getBindings().contains(SECRET));
        assertFalse(printed(redacted).contains(SECRET));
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
