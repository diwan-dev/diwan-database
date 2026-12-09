// --- about start ---
// desc: Signals that a polymorphic relation met a model class or type string the morph map does
//   not cover.
// outline: model
// --- about end ---
package org.aristonis.diwan.database.eloquent.exception;

import org.aristonis.diwan.database.eloquent.Model;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Signals that a polymorphic relation met a model class or a type string the morph map does not
 * cover.
 *
 * <p>It is thrown when a class has no alias while the map is required, when a stored type string
 * names no alias while the map is required, and when a stored type string names a class that is
 * missing or is not a {@link Model}. The message names the class or the string and tells the
 * caller to add it to the map.
 *
 * <p>The error code is {@code diwan.database.MORPH_NOT_MAPPED}, of kind {@code CONFIG}; its context
 * holds {@code model}. Instances are immutable after construction.
 */
public class ClassMorphViolationException extends DiwanDatabaseException {

    private static final long serialVersionUID = 2L;

    /** The class name or type string that failed. */
    private final String model;

    /**
     * Creates an exception.
     *
     * @param model the class name or type string that failed, never {@code null}
     * @throws NullPointerException if {@code model} is {@code null}
     */
    public ClassMorphViolationException(String model) {
        super(DiwanDatabaseErrorCode.MORPH_NOT_MAPPED,
                "No morph alias is defined for [" + Objects.requireNonNull(model, "model")
                        + "]; add it with MorphMap.morphMap.",
                context(model));
        this.model = model;
    }

    private static Map<String, Object> context(String model) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("model", model);
        return context;
    }

    /**
     * Returns the class name or type string that failed.
     *
     * @return the class name or type string, never {@code null}
     */
    public String model() {
        return model;
    }
}
