// --- about start ---
// desc: Factories built on an entry of a second resolver write their related models there.
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import static org.aristonis.diwan.database.eloquent.FakeDb.row;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.aristonis.diwan.database.eloquent.factory.Factory;
import org.junit.jupiter.api.Test;

/** has, hasAttached, forParent and nested factory values from a factory of a second resolver. */
class NamedRelatedFactoryTest extends NamedRelatedTestBase {

    private static List<String> lines(String... lines) {
        return Arrays.asList(lines);
    }

    private static <M extends Model> Factory<M> factory(ModelQuery<M> query) {
        Map<String, Object> values = row("label", "made");
        return Factory.of(query, () -> values);
    }

    @Test
    void hasCreatesNamedAndUnnamedChildrenThroughTheParentsResolver() {
        factory(Author.QUERY.using(b))
                .has(factory(Named.QUERY), "namedMany")
                .has(factory(Post.QUERY).has(factory(Tag.QUERY), "tags"), "posts")
                .create();

        assertDefaultUntouched();
        assertEquals(lines("bMain", "made"), stored("bMain", "authors"));
        assertEquals(lines("bNamed", "made"), stored("bNamed", "named"));
        assertEquals(lines("bMain", "made"), stored("bMain", "posts"));
        assertEquals(lines("bNamed", "made"), stored("bNamed", "tags"));
    }

    @Test
    void hasAttachedCreatesAndLinksThroughTheParentsResolver() {
        factory(Author.QUERY.using(b))
                .hasAttached(factory(Role.QUERY), row("note", "made"), "roles")
                .create();

        assertDefaultUntouched();
        assertEquals(lines("bNamed", "bNamed-spare", "made"), stored("bNamed", "roles"));
        assertEquals(lines("bNamed", "made"), stored("bNamed", "author_role"));
    }

    @Test
    void forParentCreatesTheOwnersThroughTheChildsResolver() {
        factory(Post.QUERY.using(b))
                .forParent(factory(Author.QUERY), "author")
                .forParent(factory(Named.QUERY), "editor")
                .create();

        assertDefaultUntouched();
        assertEquals(lines("bMain", "made"), stored("bMain", "authors"));
        assertEquals(lines("bNamed", "made"), stored("bNamed", "named"));
    }

    @Test
    void anOwnerOfAnOwnerKeepsTheResolver() {
        factory(Tag.QUERY.using(b))
                .forParent(factory(Post.QUERY).forParent(factory(Author.QUERY), "author"), "post")
                .create();

        assertDefaultUntouched();
        assertEquals(lines("bMain", "made"), stored("bMain", "authors"));
        assertEquals(lines("bMain", "made"), stored("bMain", "posts"));
    }

    @Test
    void anOwnerOfAChildKeepsTheResolver() {
        factory(Author.QUERY.using(b))
                .has(factory(Post.QUERY).forParent(factory(Named.QUERY), "editor"), "posts")
                .create();

        assertDefaultUntouched();
        assertEquals(lines("bNamed", "made"), stored("bNamed", "named"));
    }

    @Test
    void anAfterMakingHookOfAChildReadsThroughTheParentsResolver() {
        List<Object> read = new ArrayList<>();
        Factory<Post> posts = Factory.of(Post.QUERY, () -> row("label", "made", "named_id", 1))
                .afterMaking(post -> read.add(post.editor().getResults().getAttribute("label")));

        factory(Author.QUERY.using(b)).has(posts, "posts").create();

        assertEquals(Collections.singletonList("bNamed"), read);
        assertDefaultUntouched();
    }

    @Test
    void anAfterMakingHookThatSavesTheChildWritesThroughTheParentsResolver() {
        Factory<Post> posts = factory(Post.QUERY).afterMaking(post -> post.save());

        factory(Author.QUERY.using(b)).has(posts, "posts").create();

        assertDefaultUntouched();
        assertEquals(lines("bMain", "made"), stored("bMain", "posts"));
    }

    @Test
    void aFactoryOnAQueryFactoryWritesOwnersAndChildrenThere() {
        factory(Author.QUERY.on(manager.query("bMain")))
                .has(factory(Post.QUERY), "posts")
                .create();
        factory(Post.QUERY.on(manager.query("bMain")))
                .forParent(factory(Author.QUERY), "author")
                .create();

        assertDefaultUntouched();
        assertEquals(lines("bMain", "made", "made"), stored("bMain", "authors"));
        assertEquals(lines("bMain", "made", "made"), stored("bMain", "posts"));
    }

    @Test
    void aNestedFactoryValueIsCreatedThroughTheParentsResolver() {
        Factory<Author> authors = factory(Author.QUERY);
        Factory.of(Post.QUERY.using(b), () -> row("label", "made", "author_id", authors))
                .create();

        assertDefaultUntouched();
        assertEquals(lines("bMain", "made"), stored("bMain", "authors"));
    }
}
