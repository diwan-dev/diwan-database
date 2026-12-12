// --- about start ---
// desc: Tests which table-change events each builder write method reports, and the table
//   name rule.
// outline: TableChangeWriteSitesTest, IdProcessor, StubGrammar, IgnoreUsingGrammar
// --- about end ---
package org.aristonis.diwan.database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.aristonis.diwan.database.event.TableChangeKind;
import org.aristonis.diwan.database.event.TablesChanged;
import org.aristonis.diwan.database.query.Builder;
import org.aristonis.diwan.database.query.Processor;
import org.aristonis.diwan.database.query.QueryFactory;
import org.aristonis.diwan.database.query.QueryGrammar;
import org.junit.jupiter.api.Test;

/** Which table-change events each builder write reports, outside a transaction. */
class TableChangeWriteSitesTest {

    private static final String INSERT_ONE = "insert into \"bookings\" (\"a\") values (?)";
    private static final String UPDATE_A = "update \"bookings\" set \"a\" = ?";
    private static final String UPDATE_N = "update \"bookings\" set \"n\" = \"n\" + 1";

    private final FakeDriver driver = new FakeDriver();
    private final List<TablesChanged> events = new ArrayList<>();

    private Connection connection(String prefix) {
        Connection connection = Connection.builder().name("main").driver(driver)
                .tablePrefix(prefix).build();
        connection.events().onTablesChanged(events::add);
        return connection;
    }

    private QueryFactory factory(String prefix, Processor processor) {
        return QueryFactory.of(connection(prefix), new StubGrammar(prefix), processor);
    }

    private QueryFactory factory() {
        return factory("", new Processor());
    }

    private static Map<String, Object> row() {
        return Map.of("a", 1);
    }

    private static List<Map<String, Object>> upsertRows() {
        // Ordered, so the compiled column list matches the stubbed SQL on every run.
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("a", 1);
        row.put("b", 2);
        return List.of(row);
    }

    private void assertOne(String table, TableChangeKind... kinds) {
        assertEquals(1, events.size());
        TablesChanged event = events.get(0);
        assertEquals(Set.of(table), event.tables());
        assertEquals(EnumSet.copyOf(List.of(kinds)), event.kinds(table));
    }

    @Test
    void insertOfOneRowReportsInserted() {
        factory().table("bookings").insert(row());

        assertOne("bookings", TableChangeKind.INSERTED);
    }

    @Test
    void insertOfSeveralRowsReportsInsertedOnce() {
        factory().table("bookings").insert(List.of(row(), row()));

        assertOne("bookings", TableChangeKind.INSERTED);
    }

    @Test
    void insertOfNoRowsReportsNothing() {
        factory().table("bookings").insert(List.of());

        assertTrue(events.isEmpty());
    }

    @Test
    void insertGetIdReportsInserted() {
        Processor processor = new IdProcessor();

        Object id = factory("", processor).table("bookings").insertGetId(row());

        assertEquals(7L, id);
        assertOne("bookings", TableChangeKind.INSERTED);
    }

    @Test
    void insertUsingReportsInsertedWhenRowsWereCopied() {
        driver.affects("insert into \"bookings\" (\"a\") select \"a\" from \"src\"", 2);

        factory().table("bookings").insertUsing(List.of("a"), q -> q.select("a").from("src"));

        assertOne("bookings", TableChangeKind.INSERTED);
    }

    @Test
    void insertUsingThatCopiesNothingReportsNothing() {
        factory().table("bookings").insertUsing(List.of("a"), q -> q.select("a").from("src"));

        assertTrue(events.isEmpty());
    }

    @Test
    void insertOrIgnoreUsingReportsInsertedWhenRowsWereCopied() {
        driver.affects("insert ignore using", 1);
        QueryFactory factory = QueryFactory.of(connection(""), new IgnoreUsingGrammar(),
                new Processor());

        factory.table("bookings").insertOrIgnoreUsing(List.of("a"), q -> q.select("a").from("src"));

        assertOne("bookings", TableChangeKind.INSERTED);
    }

    @Test
    void insertOrIgnoreReportsInsertedWhenARowWasAdded() {
        driver.affects(INSERT_ONE + " on conflict do nothing", 1);

        factory().table("bookings").insertOrIgnore(row());

        assertOne("bookings", TableChangeKind.INSERTED);
    }

    @Test
    void insertOrIgnoreThatAddsNothingReportsNothing() {
        factory().table("bookings").insertOrIgnore(row());

        assertTrue(events.isEmpty());
    }

    @Test
    void upsertReportsInsertedAndUpdatedWhenRowsWereWritten() {
        driver.affects(INSERT_ONE.replace("(\"a\")", "(\"a\", \"b\")").replace("(?)", "(?, ?)")
                + " on conflict (\"a\") do update set \"b\" = \"excluded\".\"b\"", 1);

        factory().table("bookings")
                .upsert(upsertRows(), List.of("a"), List.of("b"));

        assertOne("bookings", TableChangeKind.INSERTED, TableChangeKind.UPDATED);
    }

    @Test
    void upsertThatWritesNothingReportsNothing() {
        factory().table("bookings")
                .upsert(upsertRows(), List.of("a"), List.of("b"));

        assertTrue(events.isEmpty());
    }

    @Test
    void updateReportsUpdatedWhenARowChanged() {
        driver.affects(UPDATE_A, 1);

        factory().table("bookings").update(row());

        assertOne("bookings", TableChangeKind.UPDATED);
    }

    @Test
    void updateThatChangesNoRowReportsNothing() {
        factory().table("bookings").update(row());

        assertTrue(events.isEmpty());
    }

    @Test
    void incrementReportsUpdated() {
        driver.affects(UPDATE_N, 1);

        factory().table("bookings").increment("n");

        assertOne("bookings", TableChangeKind.UPDATED);
    }

    @Test
    void decrementReportsUpdated() {
        driver.affects("update \"bookings\" set \"n\" = \"n\" - 1", 1);

        factory().table("bookings").decrement("n");

        assertOne("bookings", TableChangeKind.UPDATED);
    }

    @Test
    void incrementEachReportsUpdated() {
        driver.affects("update \"bookings\" set \"n\" = \"n\" + 2", 1);

        factory().table("bookings").incrementEach(Map.of("n", 2));

        assertOne("bookings", TableChangeKind.UPDATED);
    }

    @Test
    void updateOrInsertThatInsertsReportsOneInsertedEvent() {
        factory().table("bookings").updateOrInsert(Map.of("a", 1), Map.of("b", 2));

        assertOne("bookings", TableChangeKind.INSERTED);
    }

    @Test
    void updateOrInsertThatUpdatesReportsOneUpdatedEvent() {
        driver.returns("select exists(select * from \"bookings\" where (\"a\" = ?)) as \"exists\"",
                List.of(FakeDriver.row("exists", 1)));
        driver.affects("update \"bookings\" set \"b\" = ? where (\"a\" = ?)", 1);

        factory().table("bookings").updateOrInsert(Map.of("a", 1), Map.of("b", 2));

        assertOne("bookings", TableChangeKind.UPDATED);
    }

    @Test
    void deleteReportsDeletedWhenARowWentAway() {
        driver.affects("delete from \"bookings\"", 3);

        factory().table("bookings").delete();

        assertOne("bookings", TableChangeKind.DELETED);
    }

    @Test
    void deleteByIdReportsDeletedWhenARowWentAway() {
        driver.affects("delete from \"bookings\" where \"bookings\".\"id\" = ?", 1);

        factory().table("bookings").delete(5);

        assertOne("bookings", TableChangeKind.DELETED);
    }

    @Test
    void deleteThatRemovesNoRowReportsNothing() {
        factory().table("bookings").delete();

        assertTrue(events.isEmpty());
    }

    @Test
    void truncateAlwaysReportsDeleted() {
        factory().table("bookings").truncate();

        assertOne("bookings", TableChangeKind.DELETED);
    }

    @Test
    void factoryTruncateOfTwoTablesReportsOneEventWithBothTablesDeleted() {
        factory().truncate(List.of("bookings", "guests"));

        assertEquals(1, events.size());
        assertEquals(List.of("bookings", "guests"), new ArrayList<>(events.get(0).tables()));
        assertEquals(EnumSet.of(TableChangeKind.DELETED), events.get(0).kinds("bookings"));
        assertEquals(EnumSet.of(TableChangeKind.DELETED), events.get(0).kinds("guests"));
    }

    @Test
    void aStatementTheDriverRefusesReportsNothing() {
        driver.failsOn(UPDATE_A, FakeDriver.failure("23000"));

        assertThrows(RuntimeException.class, () -> factory().table("bookings").update(row()));

        assertTrue(events.isEmpty());
    }

    @Test
    void anAliasIsLeftOutOfTheTableName() {
        factory().table("bookings as b").insert(row());

        assertOne("bookings", TableChangeKind.INSERTED);
    }

    @Test
    void aSchemaStaysInTheTableName() {
        factory().table("audit.bookings").insert(row());

        assertOne("audit.bookings", TableChangeKind.INSERTED);
    }

    @Test
    void theTablePrefixIsNotAddedToTheTableName() {
        factory("app_", new Processor()).table("bookings").insert(row());

        assertOne("bookings", TableChangeKind.INSERTED);
    }

    /** A processor that runs the insert and returns a fixed key. */
    private static final class IdProcessor extends Processor {
        @Override
        public Object processInsertGetId(Builder query, String sql, List<Object> values,
                String sequence) {
            query.getConnection().insert(sql, values);
            return 7L;
        }
    }

    /** The base grammar plus the on-conflict forms insertOrIgnore and upsert need. */
    private static class StubGrammar extends QueryGrammar {
        StubGrammar(String prefix) {
            super(prefix);
        }

        @Override
        public int eagerKeyChunkSize() {
            return 900;
        }

        @Override
        public int inlineKeyChunkSize() {
            return 20_000;
        }

        @Override
        protected String compileInsertOrIgnore(Builder query, List<? extends Map<String, ?>> rows) {
            return compileInsert(query, rows).get() + " on conflict do nothing";
        }

        @Override
        protected String compileUpsert(Builder query, List<? extends Map<String, ?>> rows,
                List<String> uniqueBy, List<String> excluded, Map<String, ?> values) {
            return compileInsert(query, rows).get() + " "
                    + onConflict(uniqueBy, excluded, values);
        }

        private String onConflict(List<String> uniqueBy, List<String> excluded, Map<String, ?> values) {
            String target = "on conflict (" + columnize(uniqueBy) + ")";
            List<String> assignments = new ArrayList<>(excluded.size() + values.size());
            for (String column : excluded) {
                String wrapped = wrap(column);
                assignments.add(wrapped + " = " + wrap("excluded") + "." + wrapped);
            }
            for (Map.Entry<String, ?> entry : values.entrySet()) {
                assignments.add(wrap(entry.getKey()) + " = " + parameter(entry.getValue()));
            }
            if (assignments.isEmpty()) {
                return target + " do nothing";
            }
            return target + " do update set " + String.join(", ", assignments);
        }
    }

    /** The stub grammar plus a fixed insert-or-ignore-from-subquery statement. */
    private static final class IgnoreUsingGrammar extends StubGrammar {
        IgnoreUsingGrammar() {
            super("");
        }

        @Override
        public String compileInsertOrIgnoreUsing(Builder query, List<String> columns, String sql) {
            return "insert ignore using";
        }
    }
}
