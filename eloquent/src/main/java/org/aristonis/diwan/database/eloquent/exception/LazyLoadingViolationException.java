// --- about start ---
// desc: Signals a lazy load while lazy loading is prevented.
// outline: getModelClass, getRelation
// --- about end ---
package org.aristonis.diwan.database.eloquent.exception;

import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Signals a lazy load while lazy loading is prevented.
 *
 * <p>Thrown when {@code ModelQuery.preventLazyLoading(true)} is set and code reads a relation that
 * is not loaded from a model that came in a result of more than one row. No query has run. The
 * message names the model class and the relation; it carries no attribute value.
 *
 * <p>The error code is {@code diwan.database.LAZY_LOADING_VIOLATION}, of kind {@code USAGE}; its
 * context holds {@code model} and {@code relation}. Instances are immutable after construction.
 */
public final class LazyLoadingViolationException extends DiwanDatabaseException {

    private static final long serialVersionUID = 2L;

    /** The model class. */
    private final transient Class<?> modelClass;

    /** The relation that was read. */
    private final String relation;

    /**
     * Creates an exception.
     *
     * @param modelClass the model class, never {@code null}
     * @param relation the relation that was read, never {@code null}
     * @throws NullPointerException if an argument is {@code null}
     */
    public LazyLoadingViolationException(Class<?> modelClass, String relation) {
        super(DiwanDatabaseErrorCode.LAZY_LOADING_VIOLATION,
                "Attempted to lazy load [" + Objects.requireNonNull(relation, "relation") + "] on model ["
                        + Objects.requireNonNull(modelClass, "modelClass").getName() + "] but lazy loading is disabled.",
                context(modelClass, relation));
        this.modelClass = modelClass;
        this.relation = relation;
    }

    private static Map<String, Object> context(Class<?> modelClass, String relation) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("model", modelClass.getName());
        context.put("relation", relation);
        return context;
    }

    /**
     * Returns the model class.
     *
     * @return the model class, or {@code null} after deserialisation
     */
    public Class<?> getModelClass() {
        return modelClass;
    }

    /**
     * Returns the relation that was read.
     *
     * @return the relation name, never {@code null}
     */
    public String getRelation() {
        return relation;
    }
}
