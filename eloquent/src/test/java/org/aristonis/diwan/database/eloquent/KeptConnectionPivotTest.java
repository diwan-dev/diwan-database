// --- about start ---
// desc: Roles and pivot rows written through a relation stay on the parent's connection.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.aristonis.diwan.database.eloquent.FakeDb.row;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Collections;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Roles and pivot rows of a belongsToMany relation follow the parent connection. */
class KeptConnectionPivotTest extends KeptConnectionTestBase {

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void rolesSavedAndCreatedThroughARelationStayOnTheParentConnection(Lookup lookup) {
        use(lookup);
        User user = tenantUser();

        Role created = user.roles().create(row("name", "created"), row("note", "c"));
        Role saved = filled(entry(Role.QUERY).newModel(), "name", "saved");
        user.roles().save(saved, row("note", "s"));
        user.roles().createMany(Collections.singletonList(row("name", "records")));
        user.roles().saveMany(Collections.singletonList(
                filled(entry(Role.QUERY).newModel(), "name", "many")));
        created.forceFill(row("name", "created-again")).save();
        saved.forceFill(row("name", "saved-again")).save();

        assertMainUntouched();
        assertEquals(lines("1:tenant-role", "2:tenant-spare", "3:created-again",
                "4:saved-again", "5:records", "6:many"), roles("tenantB"));
        assertEquals(lines("1:1:tenant-note", "1:3:c", "1:4:s", "1:5:null", "1:6:null"),
                links("tenantB"));
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void findingOrCreatingThroughARelationWritesToTheParentConnection(Lookup lookup) {
        use(lookup);
        User user = tenantUser();
        Team team = inTenant(() -> entry(Team.QUERY).query().findOrFail(1));

        Role first = user.roles().firstOrCreate(row("name", "first"));
        user.roles().updateOrCreate(row("name", "other"), row("name", "updated"));
        Post post = team.posts().firstOrCreate(row("title", "through"));
        first.forceFill(row("name", "first-again")).save();
        post.forceFill(row("title", "through-again")).save();

        assertMainUntouched();
        assertEquals(lines("1:tenant-role", "2:tenant-spare", "3:first-again", "4:updated"),
                roles("tenantB"));
        assertEquals(lines("1:1:tenant-post", "2:1:tenant-second", "3:null:through-again"),
                posts("tenantB"));
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void pivotWritesRunOnTheParentConnection(Lookup lookup) {
        use(lookup);
        User user = tenantUser();

        user.roles().attach(2, row("note", "attached"));
        user.roles().updateExistingPivot(1, row("note", "updated"));
        user.memberships().updateExistingPivot(2, row("note", "custom"));
        assertEquals(lines("1:1:updated", "1:2:custom"), links("tenantB"));
        user.memberships().detach(2);
        user.tags().detach();

        assertMainUntouched();
        assertEquals(lines("1:1:updated"), links("tenantB"));
        assertEquals(lines(), stored("tenantB", "select tag_id, taggable_id from taggables"));
    }

    @ParameterizedTest
    @EnumSource(Lookup.class)
    void aPivotReadAfterTheBlockIsSavedOnTheParentConnection(Lookup lookup) {
        use(lookup);
        User user = tenantUser();
        Model plain = (Model) user.roles().get().get(0).getRelation("pivot");
        plain.forceFill(row("note", "plain")).save();
        assertEquals(lines("1:1:plain"), links("tenantB"));

        Model custom = (Model) user.memberships().get().get(0).getRelation("pivot");
        custom.forceFill(row("note", "custom")).save();

        assertMainUntouched();
        assertEquals(lines("1:1:custom"), links("tenantB"));
    }

    @Test
    void aRoleCreatedByAParentWithoutAKeptNameStaysWhereItWasInserted() {
        use(Lookup.DEFAULT_RESOLVER);
        MainUser user = MainUser.QUERY.query().findOrFail(1);
        Role role = user.roles().create(row("name", "added"));

        manager.usingConnection("tenantB", () -> {
            role.forceFill(row("name", "renamed")).save();
        });

        assertEquals(lines("1:main-role", "2:main-spare", "3:renamed"), roles("main"));
        assertEquals(lines("1:tenant-role", "2:tenant-spare"), roles("tenantB"));
    }

    @Test
    void aNewRoleFromFindOrNewFollowsTheDefaultWhenSaved() {
        use(Lookup.DEFAULT_RESOLVER);
        Role role = filled(filled(new User(), "id", 9).roles().findOrNew(99), "name", "added");

        inTenant(role::save);

        assertEquals(lines("1:main-role", "2:main-spare"), roles("main"));
        assertEquals(lines("1:tenant-role", "2:tenant-spare", "3:added"), roles("tenantB"));
    }

    @Test
    void modelsSavedInTheRelationTransactionStayOnItsConnection() {
        use(Lookup.DEFAULT_RESOLVER);
        User user = filled(new User(), "id", 1);
        Role saved = filled(new Role(), "name", "saved");

        Role created = inTenant(() -> {
            user.roles().save(saved);
            return user.roles().create(row("name", "created"));
        });
        filled(saved, "name", "saved-again").save();
        filled(created, "name", "created-again").save();

        assertEquals(lines("1:main-role", "2:main-spare"), roles("main"));
        assertEquals(lines("1:tenant-role", "2:tenant-spare", "3:saved-again", "4:created-again"),
                roles("tenantB"));
    }
}
