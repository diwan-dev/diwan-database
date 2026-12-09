// --- about start ---
// desc: Tests the relation name map: insertion order, duplicate and null refusal, and the not-
//   found exceptions.
// --- about end ---
package org.aristonis.diwan.database.eloquent.relations;

import org.aristonis.diwan.database.eloquent.exception.ClassMorphViolationException;
import org.aristonis.diwan.database.eloquent.exception.InvalidRelationException;
import org.aristonis.diwan.database.eloquent.exception.LazyLoadingViolationException;
import org.aristonis.diwan.database.eloquent.exception.RelationNotFoundException;
import org.aristonis.diwan.database.eloquent.exception.UnregisteredModelException;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.aristonis.diwan.contracts.error.ErrorKind;
import org.aristonis.diwan.database.eloquent.Model;
import org.junit.jupiter.api.Test;

class RelationMapTest {

    static class Animal extends Model {
    }

    static final class Dog extends Animal {
    }

    private static <M extends Model> RelationFactory<M> none() {
        return model -> null;
    }

    @Test
    void namesKeepInsertionOrder() {
        RelationMap<Dog> map = RelationMap.of(Dog.class)
                .add("owner", none()).add("toys", none()).add("bowl", none());

        assertEquals(Arrays.asList("owner", "toys", "bowl"), map.names());
        assertSame(Dog.class, map.modelClass());
    }

    @Test
    void addReturnsANewMap() {
        RelationMap<Dog> empty = RelationMap.of(Dog.class);

        RelationMap<Dog> one = empty.add("owner", none());

        assertNotSame(empty, one);
        assertTrue(empty.names().isEmpty());
        assertEquals(Collections.singletonList("owner"), one.names());
    }

    @Test
    void duplicateNameIsRefused() {
        RelationMap<Dog> map = RelationMap.of(Dog.class).add("owner", none());

        DiwanDatabaseException e = assertThrows(DiwanDatabaseException.class, () -> map.add("owner", none()));

        assertEquals(DiwanDatabaseErrorCode.DUPLICATE_RELATION, e.errorCode());
        assertTrue(e.getMessage().contains("[owner]"));
        assertEquals(Collections.singletonList("owner"), map.names());
    }

    @Test
    void factoryForASupertypeIsAccepted() {
        RelationFactory<Animal> forAnimals = animal -> null;

        RelationMap<Dog> map = RelationMap.of(Dog.class).add("owner", forAnimals);

        assertEquals(Collections.singletonList("owner"), map.names());
    }

    @Test
    void namesAreUnmodifiable() {
        List<String> names = RelationMap.of(Dog.class).add("owner", none()).names();

        assertThrows(UnsupportedOperationException.class, () -> names.add("x"));
        assertThrows(UnsupportedOperationException.class, () -> names.remove(0));
    }

    @Test
    void emptyMapIsForModel() {
        RelationMap<Model> empty = RelationMap.empty();

        assertSame(Model.class, empty.modelClass());
        assertTrue(empty.names().isEmpty());
    }

    @Test
    void nullArgumentsAreRefused() {
        RelationMap<Dog> map = RelationMap.of(Dog.class);

        assertThrows(NullPointerException.class, () -> RelationMap.of(null));
        assertThrows(NullPointerException.class, () -> map.add(null, none()));
        assertThrows(NullPointerException.class, () -> map.add("owner", null));
    }

    @Test
    void notFoundExceptionCarriesItsParts() {
        RelationNotFoundException e = new RelationNotFoundException(Dog.class, "tail", Arrays.asList("owner", "toys"));

        assertSame(Dog.class, e.getModelClass());
        assertEquals("tail", e.getRelation());
        assertEquals(Arrays.asList("owner", "toys"), e.getKnownRelations());
        assertEquals("diwan.database.RELATION_NOT_FOUND: Call to undefined relationship [tail] on model ["
                + Dog.class.getName() + "]. Known: owner, toys", e.getMessage());
    }

    @Test
    void notFoundMessageCapsKnownNamesAtTwenty() {
        List<String> known = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            known.add("r" + i);
        }

        RelationNotFoundException e = new RelationNotFoundException(Dog.class, "x", known);

        assertTrue(e.getMessage().endsWith("r18, r19, and 5 more"), e.getMessage());
        assertTrue(!e.getMessage().contains("r20"));
        assertEquals(25, e.getKnownRelations().size());
        assertThrows(UnsupportedOperationException.class, () -> e.getKnownRelations().add("y"));
    }

    @Test
    void notFoundWithNoKnownNames() {
        RelationNotFoundException e = new RelationNotFoundException(Dog.class, "x", Collections.emptyList());

        assertTrue(e.getMessage().endsWith(" Known: none"), e.getMessage());
    }

    @Test
    void invalidRelationExceptionCarriesItsParts() {
        InvalidRelationException e = new InvalidRelationException(Dog.class, "owner", "the factory returned null");

        assertSame(Dog.class, e.getModelClass());
        assertEquals("owner", e.getRelation());
        assertEquals("the factory returned null", e.getReason());
        assertEquals("diwan.database.INVALID_RELATION: Invalid relation [owner] on model [" + Dog.class.getName()
                + "]: the factory returned null", e.getMessage());
        assertTrue(e instanceof DiwanDatabaseException);
    }

    @Test
    void invalidRelationWithoutANameNamesTheMap() {
        InvalidRelationException e = new InvalidRelationException(Dog.class, null, "the map is for another class");

        assertEquals("diwan.database.INVALID_RELATION: Invalid relations() on model [" + Dog.class.getName()
                + "]: the map is for another class", e.getMessage());
    }

    @Test
    void invalidRelationRethrownKeepsTheMessage() {
        InvalidRelationException first = new InvalidRelationException(Dog.class, "owner", "bad");

        InvalidRelationException again = new InvalidRelationException(first);

        assertEquals(first.getMessage(), again.getMessage());
        assertSame(first, again.getCause());
        assertEquals("owner", again.getRelation());
        assertSame(Dog.class, again.getModelClass());
        assertEquals("bad", again.getReason());
    }

    @Test
    void lazyLoadingViolationCarriesItsParts() {
        LazyLoadingViolationException e = new LazyLoadingViolationException(Dog.class, "owner");

        assertSame(Dog.class, e.getModelClass());
        assertEquals("owner", e.getRelation());
        assertEquals("diwan.database.LAZY_LOADING_VIOLATION: Attempted to lazy load [owner] on model ["
                + Dog.class.getName() + "] but lazy loading is disabled.", e.getMessage());
    }

    private static Map<String, Object> expected(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((String) pairs[i], pairs[i + 1]);
        }
        return map;
    }

    @Test
    void relationNotFoundCarriesItsCodeKindAndContext() {
        RelationNotFoundException e = new RelationNotFoundException(Dog.class, "x", Collections.emptyList());

        assertEquals(DiwanDatabaseErrorCode.RELATION_NOT_FOUND, e.errorCode());
        assertEquals(ErrorKind.USAGE, e.errorCode().kind());
        assertEquals(expected("model", Dog.class.getName(), "relation", "x"), e.context());
    }

    @Test
    void invalidRelationCarriesItsCodeKindAndContext() {
        InvalidRelationException e = new InvalidRelationException(Dog.class, "owner", "bad");

        assertEquals(DiwanDatabaseErrorCode.INVALID_RELATION, e.errorCode());
        assertEquals(ErrorKind.USAGE, e.errorCode().kind());
        assertEquals(expected("model", Dog.class.getName()), e.context());
    }

    @Test
    void invalidRelationWithNullRelationAndCopyKeepContextToModelOnly() {
        InvalidRelationException e = new InvalidRelationException(Dog.class, null, "bad");
        InvalidRelationException again = new InvalidRelationException(e);

        assertEquals(expected("model", Dog.class.getName()), e.context());
        assertEquals(DiwanDatabaseErrorCode.INVALID_RELATION, again.errorCode());
        assertEquals(expected("model", Dog.class.getName()), again.context());
    }

    @Test
    void unregisteredModelCarriesItsCodeKindAndContext() {
        UnregisteredModelException e = new UnregisteredModelException(Dog.class);

        assertEquals(DiwanDatabaseErrorCode.MODEL_NOT_REGISTERED, e.errorCode());
        assertEquals(ErrorKind.USAGE, e.errorCode().kind());
        assertEquals(expected("model", Dog.class.getName()), e.context());
    }

    @Test
    void lazyLoadingViolationCarriesItsCodeKindAndContext() {
        LazyLoadingViolationException e = new LazyLoadingViolationException(Dog.class, "owner");

        assertEquals(DiwanDatabaseErrorCode.LAZY_LOADING_VIOLATION, e.errorCode());
        assertEquals(ErrorKind.USAGE, e.errorCode().kind());
        assertEquals(expected("model", Dog.class.getName(), "relation", "owner"), e.context());
    }

    @Test
    void classMorphViolationCarriesItsCodeKindAndContext() {
        ClassMorphViolationException e = new ClassMorphViolationException("no.such.Thing");

        assertEquals(DiwanDatabaseErrorCode.MORPH_NOT_MAPPED, e.errorCode());
        assertEquals(ErrorKind.CONFIG, e.errorCode().kind());
        assertEquals(expected("model", "no.such.Thing"), e.context());
    }
}
