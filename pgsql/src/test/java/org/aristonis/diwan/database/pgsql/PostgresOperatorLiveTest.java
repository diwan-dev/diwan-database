// --- about start ---
// desc: Tests bitwise operators on integer and bigint columns and a refused null operator
//   against a real PostgreSQL.
// --- about end ---
package org.aristonis.diwan.database.pgsql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.pgsql.fixtures.PostgresServer;
import org.aristonis.diwan.database.query.QueryFactory;
import org.junit.jupiter.api.Test;

class PostgresOperatorLiveTest {

    private static QueryFactory seeded() {
        Connection connection = PostgresServer.newDatabase();
        PostgresSchema.of(connection).create("flagged", t -> {
            t.id();
            t.string("name");
            t.integer("flags");
            t.bigInteger("big_flags");
        });
        QueryFactory db = PostgresQuery.of(connection);
        db.table("flagged").insert(List.of(
                Map.of("name", "a", "flags", 1, "big_flags", 1L),
                Map.of("name", "b", "flags", 4, "big_flags", 4L),
                Map.of("name", "c", "flags", 5, "big_flags", 5L),
                Map.of("name", "d", "flags", 2, "big_flags", 2L)));
        return db;
    }

    @Test
    void bitwiseAndOnAnIntegerColumnReturnsTheRowsWhoseBitIsSet() {
        QueryFactory db = seeded();

        List<Object> names = db.table("flagged").where("flags", "&", 4).orderBy("id").pluck("name");

        assertEquals(List.of("b", "c"), names);
    }

    @Test
    void bitwiseAndOnABigintColumnReturnsTheRowsWhoseBitIsSet() {
        QueryFactory db = seeded();

        List<Object> names = db.table("flagged").where("big_flags", "&", 4).orderBy("id").pluck("name");

        assertEquals(List.of("b", "c"), names);
    }

    @Test
    void bitwiseAndInHavingReturnsTheGroupsWhoseBitIsSet() {
        QueryFactory db = seeded();

        List<Object> flags = db.table("flagged").select("flags").groupBy("flags").having("flags", "&", 4)
                .orderBy("flags").pluck("flags");

        assertEquals(List.of(4, 5), flags.stream().map(value -> ((Number) value).intValue()).toList());
    }

    @Test
    void ilikeWithANullValueIsRefusedBeforeAnySqlIsRun() {
        QueryFactory db = seeded();

        DiwanDatabaseException error = assertThrows(DiwanDatabaseException.class,
                () -> db.table("flagged").where("name", "ilike", null));

        assertEquals(DiwanDatabaseErrorCode.INVALID_WHERE_OPERATOR, error.errorCode());
    }
}
