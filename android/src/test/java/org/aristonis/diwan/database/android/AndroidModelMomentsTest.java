// --- about start ---
// desc: Tests model date columns against Instant bindings in where and bulk update, in UTC and in
//   a connection zone.
// outline: AndroidModelMomentsTest
// --- about end ---
package org.aristonis.diwan.database.android;

import static org.junit.Assert.assertEquals;

import android.database.sqlite.SQLiteDatabase;
import java.time.Instant;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.aristonis.diwan.database.Connection;
import org.aristonis.diwan.database.Rows;
import org.aristonis.diwan.database.eloquent.Model;
import org.aristonis.diwan.database.eloquent.ModelQuery;
import org.aristonis.diwan.database.query.QueryFactory;
import org.aristonis.diwan.database.sqlite.SQLiteQuery;
import org.aristonis.diwan.database.sqlite.SQLiteSchema;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** Instant bindings against model date columns, under Robolectric: compared and stored in the model's zone. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class AndroidModelMomentsTest {

    /** A text-timestamp model on a table built with timestamps(). */
    public static final class Account extends Model {
        static final ModelQuery<Account> QUERY = ModelQuery.of(Account.class, Account::new);

        @Override
        protected List<String> fillable() {
            return List.of("name", "email", "votes");
        }
    }

    private SQLiteDatabase database;
    private QueryFactory db;
    private ModelQuery<Account> accounts;

    @Before
    public void open() {
        database = SQLiteDatabase.create(null);
        Connection connection = Connection.builder().name("android").driver(AndroidSqliteDriver.of(database)).build();
        db = SQLiteQuery.of(connection);
        SQLiteSchema.of(connection).create("accounts", t -> {
            t.id();
            t.string("name");
            t.string("email").unique();
            t.integer("votes").nullable();
            t.timestamps();
        });
        accounts = Account.QUERY.on(db);
    }

    @After
    public void closeDatabase() {
        database.close();
    }

    private static Map<String, Object> row(Object... pairs) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            row.put((String) pairs[i], pairs[i + 1]);
        }
        return row;
    }

    private static Map<String, Object> accountWithCreatedAt(String wall) {
        return row("name", "Ann", "email", "a@x", "created_at", wall, "updated_at", wall);
    }

    @Test
    public void utcWallTextMatchesInstantBoundsInUtc() {
        db.table("accounts").insert(accountWithCreatedAt("2026-12-09 10:30:00"));

        long afterTwelve = accounts.where("created_at", ">=", Instant.parse("2026-12-09T12:00:00Z")).count();
        long afterTen = accounts.where("created_at", ">=", Instant.parse("2026-12-09T10:00:00Z")).count();
        long beforeTwelve = accounts.where("created_at", "<", Instant.parse("2026-12-09T12:00:00Z")).count();

        assertEquals(0L, afterTwelve);
        assertEquals(1L, afterTen);
        assertEquals(1L, beforeTwelve);
    }

    @Test
    public void connectionZoneWallTextMatchesInstantBoundsInThatZone() {
        Connection dubai = Connection.builder().name("android").driver(AndroidSqliteDriver.of(database))
                .timeZone(ZoneId.of("Asia/Dubai")).build();
        ModelQuery<Account> zoned = Account.QUERY.on(SQLiteQuery.of(dubai));
        db.table("accounts").insert(accountWithCreatedAt("2026-12-09 14:30:00"));

        long afterTwelve = zoned.where("created_at", ">=", Instant.parse("2026-12-09T12:00:00Z")).count();
        long afterTen = zoned.where("created_at", ">=", Instant.parse("2026-12-09T10:00:00Z")).count();

        assertEquals(0L, afterTwelve);
        assertEquals(1L, afterTen);
    }

    @Test
    public void bulkUpdateStoresInstantAsUtcWallText() {
        accounts.create(row("name", "Ann", "email", "a@x"));

        accounts.query().where("id", 1).update(Map.of("created_at", Instant.parse("2027-01-01T00:00:00Z")));

        Rows stored = db.connection().select("select created_at, typeof(created_at) as kind from accounts where id = ?", 1);
        assertEquals("2027-01-01 00:00:00", stored.get(0).get("created_at"));
        assertEquals("text", stored.get(0).get("kind"));
    }
}
