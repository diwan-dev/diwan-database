// --- about start ---
// desc: Tests that a loaded or saved model keeps reading its dates in its connection's time zone.
// outline: ModelRememberedZoneTest
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.aristonis.diwan.database.eloquent.FakeDb.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.aristonis.diwan.database.manager.DatabaseConfig;
import org.aristonis.diwan.database.manager.DatabaseManager;
import org.aristonis.diwan.database.sqlite.jdbc.SQLiteConnector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The zone a model was read or written with stays with it after its connection is gone. */
class ModelRememberedZoneTest {

    private static final ZoneId DUBAI = ZoneId.of("Asia/Dubai");
    private static final ZoneId TOKYO = ZoneId.of("Asia/Tokyo");
    private static final Instant NOW = Instant.parse("2026-12-09T10:30:00Z");
    private static final String ISO_NOW = "2026-12-09T10:30:00.000000Z";
    private static final ModelClock CLOCK = ModelClock.fixed(NOW);

    /** A model with the default timestamps. */
    static class Visit extends Model {
        static final ModelQuery<Visit> QUERY = ModelQuery.of(Visit.class, Visit::new);

        @Override
        protected String table() {
            return "visits";
        }

        @Override
        protected List<String> guarded() {
            return Collections.emptyList();
        }
    }

    /** The same table, pinned to Tokyo whatever the connection says. */
    static final class TokyoVisit extends Visit {
        static final ModelQuery<TokyoVisit> QUERY = ModelQuery.of(TokyoVisit.class, TokyoVisit::new);

        @Override
        protected ZoneId timeZone() {
            return TOKYO;
        }
    }

    private DatabaseManager manager;
    private ConnectionResolver.Installation installed;

    @BeforeEach
    void open() {
        ConnectionResolver.resetDefault();
        DatabaseConfig config = TestConfigs.connections("dubai", Map.of(
                "dubai", TestConfigs.map("driver", "sqlite", "database", ":memory:", "timezone", "Asia/Dubai"),
                "tokyo", TestConfigs.map("driver", "sqlite", "database", ":memory:", "timezone", "Asia/Tokyo")));
        manager = DatabaseManager.builder().config(config).connector(new SQLiteConnector()).build();
        for (String name : List.of("dubai", "tokyo")) {
            manager.connection(name).statement("create table visits (id integer primary key autoincrement,"
                    + " name text, created_at text, updated_at text)");
        }
        installed = ConnectionResolver.setDefault(ConnectionResolver.of(manager));
    }

    @AfterEach
    void close() {
        installed.close();
        ConnectionResolver.resetDefault();
        manager.close();
    }

    private Visit saved() {
        return Visit.QUERY.withClock(CLOCK).create(row("name", "a"));
    }

    private Visit loaded() {
        return Visit.QUERY.findOrFail(saved().getKey());
    }

    private static void assertReadsNow(Model model) {
        assertEquals(NOW, model.getInstant("created_at"));
        assertEquals(ISO_NOW, model.toMap().get("created_at"));
        assertTrue(model.toJson().contains("\"created_at\":\"" + ISO_NOW + "\""), model.toJson());
    }

    @Test
    void aLoadedModelReadsItsDatesAfterTheManagerCloses() {
        Visit found = loaded();

        manager.close();

        assertReadsNow(found);
    }

    @Test
    void aSavedModelReadsItsDatesAfterTheManagerCloses() {
        Visit created = saved();

        manager.close();

        assertReadsNow(created);
    }

    @Test
    void aLoadedModelKeepsItsZoneAfterTheDefaultResolverIsReset() {
        Visit found = loaded();

        ConnectionResolver.resetDefault();

        assertEquals(DUBAI, found.getTimeZone());
        assertReadsNow(found);
    }

    @Test
    void anUpdatedModelKeepsItsZoneAfterTheDefaultResolverIsReset() {
        Visit found = loaded();
        found.setAttribute("name", "b");
        found.save();

        ConnectionResolver.resetDefault();

        assertEquals(DUBAI, found.getTimeZone());
    }

    @Test
    void copiesOfALoadedModelKeepItsZone() {
        Visit found = loaded();
        Visit replica = found.replicate();
        replica.setRawAttributes(found.getAttributes());
        Model bare = found.withoutRelations();
        Visit fresh = found.<Visit>fresh().orElseThrow();

        manager.close();

        assertReadsNow(replica);
        assertReadsNow(bare);
        assertReadsNow(fresh);
    }

    @Test
    void aRefreshedModelReadsInTheZoneOfTheConnectionItWasReadFromAgain() {
        Visit found = loaded();
        manager.connection("tokyo").statement("insert into visits (id, name) values (?, 'b')", found.getKey());

        found.setConnection(manager.query("tokyo"));
        found.refresh();
        manager.close();

        assertEquals(TOKYO, found.getTimeZone());
    }

    @Test
    void aModelBoundToAnotherConnectionTakesItsZone() {
        Visit found = loaded();

        found.setConnection(manager.query("tokyo"));

        assertEquals(TOKYO, found.getTimeZone());
    }

    @Test
    void anOverriddenZoneStaysInCharge() {
        TokyoVisit created = TokyoVisit.QUERY.withClock(CLOCK).create(row("name", "a"));
        TokyoVisit found = TokyoVisit.QUERY.findOrFail(created.getKey());

        manager.close();

        assertEquals(TOKYO, found.getTimeZone());
        assertReadsNow(found);
    }

    @Test
    void aRolledBackInsertForgetsTheZone() {
        Visit model = new Visit();
        model.setAttribute("name", "a");

        assertThrows(IllegalStateException.class, () -> manager.connection("dubai").transaction(c -> {
            model.save();
            throw new IllegalStateException("roll back");
        }));
        ConnectionResolver.resetDefault();

        assertEquals(ZoneOffset.UTC, model.getTimeZone());
    }

    @Test
    void aLoadedModelKeepsItsZoneThroughARollback() {
        Visit found = loaded();

        assertThrows(IllegalStateException.class, () -> manager.connection("dubai").transaction(c -> {
            found.setAttribute("name", "b");
            found.save();
            throw new IllegalStateException("roll back");
        }));
        manager.close();

        assertReadsNow(found);
    }
}
