// --- about start ---
// desc: Tests that a table rebuild is refused for conflict and deferred key clauses it would drop,
//   and runs when the change removes their part or the table only looks as if it had them.
// --- about end ---
package org.aristonis.diwan.database.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.schema.Blueprint;
import org.aristonis.diwan.database.schema.Schema;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.sqlite.SQLiteDataSource;

class SQLiteUncarriedClausesTest {

    private static final String DEFERRED = "DEFERRABLE INITIALLY DEFERRED foreign key";

    @TempDir
    Path folder;

    private Connection db;
    private Schema schema;

    @BeforeEach
    void connect() {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + folder.resolve("u.db"));
        dataSource.setEnforceForeignKeys(true);
        db = Connection.builder().name("sqlite").dataSource(dataSource).build();
        schema = SQLiteSchema.of(db);
        db.statement("create table p (id integer primary key)");
    }

    private String sqlOf(String table) {
        String sql = "select sql from sqlite_master where name = ?";
        return db.scalar(sql, table).orElseThrow().toString();
    }

    private void changeBody(String table) {
        schema.table(table, t -> t.text("body").nullable().change());
    }

    static Stream<Arguments> clausesARebuildWouldDrop() {
        return Stream.of(
                arguments("a integer primary key on conflict replace, body text",
                        "ON CONFLICT REPLACE clause on a primary key"),
                arguments("a integer primary key desc on conflict ignore, body text",
                        "ON CONFLICT IGNORE clause on a primary key"),
                arguments("a integer, body text, primary key (a) on conflict rollback",
                        "ON CONFLICT ROLLBACK clause on a primary key"),
                arguments("a integer unique on conflict ignore, body text",
                        "ON CONFLICT IGNORE clause on a unique"),
                arguments("a integer, body text, constraint u unique (a) ON CONFLICT Fail",
                        "ON CONFLICT FAIL clause on a unique"),
                arguments("a integer not null on conflict replace, body text",
                        "ON CONFLICT REPLACE clause on a not null"),
                arguments("a integer constraint n not null /* why */ on /* why */ conflict ignore,"
                        + " body text", "ON CONFLICT IGNORE clause on a not null"),
                arguments("a integer references p (id) deferrable initially deferred, body text",
                        DEFERRED),
                arguments("a integer, body text, foreign key (a) references p (id)"
                        + " on delete cascade DEFERRABLE INITIALLY DEFERRED", DEFERRED));
    }

    @ParameterizedTest
    @MethodSource("clausesARebuildWouldDrop")
    void aRebuildThatWouldDropAClauseIsRefusedAndLeavesTheTableAsItWas(String columns,
            String named) {
        db.statement("create table c (" + columns + ")");
        db.insert("insert into p values (1)");
        db.insert("insert into c (a, body) values (1, 'x')");
        String before = sqlOf("c");

        DiwanDatabaseException refusal =
                assertThrows(DiwanDatabaseException.class, () -> changeBody("c"));

        assertEquals(DiwanDatabaseErrorCode.UNSUPPORTED_SCHEMA_CHANGE, refusal.errorCode());
        assertTrue(refusal.getMessage().contains(named), refusal.getMessage());
        assertEquals(before, sqlOf("c"));
        assertEquals(1, db.select("select * from c").size());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "a integer, body text",
        "a integer primary key on conflict abort, body text",
        "a integer not null on conflict abort unique on conflict abort, body text",
        "a integer null on conflict replace, body text",
        "a integer, body text, check (a > 0) on conflict replace",
        "a integer references p (id) deferrable, body text",
        "a integer references p (id) deferrable initially immediate, body text",
        "a integer references p (id) not deferrable, body text",
        "a integer references p (id) not deferrable initially deferred, body text",
        "a text default 'unique on conflict replace deferrable initially deferred', body text",
        "a text default ('not null on conflict ignore'), body text",
        "a text check (a <> 'deferrable initially deferred'), body text",
        "a integer, \"unique on conflict replace\" text, body text",
        "a integer, conflict text, deferred text, body text, unique (conflict, deferred)",
        "a integer, /* not null on conflict replace */ body text"
                + " -- deferrable initially deferred\n"
    })
    void aTableWithoutAClauseToLoseIsRebuilt(String columns) {
        db.statement("create table c (" + columns + ")");

        changeBody("c");

        assertTrue(schema.hasColumn("c", "body"));
    }

    private void create(String columns) {
        db.statement("create table c (" + columns + ")");
    }

    private DiwanDatabaseException refused(Consumer<Blueprint> change) {
        String before = sqlOf("c");
        DiwanDatabaseException refusal = assertThrows(DiwanDatabaseException.class,
                () -> schema.table("c", change));
        assertEquals(DiwanDatabaseErrorCode.UNSUPPORTED_SCHEMA_CHANGE, refusal.errorCode());
        assertEquals(before, sqlOf("c"));
        return refusal;
    }

    private void assertCarriesNoClause() {
        String sql = sqlOf("c").toLowerCase(Locale.ROOT);
        assertFalse(sql.contains("on conflict"), sql);
        assertFalse(sql.contains("deferrable"), sql);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "a integer references p (id) deferrable initially deferred, body text",
        "a integer, body text, foreign key (a) references p (id) deferrable initially deferred",
        "a integer, body text, constraint f foreign key (\"A\") references p (id)"
                + " deferrable initially deferred"
    })
    void droppingTheDeferredForeignKeyLetsTheTableBeRebuilt(String columns) {
        create(columns);

        schema.table("c", t -> t.dropForeign(List.of("a")));

        assertCarriesNoClause();
        assertTrue(schema.foreignKeys("c").isEmpty());
    }

    @Test
    void aForeignKeyAddedAgainAfterItsDropCarriesNoClause() {
        create("a integer references p (id) deferrable initially deferred, body text");

        schema.table("c", t -> {
            t.dropForeign(List.of("a"));
            t.foreign("a").references("id").on("p");
        });

        assertCarriesNoClause();
        assertEquals(1, schema.foreignKeys("c").size());
    }

    @Test
    void droppingOneOfTwoDeferredForeignKeysStillRefuses() {
        create("a integer references p (id) deferrable initially deferred,"
                + " b integer references p (id) deferrable initially deferred");

        refused(t -> t.dropForeign(List.of("a")));
        schema.table("c", t -> {
            t.dropForeign(List.of("a"));
            t.dropForeign(List.of("b"));
        });

        assertCarriesNoClause();
    }

    // SQLite gives a lone deferral to the key declared last, here the one of another column.
    @Test
    void aDeferralThatCannotBeTiedToItsKeyKeepsRefusing() {
        create("a integer references p (id), b integer deferrable initially deferred");

        refused(t -> t.dropForeign(List.of("a")));
    }

    @Test
    void droppingTheColumnWithTheClauseLetsTheTableBeRebuilt() {
        create("v integer not null on conflict replace, a integer, body text");

        schema.table("c", t -> {
            t.dropColumn("v");
            t.text("body").nullable().change();
        });

        assertCarriesNoClause();
        assertFalse(schema.hasColumn("c", "v"));
    }

    @Test
    void renamingThenDroppingTheColumnWithTheClauseLetsTheTableBeRebuilt() {
        create("v integer not null on conflict replace, body text");

        schema.table("c", t -> {
            t.text("body").nullable().change();
            t.renameColumn("v", "w");
            t.dropColumn("w");
        });

        assertCarriesNoClause();
    }

    @Test
    void changingTheColumnToNullableRemovesItsNotNullClause() {
        create("v integer not null on conflict replace, body text");

        schema.table("c", t -> t.integer("v").nullable().change());

        assertCarriesNoClause();
    }

    // change() cannot restate a conflict action, so restating not null alone would lose it.
    @Test
    void changingTheColumnAndKeepingItNotNullIsRefused() {
        create("v integer not null on conflict replace, body text");

        refused(t -> t.bigInteger("v").change());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "a integer primary key on conflict replace, body text",
        "a integer, body text, primary key (a) on conflict replace"
    })
    void droppingThePrimaryKeyLetsTheTableBeRebuilt(String columns) {
        create(columns);

        schema.table("c", Blueprint::dropPrimary);

        assertCarriesNoClause();
    }

    @Test
    void removingOnePartWhileAnotherKeepsItsClauseStillRefuses() {
        create("a integer references p (id) deferrable initially deferred,"
                + " v integer not null on conflict replace, body text");

        DiwanDatabaseException keyGone = refused(t -> t.dropForeign(List.of("a")));
        DiwanDatabaseException columnGone = refused(t -> {
            t.dropColumn("v");
            t.text("body").nullable().change();
        });

        assertTrue(keyGone.getMessage().contains("ON CONFLICT REPLACE"), keyGone.getMessage());
        assertTrue(columnGone.getMessage().contains(DEFERRED), columnGone.getMessage());
    }

    @Test
    void droppingThePrimaryKeyKeepsRefusingForAUniqueClause() {
        create("a integer primary key on conflict replace, u text unique on conflict ignore");

        DiwanDatabaseException refusal = refused(Blueprint::dropPrimary);

        assertTrue(refusal.getMessage().contains("unique"), refusal.getMessage());
    }

    @Test
    void aChangeMadeInPlaceKeepsTheClauseAndIsNotRefused() {
        db.statement("create table c (a integer unique on conflict ignore, body text)");

        schema.table("c", t -> t.renameColumn("body", "note"));

        assertTrue(sqlOf("c").contains("on conflict ignore"));
        assertTrue(schema.hasColumn("c", "note"));
    }

    @Test
    void aPretendedRebuildIsRefusedTheSameWay() {
        db.statement("create table c (a integer not null on conflict replace, body text)");

        DiwanDatabaseException refusal = assertThrows(DiwanDatabaseException.class,
                () -> schema.pretend(s -> s.table("c", t -> t.text("body").nullable().change())));

        assertEquals(DiwanDatabaseErrorCode.UNSUPPORTED_SCHEMA_CHANGE, refusal.errorCode());
    }
}
