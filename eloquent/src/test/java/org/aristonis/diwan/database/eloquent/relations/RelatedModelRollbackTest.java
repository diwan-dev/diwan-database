// --- about start ---
// desc: Tests that related models are put back when a many-to-many save rolls back.
// --- about end ---
package org.aristonis.diwan.database.eloquent.relations;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.aristonis.diwan.database.eloquent.ConnectionResolver;
import org.aristonis.diwan.database.eloquent.Model;
import org.aristonis.diwan.database.eloquent.ModelQuery;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.exception.QueryException;
import org.aristonis.diwan.database.fixtures.TestConfigs;
import org.aristonis.diwan.database.manager.DatabaseConfig;
import org.aristonis.diwan.database.manager.DatabaseManager;
import org.aristonis.diwan.database.sqlite.jdbc.SQLiteConnector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A related model goes back to its state before the call when the link transaction rolls back.
 * The link table refuses the status {@code bad}, which makes a link fail after its model's save.
 */
class RelatedModelRollbackTest {

    private static final Map<String, Object> GOOD = Map.of("status", "good");
    private static final Map<String, Object> BAD = Map.of("status", "bad");

    /** A model with open attributes and no timestamps. */
    abstract static class Row extends Model {
        @Override
        protected List<String> guarded() {
            return Collections.emptyList();
        }

        @Override
        protected boolean timestamps() {
            return false;
        }
    }

    static final class User extends Row {
        static final ModelQuery<User> QUERY = ModelQuery.of(User.class, User::new);

        @Override
        protected String table() {
            return "users";
        }

        BelongsToMany<Role> roles() {
            return belongsToMany(Role.class, "role_user", "user_id", "role_id")
                    .withPivot("status");
        }

        BelongsToMany<RemoteRole> remoteRoles() {
            return belongsToMany(RemoteRole.class, "role_user", "user_id", "role_id")
                    .withPivot("status");
        }

        BelongsToMany<MainRole> mainRoles() {
            return belongsToMany(MainRole.class, "role_user", "user_id", "role_id")
                    .withPivot("status");
        }

        MorphToMany<Role> tags() {
            return morphToMany(Role.class, "taggable", "taggables", "taggable_id", "role_id")
                    .withPivot("status");
        }
    }

    static final class Role extends Row {
        static final ModelQuery<Role> QUERY = ModelQuery.of(Role.class, Role::new);

        @Override
        protected String table() {
            return "roles";
        }
    }

    /** A role whose class names the parent's connection. */
    static final class MainRole extends Row {
        static final ModelQuery<MainRole> QUERY =
                ModelQuery.of(MainRole.class, MainRole::new);

        @Override
        protected String connectionName() {
            return "main";
        }

        @Override
        protected String table() {
            return "roles";
        }
    }

    /** A role that always lives on the second connection. */
    static final class RemoteRole extends Row {
        static final ModelQuery<RemoteRole> QUERY =
                ModelQuery.of(RemoteRole.class, RemoteRole::new);

        @Override
        protected String connectionName() {
            return "tenantB";
        }

        @Override
        protected String table() {
            return "roles";
        }
    }

    @TempDir
    Path dir;

    private DatabaseManager manager;
    private ConnectionResolver.Installation installation;
    private boolean wasMorphMapRequired;

    @BeforeEach
    void open() {
        wasMorphMapRequired = MorphMap.requiresMorphMap();
        MorphMap.requireMorphMap(false);
        DatabaseConfig config = TestConfigs.connections("main", Map.of(
                "main", file("main"),
                "tenantB", file("tenantB")));
        manager = DatabaseManager.builder().config(config)
                .connector(new SQLiteConnector()).build();
        createTables("main");
        createTables("tenantB");
        installation = ConnectionResolver.setDefault(ConnectionResolver.of(manager));
    }

    @AfterEach
    void close() {
        Role.QUERY.events().forget();
        User.QUERY.events().forget();
        installation.close();
        manager.close();
        MorphMap.requireMorphMap(wasMorphMapRequired);
    }

    @Test
    void aNewChildIsUnsavedAgainAndItsNextSaveInsertsIt() {
        User user = user();
        Role role = role("added");

        assertThrows(QueryException.class, () -> user.roles().save(role, BAD));

        assertUnsaved(role);
        assertEquals(0, count("main", "roles"));
        assertTrue(role.save());
        assertEquals(1, count("main", "roles"));
    }

    @Test
    void anExistingChildKeepsItsUnsavedChanges() {
        User user = user();
        Role role = Role.QUERY.create(Map.of("name", "before"));
        role.setAttribute("name", "after");

        assertThrows(QueryException.class, () -> user.roles().save(role, BAD));

        assertTrue(role.exists());
        assertTrue(role.isDirty("name"));
        assertEquals("after", role.getAttribute("name"));
        assertTrue(role.getChanges().isEmpty());
        assertEquals("before", Role.QUERY.findOrFail(role.getKey()).getAttribute("name"));
    }

    @Test
    void saveManyPutsEveryChildBackWhenALaterLinkFails() {
        User user = user();
        Role first = role("first");
        Role second = role("second");

        assertThrows(QueryException.class,
                () -> user.roles().saveMany(List.of(first, second), List.of(GOOD, BAD)));

        assertUnsaved(first);
        assertUnsaved(second);
        assertEquals(0, count("main", "roles"));
        assertEquals(0, count("main", "role_user"));
    }

    @Test
    void oneChildGivenTwiceGoesBackToItsFirstState() {
        User user = user();
        Role role = role("twice");

        assertThrows(QueryException.class,
                () -> user.roles().saveMany(List.of(role, role), List.of(GOOD, BAD)));

        assertUnsaved(role);
    }

    @Test
    void createManyPutsBackTheChildrenAListenerKept() {
        User user = user();
        List<Role> created = new ArrayList<>();
        Role.QUERY.events().created(created::add);

        assertThrows(QueryException.class, () -> user.roles().createMany(
                List.of(Map.of("name", "first"), Map.of("name", "second")), List.of(GOOD, BAD)));

        assertEquals(2, created.size());
        created.forEach(RelatedModelRollbackTest::assertUnsaved);
    }

    @Test
    void aChildIsPutBackInsideACallersTransactionThatGoesOn() {
        User user = user();
        Role role = role("nested");

        manager.connection("main").transaction(c -> {
            assertThrows(QueryException.class, () -> user.roles().save(role, BAD));
            assertUnsaved(role);
            return role.save();
        });

        assertTrue(role.exists());
        assertEquals(1, count("main", "roles"));
        assertEquals(0, count("main", "role_user"));
    }

    @Test
    void aChildOnAnotherConnectionStaysSaved() {
        User user = user();
        RemoteRole role = new RemoteRole();
        role.setAttribute("name", "remote");

        assertThrows(QueryException.class, () -> user.remoteRoles().save(role, BAD));

        assertTrue(role.exists());
        assertTrue(role.wasRecentlyCreated());
        assertEquals(1, count("tenantB", "roles"));
    }

    @Test
    void aFailingAfterCommitListenerLeavesTheChildSaved() {
        User user = user();
        Role role = role("committed");
        Role.QUERY.events().afterCommit().saved(saved -> {
            throw new IllegalStateException("listener failed");
        });

        assertThrows(IllegalStateException.class, () -> user.roles().save(role, GOOD));

        assertTrue(role.exists());
        assertEquals(1, count("main", "role_user"));
    }

    @Test
    void theNameTakenFromTheParentIsDroppedWithTheRollback() {
        User user = manager.usingConnection("tenantB", () -> {
            manager.query("tenantB").table("users").insert(Map.of("name", "tenant"));
            return User.QUERY.query().findOrFail(1);
        });
        Role role = role("moved");

        assertThrows(QueryException.class, () -> user.roles().save(role, BAD));
        role.save();

        assertEquals(1, count("main", "roles"));
        assertEquals(0, count("tenantB", "roles"));
    }

    @Test
    void aMorphToManyChildIsPutBack() {
        User user = user();
        Role role = role("tag");

        assertThrows(QueryException.class, () -> user.tags().save(role, BAD));

        assertUnsaved(role);
        assertEquals(0, count("main", "roles"));
    }

    @Test
    void anExistingRoleWhoseLinkFailsInAHookIsPutBack() {
        Role role = Role.QUERY.create(Map.of("name", "before"));
        role.setAttribute("name", "after");
        User.QUERY.events().created(created -> assertThrows(QueryException.class,
                () -> created.roles().save(role, BAD)));

        assertTrue(newUser().saveOrFail());

        assertTrue(role.isDirty("name"));
        assertEquals("before", Role.QUERY.findOrFail(role.getKey()).getAttribute("name"));
        assertTrue(role.save());
    }

    @Test
    void anExistingRoleOfANamedConnectionWhoseLinkFailsInAHookIsPutBack() {
        MainRole role = MainRole.QUERY.create(Map.of("name", "before"));
        role.setAttribute("name", "after");
        User.QUERY.events().created(created -> assertThrows(QueryException.class,
                () -> created.mainRoles().save(role, BAD)));

        assertTrue(newUser().saveOrFail());

        assertTrue(role.isDirty("name"));
        assertEquals("before", MainRole.QUERY.findOrFail(role.getKey()).getAttribute("name"));
        assertTrue(role.save());
    }

    @Test
    void anExistingRoleLinkedInAHookIsRefusedAfterTheParentRollsBack() {
        Role role = Role.QUERY.create(Map.of("name", "before"));
        role.setAttribute("name", "after");
        User.QUERY.events().created(created -> {
            created.roles().save(role, GOOD);
            throw new IllegalStateException("roll back");
        });

        assertThrows(IllegalStateException.class, newUser()::saveOrFail);

        role.setAttribute("name", "lost");
        DiwanDatabaseException refused = assertThrows(DiwanDatabaseException.class, role::save);
        assertEquals(DiwanDatabaseErrorCode.CALLBACK_CONNECTION_ENDED, refused.errorCode());
    }

    private static User newUser() {
        User user = new User();
        user.setAttribute("name", "main");
        return user;
    }

    private Map<String, String> file(String name) {
        String path = dir.resolve(name + ".db").toString();
        return TestConfigs.map("driver", "sqlite", "database", path);
    }

    private void createTables(String connection) {
        String id = "id integer primary key autoincrement";
        String status = "status text check (status <> 'bad')";
        for (String table : List.of(
                "users (" + id + ", name text)",
                "roles (" + id + ", name text)",
                "role_user (user_id integer, role_id integer, " + status + ")",
                "taggables (role_id integer, taggable_id integer, taggable_type text, "
                        + status + ")")) {
            manager.connection(connection).statement("create table " + table);
        }
    }

    private User user() {
        return User.QUERY.create(Map.of("name", "main"));
    }

    private static Role role(String name) {
        Role role = new Role();
        role.setAttribute("name", name);
        return role;
    }

    private static void assertUnsaved(Model model) {
        assertFalse(model.exists());
        assertFalse(model.wasRecentlyCreated());
        assertNull(model.getKey());
        assertTrue(model.isDirty("name"));
    }

    private int count(String connection, String table) {
        return manager.query(connection).table(table).get().toMaps().size();
    }
}
