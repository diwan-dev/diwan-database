// --- about start ---
// desc: Test helper that provides a grammar with the upsert forms PostgreSQL and SQLite both use.
// --- about end ---
package org.aristonis.diwan.database.query;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The base grammar plus the upsert forms PostgreSQL and SQLite share, to test the core in isolation. */
class UpsertStubGrammar extends QueryGrammar {

    UpsertStubGrammar() {
        super("");
    }

    @Override
    public int eagerKeyChunkSize() {
        return 900;
    }

    @Override
    public int inlineKeyChunkSize() {
        return 20_000;
    }

    @Override
    protected String compileInsertOrIgnore(Builder query, List<? extends Map<String, ?>> rows) {
        return compileInsert(query, rows).get() + " on conflict do nothing";
    }

    @Override
    protected String compileUpsert(Builder query, List<? extends Map<String, ?>> rows, List<String> uniqueBy,
            List<String> excluded, Map<String, ?> values) {
        return compileInsert(query, rows).get() + " " + onConflict(uniqueBy, excluded, values);
    }

    private String onConflict(List<String> uniqueBy, List<String> excluded, Map<String, ?> values) {
        String target = "on conflict (" + columnize(uniqueBy) + ")";
        List<String> assignments = new ArrayList<>(excluded.size() + values.size());
        for (String column : excluded) {
            String wrapped = wrap(column);
            assignments.add(wrapped + " = " + wrap("excluded") + "." + wrapped);
        }
        for (Map.Entry<String, ?> entry : values.entrySet()) {
            assignments.add(wrap(entry.getKey()) + " = " + parameter(entry.getValue()));
        }
        if (assignments.isEmpty()) {
            return target + " do nothing";
        }
        return target + " do update set " + String.join(", ", assignments);
    }
}
