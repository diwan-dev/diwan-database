// --- about start ---
// desc: Tests that where clauses on a model date column turn moments into the stored wall text of
//   the model zone, on SQLite with no zone and with a Dubai zone.
// outline: ModelWhereMomentsTest, Event, SoftEvent, Node, Author, Note, DayFirstEvent
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.aristonis.diwan.database.eloquent.ErrorAsserts.assertCode;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.ConnectionBuilder;
import org.aristonis.diwan.database.eloquent.casts.Cast;
import org.aristonis.diwan.database.eloquent.casts.Casts;
import org.aristonis.diwan.database.eloquent.relations.HasMany;
import org.aristonis.diwan.database.eloquent.relations.RelationMap;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.sqlite.SQLiteQuery;
import org.aristonis.diwan.database.sqlite.SQLiteSchema;
import org.junit.jupiter.api.Test;

/** A moment bound against a model date column compares as the same moment in the zone of the model. */
class ModelWhereMomentsTest {

    private static final ZoneId DUBAI = ZoneId.of("Asia/Dubai");
    private static final Instant T1000 = Instant.parse("2026-12-09T10:00:00Z");
    private static final Instant T1030 = Instant.parse("2026-12-09T10:30:00Z");
    private static final Instant T1100 = Instant.parse("2026-12-09T11:00:00Z");
    private static final Instant T1000_700 = Instant.parse("2026-12-09T10:00:00.700Z");
    private static final Instant T1030_700 = Instant.parse("2026-12-09T10:30:00.700Z");
    private static final String DUBAI_1400 = "2026-12-09 14:00:00";
    private static final String DUBAI_1430 = "2026-12-09 14:30:00";
    private static final String DUBAI_1500 = "2026-12-09 15:00:00";
    private static final String UTC_1000 = "2026-12-09 10:00:00";
    private static final String UTC_1030 = "2026-12-09 10:30:00";
    private static final String UTC_1100 = "2026-12-09 11:00:00";
    private static final String NEXT_DAY_WALL = "2026-12-10 03:30:00";
    private static final Instant NEXT_DAY_MOMENT = Instant.parse("2026-12-09T23:30:00Z");
    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");
    private static final String BERLIN_1100 = "2026-12-09 11:00:00";
    private static final String BERLIN_1130 = "2026-12-09 11:30:00";

    /** A model with a datetime cast next to the default timestamps. */
    static class Event extends Model {
        static final ModelQuery<Event> QUERY = ModelQuery.of(Event.class, Event::new);

        @Override
        protected String table() {
            return "events";
        }

        @Override
        protected Map<String, Cast<?>> casts() {
            Map<String, Cast<?>> casts = new LinkedHashMap<>();
            casts.put("seen_at", Casts.datetime());
            casts.put("deleted_at", Casts.datetime());
            return casts;
        }
    }

    /** The same table as a model that soft deletes. */
    static final class SoftEvent extends Event {
        static final ModelQuery<SoftEvent> QUERY = ModelQuery.of(SoftEvent.class, SoftEvent::new);

        @Override
        protected boolean softDeletes() {
            return true;
        }
    }

    /** A self-related model: each node has children in the same table. */
    static final class Node extends Model {
        static final ModelQuery<Node> QUERY = ModelQuery.of(Node.class, Node::new);

        @Override
        protected String table() {
            return "nodes";
        }

        @Override
        protected RelationMap<?> relations() {
            return RelationMap.of(Node.class).add("children", Node::children);
        }

        /** The nodes whose parent is this node. */
        public HasMany<Node> children() {
            return hasMany(Node.class, "parent_id");
        }
    }

    /** A parent on the connection zone whose related notes are pinned to Berlin. */
    static final class Author extends Model {
        static final ModelQuery<Author> QUERY = ModelQuery.of(Author.class, Author::new);

        @Override
        protected String table() {
            return "authors";
        }

        @Override
        protected RelationMap<?> relations() {
            return RelationMap.of(Author.class).add("notes", Author::notes);
        }

        /** The notes of this author. */
        public HasMany<Note> notes() {
            return hasMany(Note.class, "author_id");
        }
    }

    /** A related model whose stored wall text is Berlin time, apart from the connection zone. */
    static final class Note extends Model {
        static final ModelQuery<Note> QUERY = ModelQuery.of(Note.class, Note::new);

        @Override
        protected String table() {
            return "notes";
        }

        @Override
        protected ZoneId timeZone() {
            return BERLIN;
        }
    }

    /** The events table with a date format that does not sort like time. */
    static final class DayFirstEvent extends Event {
        static final ModelQuery<DayFirstEvent> QUERY = ModelQuery.of(DayFirstEvent.class, DayFirstEvent::new);

        @Override
        protected String dateFormat() {
            return "dd/MM/yyyy HH:mm:ss";
        }
    }

    /** Runs the body against an in-memory SQLite connection, with a zone or without one. */
    private interface Body {
        void run(Connection connection, ModelQuery<Event> events);
    }

    private static void with(ZoneId zone, Body body) {
        try (java.sql.Connection jdbc = DriverManager.getConnection("jdbc:sqlite::memory:")) {
            ConnectionBuilder builder = Connection.builder().name("sqlite")
                    .connectionProvider(new SQLiteModelTest.SingleConnection(jdbc));
            Connection connection = (zone == null ? builder : builder.timeZone(zone)).build();
            SQLiteSchema.of(connection).create("events", t -> {
                t.id();
                t.string("seen_at").nullable();
                t.string("deleted_at").nullable();
                t.timestamps();
            });
            body.run(connection, Event.QUERY.on(SQLiteQuery.of(connection)));
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void insert(Connection connection, int id, String wall) {
        connection.statement("insert into events (id, seen_at, deleted_at, created_at, updated_at)"
                + " values (?, ?, ?, ?, ?)", id, wall, wall, wall, wall);
    }

    private static void insertRows(Connection connection, String first, String second, String third) {
        insert(connection, 1, first);
        insert(connection, 2, second);
        insert(connection, 3, third);
    }

    private static void withDubaiRows(Body body) {
        with(DUBAI, (connection, events) -> {
            insertRows(connection, DUBAI_1400, DUBAI_1430, DUBAI_1500);
            body.run(connection, events);
        });
    }

    private static void createRelationTables(Connection connection) {
        SQLiteSchema.of(connection).create("nodes", t -> {
            t.id();
            t.integer("parent_id").nullable();
            t.string("created_at").nullable();
            t.string("updated_at").nullable();
        });
        SQLiteSchema.of(connection).create("authors", t -> {
            t.id();
            t.timestamps();
        });
        SQLiteSchema.of(connection).create("notes", t -> {
            t.id();
            t.integer("author_id");
            t.string("created_at").nullable();
            t.string("updated_at").nullable();
        });
    }

    private static void insertNode(Connection connection, int id, Integer parentId, String wall) {
        connection.statement("insert into nodes (id, parent_id, created_at, updated_at) values (?, ?, ?, ?)",
                id, parentId, wall, wall);
    }

    private static void insertAuthorWithNote(Connection connection, int id, String noteWall) {
        connection.statement("insert into authors (id) values (?)", id);
        connection.statement("insert into notes (id, author_id, created_at, updated_at) values (?, ?, ?, ?)",
                id, id, noteWall, noteWall);
    }

    private static String storedNoteTime(Connection connection, int id) {
        return String.valueOf(SQLiteQuery.of(connection).table("notes").where("id", id).value("created_at")
                .orElseThrow());
    }

    private static List<Integer> ids(EloquentBuilder<? extends Model> builder) {
        List<Integer> ids = new ArrayList<>();
        for (Model model : builder.orderBy("id").get()) {
            ids.add(((Number) model.getKey()).intValue());
        }
        return ids;
    }

    private static List<Integer> ids(Integer... values) {
        return Arrays.asList(values);
    }

    private static void assertOperators(Supplier<EloquentBuilder<? extends Model>> fresh, String column) {
        assertEquals(ids(2, 3), ids(fresh.get().where(column, ">=", T1030)), column + " >=");
        assertEquals(ids(3), ids(fresh.get().where(column, ">", T1030)), column + " >");
        assertEquals(ids(1), ids(fresh.get().where(column, "<", T1030)), column + " <");
        assertEquals(ids(1, 2), ids(fresh.get().where(column, "<=", T1030)), column + " <=");
        assertEquals(ids(2), ids(fresh.get().where(column, "=", T1030)), column + " =");
        assertEquals(ids(1, 3), ids(fresh.get().where(column, "<>", T1030)), column + " <>");
    }

    @Test
    void comparisonOnAUtcModelWithNoZoneSelectsTheRightRows() {
        with(null, (connection, events) -> {
            insertRows(connection, UTC_1000, UTC_1030, UTC_1100);

            assertEquals(ids(2, 3), ids(events.query().where("created_at", ">=", T1030)));
            assertEquals(ids(1), ids(events.query().where("created_at", "<", T1030)));
        });
    }

    @Test
    void comparisonOnTimestampColumnsInTheDubaiZoneSelectsTheRightRows() {
        withDubaiRows((connection, events) -> {
            assertOperators(events::query, "created_at");
            assertOperators(events::query, "updated_at");
        });
    }

    @Test
    void comparisonOnADatetimeCastColumnInTheDubaiZoneSelectsTheRightRows() {
        withDubaiRows((connection, events) -> assertOperators(events::query, "seen_at"));
    }

    @Test
    void comparisonOnTheDeletedAtColumnOfASoftDeleteModelSelectsTheRightRows() {
        withDubaiRows((connection, events) -> {
            ModelQuery<SoftEvent> soft = SoftEvent.QUERY.on(SQLiteQuery.of(connection));

            assertOperators(() -> soft.query().withTrashed(), "deleted_at");
        });
    }

    @Test
    void aTableQualifiedColumnIsConvertedLikeTheBareColumn() {
        withDubaiRows((connection, events) ->
                assertEquals(ids(2, 3), ids(events.query().where("events.created_at", ">=", T1030))));
    }

    @Test
    void aMapOfValuesIsConvertedPerColumn() {
        withDubaiRows((connection, events) -> {
            Map<String, Object> values = new LinkedHashMap<>();
            values.put("created_at", T1030);
            values.put("updated_at", T1030);

            assertEquals(ids(2), ids(events.query().where(values)));
            assertEquals(T1030, values.get("created_at"));
        });
    }

    @Test
    void orWhereAndWhereNotConvertTheMoment() {
        withDubaiRows((connection, events) -> {
            assertEquals(ids(1, 2), ids(events.query().where("id", 1).orWhere("created_at", T1030)));
            assertEquals(ids(1, 3), ids(events.query().whereNot("created_at", T1030)));
            assertEquals(ids(1, 3), ids(events.query().where("id", 1).orWhereNot("created_at", T1030)));
        });
    }

    @Test
    void aBoundFinerThanTheColumnStoresRoundsInTheDirectionThatKeepsTheRightRows() {
        withDubaiRows((connection, events) -> {
            assertEquals(ids(2, 3), ids(events.query().where("created_at", ">=", T1000_700)));
            assertEquals(ids(2, 3), ids(events.query().where("created_at", ">", T1000_700)));
            assertEquals(ids(1), ids(events.query().where("created_at", "<", T1000_700)));
            assertEquals(ids(1), ids(events.query().where("created_at", "<=", T1000_700)));
        });
    }

    @Test
    void anExactMatchOnAMomentFinerThanTheColumnStoresIsRefused() {
        withDubaiRows((connection, events) -> {
            assertCode(DiwanDatabaseErrorCode.DATE_VALUE_NOT_STORABLE,
                    () -> events.query().where("created_at", "=", T1000_700));
            assertCode(DiwanDatabaseErrorCode.DATE_VALUE_NOT_STORABLE,
                    () -> events.query().where("created_at", T1000_700));
            assertCode(DiwanDatabaseErrorCode.DATE_VALUE_NOT_STORABLE,
                    () -> events.query().whereIn("created_at", List.of(T1000_700)));
        });
    }

    @Test
    void whereInAndWhereNotInConvertEveryMomentAndLeaveTheCallerListAlone() {
        withDubaiRows((connection, events) -> {
            List<Instant> wanted = new ArrayList<>(List.of(T1000, T1100));

            assertEquals(ids(1, 3), ids(events.query().whereIn("created_at", wanted)));
            assertEquals(ids(2), ids(events.query().whereNotIn("created_at", wanted)));
            assertEquals(List.of(T1000, T1100), wanted);
        });
    }

    @Test
    void orWhereInAndOrWhereNotInConvertEveryMoment() {
        withDubaiRows((connection, events) -> {
            assertEquals(ids(2, 3), ids(events.query().where("id", 2).orWhereIn("created_at", List.of(T1100))));
            assertEquals(ids(1, 2),
                    ids(events.query().where("id", 2).orWhereNotIn("created_at", List.of(T1100))));
        });
    }

    @Test
    void anEmptyListSelectsNothingAndAListWithNullKeepsItsMoments() {
        withDubaiRows((connection, events) -> {
            assertEquals(ids(), ids(events.query().whereIn("created_at", Collections.emptyList())));
            assertEquals(ids(1), ids(events.query().whereIn("created_at", Arrays.asList(T1000, null))));
        });
    }

    @Test
    void whereBetweenWithExactBoundsKeepsBothEnds() {
        withDubaiRows((connection, events) ->
                assertEquals(ids(1, 2), ids(events.query().whereBetween("created_at", List.of(T1000, T1030)))));
    }

    @Test
    void whereBetweenWithALowBoundFinerThanTheColumnStoresLeavesOutTheRowBelowIt() {
        withDubaiRows((connection, events) -> {
            assertEquals(ids(2), ids(events.query().whereBetween("created_at", List.of(T1000_700, T1030))));
            assertEquals(ids(1, 2), ids(events.query().whereBetween("created_at", List.of(T1000, T1030_700))));
        });
    }

    @Test
    void whereNotBetweenAndOrWhereBetweenFollowTheSameBounds() {
        withDubaiRows((connection, events) -> {
            assertEquals(ids(3), ids(events.query().whereNotBetween("created_at", List.of(T1000, T1030))));
            assertEquals(ids(1, 3), ids(events.query().whereNotBetween("created_at", List.of(T1000_700, T1030))));
            assertEquals(ids(1, 2, 3),
                    ids(events.query().where("id", 3).orWhereBetween("created_at", List.of(T1000, T1030))));
            assertEquals(ids(2, 3),
                    ids(events.query().where("id", 3).orWhereBetween("created_at", List.of(T1000_700, T1030))));
        });
    }

    @Test
    void whereDateOfAMomentUsesTheDayInTheModelZone() {
        with(DUBAI, (connection, events) -> {
            insert(connection, 1, DUBAI_1400);
            insert(connection, 2, NEXT_DAY_WALL);

            assertEquals(ids(2), ids(events.query().whereDate("created_at", NEXT_DAY_MOMENT)));
            assertEquals(ids(1), ids(events.query().whereDate("created_at", "<", NEXT_DAY_MOMENT)));
        });
    }

    @Test
    void whereTimeDayMonthAndYearOfAMomentUseTheWallClockInTheModelZone() {
        with(DUBAI, (connection, events) -> {
            insert(connection, 1, DUBAI_1400);
            insert(connection, 2, NEXT_DAY_WALL);

            assertEquals(ids(2), ids(events.query().whereTime("created_at", NEXT_DAY_MOMENT)));
            assertEquals(ids(2), ids(events.query().whereTime("created_at", "=", NEXT_DAY_MOMENT)));
            assertEquals(ids(2), ids(events.query().whereDay("created_at", NEXT_DAY_MOMENT)));
            assertEquals(ids(1, 2), ids(events.query().whereMonth("created_at", NEXT_DAY_MOMENT)));
            assertEquals(ids(1, 2), ids(events.query().whereYear("created_at", NEXT_DAY_MOMENT)));
        });
    }

    @Test
    void whereRowValuesConvertsAMomentAgainstItsColumn() {
        withDubaiRows((connection, events) -> {
            List<Object> values = new ArrayList<>(List.of(T1030, 2));

            assertEquals(ids(2), ids(events.query().whereRowValues(List.of("created_at", "id"), "=", values)));
            assertEquals(ids(1, 2), ids(events.query().where("id", 1)
                    .orWhereRowValues(List.of("created_at", "id"), "=", values)));
            assertEquals(T1030, values.get(0));
        });
    }

    @Test
    void firstWhereConvertsTheMoment() {
        withDubaiRows((connection, events) -> {
            assertEquals(2, ((Number) events.query().firstWhere("created_at", T1030).orElseThrow().getKey()).intValue());
            assertEquals(3, ((Number) events.query().firstWhere("created_at", ">", T1030).orElseThrow().getKey())
                    .intValue());
        });
    }

    @Test
    void aNestedClosureKeepsTheRawMomentBecauseItWritesToTheBaseBuilder() {
        withDubaiRows((connection, events) -> {
            Consumer<org.aristonis.diwan.database.query.Builder> nested = q -> q.where("created_at", ">=", T1030);

            List<Object> nestedBindings = events.query().where(nested).toBase().getBindings();
            List<Object> converted = events.query().where("created_at", ">=", T1030).toBase().getBindings();

            assertEquals(List.of(DUBAI_1430), converted);
            assertFalse(nestedBindings.contains(DUBAI_1430));
        });
    }

    @Test
    void theBaseBuilderBindsTheRawMoment() {
        withDubaiRows((connection, events) -> {
            List<Object> raw = events.query().toBase().where("created_at", ">=", T1030).getBindings();

            assertFalse(raw.contains(DUBAI_1430));
            assertEquals(1, raw.size());
        });
    }

    @Test
    void selfRelationAliasConvertsAndAJoinedTableColumnStaysRaw() {
        with(DUBAI, (connection, events) -> {
            createRelationTables(connection);
            insertNode(connection, 1, null, DUBAI_1400);
            insertNode(connection, 2, 1, DUBAI_1400);
            insertNode(connection, 3, null, DUBAI_1400);
            insertNode(connection, 4, 3, DUBAI_1500);

            // The related node of a self relation reads its aliased table name.
            EloquentBuilder<Node> aliased = Node.QUERY.on(SQLiteQuery.of(connection)).query()
                    .whereHas("children", q -> q.where(q.getModel().qualifyColumn("created_at"), ">=", T1030));
            List<Object> own = events.query().where("events.created_at", ">=", T1030).toBase().getBindings();
            List<Object> joined = events.query().where("other.created_at", ">=", T1030).toBase().getBindings();
            List<Object> schemaQualified = events.query().where("main.events.created_at", ">=", T1030)
                    .toBase().getBindings();

            assertEquals(ids(3), ids(aliased));
            assertEquals(List.of(DUBAI_1430), own);
            assertEquals(List.of(T1030), joined);
            assertEquals(List.of(T1030), schemaQualified);
        });
    }

    @Test
    void whereHasAndWhereRelationUseTheRelatedModelsZone() {
        with(DUBAI, (connection, events) -> {
            createRelationTables(connection);
            insertAuthorWithNote(connection, 1, BERLIN_1100);
            insertAuthorWithNote(connection, 2, BERLIN_1130);
            ModelQuery<Author> authors = Author.QUERY.on(SQLiteQuery.of(connection));

            // T1030 is 11:30 in Berlin and 14:30 in Dubai.
            EloquentBuilder<Author> byRelation = authors.query().whereRelation("notes", "created_at", ">=", T1030);
            EloquentBuilder<Author> byHas = authors.query()
                    .whereHas("notes", q -> q.where("created_at", ">=", T1030));

            assertEquals(ids(2), ids(byRelation));
            assertEquals(ids(2), ids(byHas));
        });
    }

    @Test
    void aScopeWithAMomentWhereConverts() {
        withDubaiRows((connection, events) -> {
            EloquentBuilder<Event> scoped = events.query().scope(q -> q.where("created_at", ">=", T1030));

            assertEquals(ids(2, 3), ids(scoped));
        });
    }

    @Test
    void relationUpdateStaysRaw() {
        // rawUpdate goes through toBase, so it binds the moment as given.
        with(DUBAI, (connection, events) -> {
            createRelationTables(connection);
            insertAuthorWithNote(connection, 1, BERLIN_1100);
            insertAuthorWithNote(connection, 2, BERLIN_1100);
            Author author = Author.QUERY.on(SQLiteQuery.of(connection)).findOrFail(1);

            int changed = author.notes().rawUpdate(Map.of("created_at", T1030));
            SQLiteQuery.of(connection).table("notes").where("id", 2).update(Map.of("created_at", T1030));

            assertEquals(1, changed);
            assertNotEquals(BERLIN_1130, storedNoteTime(connection, 1));
            assertEquals(storedNoteTime(connection, 2), storedNoteTime(connection, 1));
        });
    }

    @Test
    void whereBetweenDoesNotChangeTheCallerRangeAndTakesListOf() {
        withDubaiRows((connection, events) -> {
            List<Instant> range = new ArrayList<>(List.of(T1000, T1030));

            assertEquals(ids(1, 2), ids(events.query().whereBetween("created_at", List.of(T1000, T1030))));
            assertEquals(ids(1, 2), ids(events.query().whereBetween("created_at", range)));
            assertEquals(List.of(T1000, T1030), range);
            assertEquals(ids(1, 3), ids(events.query().whereIn("created_at", List.of(T1000, T1100))));
        });
    }

    @Test
    void overlapSecondHourRangeIsExcludedOnPurpose() {
        with(BERLIN, (connection, events) -> {
            insert(connection, 1, "2026-10-25 02:30:00");
            Instant secondHour = Instant.parse("2026-10-25T01:30:00Z");
            Instant firstHour = Instant.parse("2026-10-25T00:30:00Z");

            assertEquals(ids(), ids(events.query().where("created_at", ">=", secondHour)));
            assertEquals(ids(1), ids(events.query().where("created_at", ">=", firstHour)));
        });
    }

    @Test
    void mixedStringAndInstantBetweenBoundsConvertOnlyTheMoment() {
        withDubaiRows((connection, events) -> {
            List<Object> bounds = List.of(DUBAI_1400, T1030);

            assertEquals(ids(1, 2), ids(events.query().whereBetween("created_at", bounds)));
            ModelQuery<DayFirstEvent> dayFirst = DayFirstEvent.QUERY.on(SQLiteQuery.of(connection));
            assertCode(DiwanDatabaseErrorCode.DATE_VALUE_NOT_STORABLE,
                    () -> dayFirst.query().whereBetween("created_at", bounds));
        });
    }
}
