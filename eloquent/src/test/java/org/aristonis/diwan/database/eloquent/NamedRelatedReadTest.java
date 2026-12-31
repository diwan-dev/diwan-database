// --- about start ---
// desc: Related models that name a connection are read through their parent's resolver.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.aristonis.diwan.database.eloquent.exception.EloquentErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import org.aristonis.diwan.database.manager.DatabaseManager;
import org.junit.jupiter.api.Test;

/** Reads of a related model that names a connection, from a parent of a second resolver. */
class NamedRelatedReadTest extends NamedRelatedTestBase {

    private static final List<Object> FROM_B_NAMED = Collections.singletonList("bNamed");

    @Test
    void aLazyReadUsesTheParentsResolver() {
        Author author = author();

        Named named = author.named().getResults();

        assertEquals("bNamed", named.getAttribute("label"));
        assertSame(b.resolve(NAMED), named.getQueryFactory());
        assertEquals(FROM_B_NAMED, labels(author.namedMany().get()));
    }

    @Test
    void anEagerLoadUsesTheParentsResolver() {
        Author author = Author.QUERY.using(b).query()
                .with("namedMany", "posts.tags", "labels", "roles").findOrFail(1);

        assertEquals(FROM_B_NAMED,
                labels((ModelCollection<?>) author.getRelation("namedMany")));
        assertEquals(FROM_B_NAMED, labels((ModelCollection<?>) author.getRelation("labels")));
        assertEquals(FROM_B_NAMED, labels((ModelCollection<?>) author.getRelation("roles")));
        Post post = (Post) ((ModelCollection<?>) author.getRelation("posts")).get(0);
        assertEquals(FROM_B_NAMED, labels((ModelCollection<?>) post.getRelation("tags")));
    }

    @Test
    void aSecondHopThroughAnUnnamedModelKeepsTheResolver() {
        Post post = author().posts().get().get(0);

        assertEquals("bMain", post.getAttribute("label"));
        assertEquals(FROM_B_NAMED, labels(post.tags().get()));
    }

    @Test
    void anUnnamedRelatedModelStaysOnTheParentsConnection() {
        Post post = author().posts().get().get(0);

        assertSame(b.resolve("main"), post.getQueryFactory());
    }

    @Test
    void belongsToAndMorphToUseTheChildsResolver() {
        Post post = Post.QUERY.using(b).query().findOrFail(1);
        Note note = Note.QUERY.using(b).query().findOrFail(1);
        Note eager = Note.QUERY.using(b).query().with("subject").findOrFail(1);

        assertEquals("bNamed", post.editor().getResults().getAttribute("label"));
        assertEquals("bNamed", note.subject().getResults().getAttribute("label"));
        assertEquals("bNamed", ((Model) eager.getRelation("subject")).getAttribute("label"));
    }

    @Test
    void hasManyThroughAndAManyToManyWithANamedPivotUseTheParentsResolver() {
        Author author = author();

        assertEquals(FROM_B_NAMED, labels(author.labels().get()));
        Role role = author.roles().get().get(0);
        assertEquals("bNamed", role.getAttribute("label"));
        Model pivot = (Model) role.getRelation("pivot");
        assertSame(b.resolve(NAMED), pivot.getQueryFactory());
    }

    @Test
    void anExistenceQueryReadsTheParentsDatabase() {
        // The subquery runs on the parent's connection, and only its named table holds this label.
        assertEquals(1, Author.QUERY.using(b).query()
                .whereHas("namedMany", query -> query.where("label", "bMain")).get().size());
    }

    @Test
    void aReloadedCollectionKeepsTheResolverOfATransaction() {
        manager.connection("bMain").transaction(c -> {
            ModelCollection<Author> authors = Author.QUERY.using(b).on(c).query().get();

            Author fresh = authors.fresh().get(0);

            assertEquals(FROM_B_NAMED, labels(fresh.namedMany().get()));
            return null;
        });
    }

    @Test
    void reloadedRelatedModelsStayOnTheParentsResolver() {
        ModelCollection<Named> named = author().namedMany().get();

        assertEquals(FROM_B_NAMED, labels(named.fresh()));
    }

    @Test
    void anEntryOnAConnectionKeepsItsResolver() {
        manager.connection("bMain").transaction(c -> {
            Author author = Author.QUERY.using(b).on(c).query().findOrFail(1);

            assertEquals("bMain", author.getAttribute("label"));
            assertEquals(FROM_B_NAMED, labels(author.namedMany().get()));
            return null;
        });
    }

    @Test
    void membersOfTwoResolversDoNotShareOneEagerLoad() {
        ConnectionResolver c = resolver("bMain", "aNamed");
        Author first = Author.QUERY.using(b).on(manager.connection("bMain")).query().findOrFail(1);
        Author second = Author.QUERY.using(c).on(manager.connection("bMain")).query().findOrFail(1);
        new ModelCollection<>(Arrays.asList(first, second), Author.QUERY)
                .withRelationshipAutoloading();

        assertEquals(FROM_B_NAMED, labels((ModelCollection<?>) first.getRelationValue("namedMany")));
        assertEquals(Collections.singletonList("aNamed"),
                labels((ModelCollection<?>) second.getRelationValue("namedMany")));
    }

    @Test
    @SuppressWarnings("unchecked")
    void aListMergedFromTwoResolversReloadsAndLoadsFromEachDatabase() {
        try (DatabaseManager first = sameNames("aMain", "aNamed");
                DatabaseManager second = sameNames("bMain", "bNamed")) {
            ModelCollection<Author> merged = (ModelCollection<Author>) Author.QUERY
                    .using(ConnectionResolver.of(first)).query().get()
                    .concat(Author.QUERY.using(ConnectionResolver.of(second)).query().get());
            List<Object> own = Arrays.asList("aMain", "bMain");

            assertEquals(own, labels(merged.fresh()));
            merged.load("namedMany", "posts");

            assertEquals(own, labels(merged));
            assertEquals(Collections.singletonList("aNamed"), related(merged, 0, "namedMany"));
            assertEquals(FROM_B_NAMED, related(merged, 1, "namedMany"));
            assertEquals(Collections.singletonList("aMain"), related(merged, 0, "posts"));
            assertEquals(Collections.singletonList("bMain"), related(merged, 1, "posts"));
        }
    }

    private static List<Object> related(ModelCollection<Author> authors, int index, String name) {
        return labels((ModelCollection<?>) authors.get(index).getRelation(name));
    }

    @Test
    void anEntryOnAFactoryKeepsItsResolver() {
        Author author = Author.QUERY.using(b).on(manager.query("bMain")).query().findOrFail(1);

        assertEquals(FROM_B_NAMED, labels(author.namedMany().get()));
    }

    @Test
    void aFactorySetByTheCallerKeepsTheResolver() {
        Post post = Post.QUERY.using(b).query().findOrFail(1);

        post.setConnection(manager.query("aMain"));

        assertSame(manager.query("aMain"), post.getQueryFactory());
        assertEquals(FROM_B_NAMED, labels(post.tags().get()));
    }

    @Test
    @SuppressWarnings("unchecked")
    void factoryBoundDatabasesOfOneConnectionNameLoadApart() {
        try (DatabaseManager first = sameNames("aMain", "aNamed");
                DatabaseManager second = sameNames("bMain", "bNamed")) {
            ModelCollection<Author> merged = (ModelCollection<Author>) Author.QUERY
                    .on(first.query("main")).query().get()
                    .concat(Author.QUERY.on(second.query("main")).query().get());
            List<Object> own = Arrays.asList("aMain", "bMain");

            assertEquals(own, labels(merged.fresh()));
            merged.load("posts");

            assertEquals(Collections.singletonList("aMain"), related(merged, 0, "posts"));
            assertEquals(Collections.singletonList("bMain"), related(merged, 1, "posts"));
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void resolversOfOneManagerShareOneLoadQuery() {
        ModelCollection<Author> merged = (ModelCollection<Author>) Author.QUERY
                .using(ConnectionResolver.of(manager)).query().get()
                .concat(Author.QUERY.using(ConnectionResolver.of(manager)).query().get());
        List<String> statements = new ArrayList<>();
        manager.connection("aMain").events().listen(event -> statements.add(event.sql()));

        merged.load("posts");

        assertEquals(1, statements.size(), statements.toString());
    }

    @Test
    void aNewUnboundModelAtTheHeadDoesNotChooseTheDatabase() {
        Author added = new Author();
        Author stored = author();
        ModelCollection<Author> authors =
                new ModelCollection<>(Arrays.asList(added, stored), Author.QUERY);

        authors.load("namedMany");
        authors.loadCount("posts");

        assertSame(added, authors.get(0));
        assertEquals(FROM_B_NAMED, labels((ModelCollection<?>) stored.getRelation("namedMany")));
        assertDefaultUntouched();
    }

    @Test
    void aNameTheParentsResolverLacksIsUnknown() {
        ConnectionResolver only = new ConnectionResolver().register("main", manager.query("bMain"));
        only.setDefaultConnection("main");
        Author author = Author.QUERY.using(only).query().findOrFail(1);

        DiwanDatabaseException e = assertThrows(DiwanDatabaseException.class,
                () -> author.namedMany().get());

        assertEquals(DiwanDatabaseErrorCode.UNKNOWN_CONNECTION, e.errorCode());
    }

    @Test
    void noProcessDefaultIsNeeded() {
        installation.close();
        installation = null;

        assertEquals(FROM_B_NAMED, labels(author().namedMany().get()));
        DiwanDatabaseException e = assertThrows(DiwanDatabaseException.class,
                () -> new Named().getQueryFactory());
        assertEquals(EloquentErrorCode.NO_CONNECTION_FOR_MODEL, e.errorCode());
    }
}
