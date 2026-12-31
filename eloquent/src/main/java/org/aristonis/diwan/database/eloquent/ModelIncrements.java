// --- about start ---
// desc: Adds to or subtracts from one column of a model's row, in the database and on the model.
// outline: apply
// --- about end ---
package org.aristonis.diwan.database.eloquent;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.aristonis.diwan.database.eloquent.exception.internal.ModelErrors;
import org.aristonis.diwan.database.query.Builder;

/** The work behind {@link Model#increment(String, Number, Map)} and {@code decrement}. */
final class ModelIncrements {

    private ModelIncrements() {
    }

    /**
     * Adds an amount to a column or subtracts it, as {@link Model#increment(String, Number, Map)}.
     *
     * @param model the model whose row to change, never {@code null}
     * @param column the column, never {@code null}
     * @param amount the amount, never {@code null}
     * @param extra other columns to set, never {@code null}
     * @param up {@code true} to add, {@code false} to subtract
     * @return the affected rows, 0 when the {@code updating()} hook vetoed it
     */
    static int apply(Model model, String column, Number amount, Map<String, ?> extra, boolean up) {
        Objects.requireNonNull(column, "column");
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(extra, "extra");
        if (!model.exists) {
            throw ModelErrors.modelNotPersisted(
                    "Cannot increment or decrement a model that is not in the database",
                    model.getClass().getName());
        }
        model.requireDeferrable();
        return model.asWrite(() -> write(model, column, amount, extra, up));
    }

    private static int write(Model model, String column, Number amount, Map<String, ?> extra,
            boolean up) {
        Map<String, Object> before = model.getAttributes();
        Map<String, Object> written = new LinkedHashMap<>(extra);
        String updatedAt = model.getUpdatedAtColumn();
        if (model.usesTimestamps() && updatedAt != null && !written.containsKey(updatedAt)) {
            written.put(updatedAt, model.freshTimestampValue());
        }
        model.putRawAttribute(column, ModelNumbers.add(model.getRawAttribute(column), amount, up));
        model.forceFill(written);
        Map<String, Object> stored = new LinkedHashMap<>(written);
        for (String key : written.keySet()) {
            stored.put(key, model.getRawAttribute(key));
        }
        if (!model.fireHalting(ModelEvent.UPDATING)) {
            model.setRawAttributes(before);
            return 0;
        }
        model.beforeWrite();
        Builder query = model.beforeSql(model.setKeysForSaveQuery(model.newBaseQuery()));
        int affected = up ? query.increment(column, amount, stored) : query.decrement(column, amount, stored);
        model.syncChanges();
        model.fire(ModelEvent.UPDATED);
        String[] synced = written.keySet().toArray(new String[written.size() + 1]);
        synced[written.size()] = column;
        model.syncOriginalAttributes(synced);
        return affected;
    }
}
