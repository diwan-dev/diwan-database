// --- about start ---
// desc: Checks that the models of one operation are all of one class.
// outline: requireOne
// --- about end ---
package org.aristonis.diwan.database.eloquent.internal;

import java.util.List;
import java.util.Objects;
import org.aristonis.diwan.database.Internal;
import org.aristonis.diwan.database.eloquent.Model;
import org.aristonis.diwan.database.eloquent.exception.internal.RelationErrors;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;

/**
 * Refuses an operation that would run one class's query for models of several classes.
 *
 * <p>Internal: not API.
 */
@Internal
public final class ModelClasses {

    private ModelClasses() {
    }

    /**
     * Returns the first model after checking that every model has its exact class.
     *
     * @param models the models, never {@code null} or empty
     * @param messageStart the start of the error message, without the class names
     * @param nullName the name a {@code null} model is reported under
     * @return the first model, never {@code null}
     * @throws NullPointerException if a model is {@code null}
     * @throws DiwanDatabaseException with code {@code MODEL_CLASS_MISMATCH} if the classes differ
     */
    public static Model requireOne(
            List<? extends Model> models, String messageStart, String nullName) {
        Model first = Objects.requireNonNull(models.get(0), nullName);
        Class<?> type = first.getClass();
        for (Model model : models) {
            Objects.requireNonNull(model, nullName);
            if (model.getClass() != type) {
                throw RelationErrors.modelClassMismatch(messageStart + ": [" + type.getName()
                        + "] and [" + model.getClass().getName() + "]",
                        type.getName(), model.getClass().getName());
            }
        }
        return first;
    }
}
