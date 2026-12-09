// --- about start ---
// desc: Signals a mass assignment that names an attribute the model does not allow.
// outline: dropped
// --- about end ---
package org.aristonis.diwan.database.eloquent.exception;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.aristonis.diwan.database.exception.DiwanDatabaseErrorCode;
import org.aristonis.diwan.database.exception.DiwanDatabaseException;

/**
 * Thrown when a mass assignment names a key the model does not allow.
 *
 * <p>The code is {@code diwan.database.MASS_ASSIGNMENT}, of kind {@code USAGE}; the context holds
 * {@code model}, the model class name, and {@code attributes}, the comma-joined attribute names.
 * The names often come from request keys, so at most ten are listed, each cut to 64 characters
 * with control characters replaced, followed by {@code "and N more"} when there are more.
 */
public final class MassAssignmentException extends DiwanDatabaseException {

    private static final long serialVersionUID = 2L;

    private static final int MAX_NAMES = 10;

    private static final int MAX_NAME_LENGTH = 64;

    /**
     * Creates the exception for a model class and the attribute it refused, with the message
     * {@code "Add [title] to fillable property to allow mass assignment on [app.Post]."}.
     *
     * @param model the model class, never {@code null}
     * @param attributes the refused attribute names, never {@code null} and not empty
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if {@code attributes} is empty
     */
    public MassAssignmentException(Class<?> model, List<String> attributes) {
        this(Objects.requireNonNull(model, "model").getName(), joined(attributes), true);
    }

    private MassAssignmentException(String model, String names, boolean isRefusal) {
        super(DiwanDatabaseErrorCode.MASS_ASSIGNMENT, message(model, names, isRefusal), context(model, names));
    }

    /**
     * Creates the exception for the attributes a model dropped silently, with the message
     * {@code "Add fillable property [title, body] to allow mass assignment on [app.Post]."}.
     *
     * @param model the model class, never {@code null}
     * @param attributes the dropped attribute names, never {@code null} and not empty
     * @return the exception
     * @throws NullPointerException if an argument is {@code null}
     * @throws IllegalArgumentException if {@code attributes} is empty
     */
    public static MassAssignmentException dropped(Class<?> model, List<String> attributes) {
        return new MassAssignmentException(Objects.requireNonNull(model, "model").getName(), joined(attributes), false);
    }

    private static String joined(List<String> attributes) {
        if (Objects.requireNonNull(attributes, "attributes").isEmpty()) {
            throw new IllegalArgumentException("attributes must not be empty");
        }
        List<String> shown = new ArrayList<>();
        for (int i = 0; i < attributes.size() && i < MAX_NAMES; i++) {
            shown.add(safeName(attributes.get(i)));
        }
        String names = String.join(", ", shown);
        int more = attributes.size() - shown.size();
        return more > 0 ? names + " and " + more + " more" : names;
    }

    private static String safeName(String name) {
        String text = String.valueOf(name);
        String clipped = text.length() > MAX_NAME_LENGTH ? text.substring(0, MAX_NAME_LENGTH) + "..." : text;
        StringBuilder out = new StringBuilder(clipped.length());
        for (int i = 0; i < clipped.length(); i++) {
            char c = clipped.charAt(i);
            out.append(Character.isISOControl(c) ? '?' : c);
        }
        return out.toString();
    }

    private static String message(String model, String names, boolean isRefusal) {
        String format = isRefusal
                ? "Add [%s] to fillable property to allow mass assignment on [%s]."
                : "Add fillable property [%s] to allow mass assignment on [%s].";
        return String.format(Locale.ROOT, format, names, model);
    }

    private static Map<String, Object> context(String model, String names) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("model", model);
        context.put("attributes", names);
        return context;
    }
}
