// --- about start ---
// desc: Signals that a lookup that must find a model found none.
// outline: getModel, getIds
// --- about end ---
package org.aristonis.diwan.database.eloquent.exception;

import org.aristonis.diwan.database.eloquent.Model;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Thrown when a lookup that must find a model finds none, with the message
 * {@code "diwan.database.MODEL_NOT_FOUND: No query results for model [app.User] (2 ids)."}. The
 * message holds the number of ids asked for, never their values; {@link #getIds()} returns them.
 *
 * <p>The code is {@code diwan.database.MODEL_NOT_FOUND}, of kind {@code DATA}; the context holds
 * {@code model}, the model class name, and {@code count}, the number of ids asked for.
 */
public final class ModelNotFoundException extends DiwanDatabaseException {

    private static final long serialVersionUID = 2L;

    /** The binary name of the model class. */
    private final String model;

    /** The ids not found, as text. */
    private final String[] ids;

    /**
     * Creates the exception for a model class and the ids that were not found.
     *
     * @param model the model class, never {@code null}
     * @param ids the ids not found, never {@code null}, may be empty; kept as text
     * @throws NullPointerException if an argument is {@code null}
     */
    public ModelNotFoundException(Class<? extends Model> model, Collection<?> ids) {
        this(Objects.requireNonNull(model, "model").getName(), text(ids));
    }

    private ModelNotFoundException(String model, List<String> ids) {
        super(DiwanDatabaseErrorCode.MODEL_NOT_FOUND,
                "No query results for model [" + model + "]" + countSuffix(ids.size()),
                context(model, ids.size()));
        this.model = model;
        this.ids = ids.toArray(new String[0]);
    }

    private static String countSuffix(int count) {
        if (count == 0) {
            return ".";
        }
        return count == 1 ? " (1 id)." : " (" + count + " ids).";
    }

    private static Map<String, Object> context(String model, int count) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("model", model);
        context.put("count", count);
        return context;
    }

    private static List<String> text(Collection<?> ids) {
        List<String> out = new ArrayList<>(Objects.requireNonNull(ids, "ids").size());
        for (Object id : ids) {
            out.add(String.valueOf(id));
        }
        return Collections.unmodifiableList(out);
    }

    /**
     * Returns the binary name of the model class, such as {@code app.User}.
     *
     * @return the class name, never {@code null}
     */
    public String getModel() {
        return model;
    }

    /**
     * Returns the ids that were not found, as text.
     *
     * @return the ids, unmodifiable, in the order given, never {@code null}
     */
    public List<String> getIds() {
        return Collections.unmodifiableList(Arrays.asList(ids));
    }
}
