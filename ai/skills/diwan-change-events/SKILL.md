---
name: diwan-change-events
description: Reacts to data changes in Diwan Database, either by refreshing a screen or cache after a commit or by saving a change log or outbox in the same transaction as the write. Use when the task mentions onTablesChanged, onRowsChanged, onRowsChangedExcept, withoutRowChanges, tx.tablesChanged, table or row change events, a change log, an outbox, sync, a live query, or raw SQL that listeners must see.
---

# Diwan change events

## Steps

1. Pick the listener by the job:
   - Refresh a screen or cache: `onTablesChanged`. It fires after the commit, with table names.
   - Change log or outbox saved with the data: `onRowsChanged` or `onRowsChangedExcept`. The hook runs
     inside the transaction of the write, with the row keys.
2. For a row hook, give every watched table a not-null primary key or a not-null unique index. Skip
   the log table, and any SQLite `without rowid` table, with `onRowsChangedExcept`.
3. In the hook, write with the `tx` it gets, never the root connection. Do database work only: a
   retried transaction runs the hook again.
4. When `isEveryRowKnown()` is false (truncate, raw SQL), `keys()` is empty: treat the whole table as
   changed.
5. Register on `db.events()`, or on `DatabaseManager.builder()` for a row hook on every connection.

## Example

```java
Registration live = db.events().onTablesChanged(List.of("orders"), change -> reload());

db.events().onRowsChangedExcept(List.of("change_log"), (tx, change) -> {
    String sql = "insert into change_log (table_name, row_key, kind) values (?, ?, ?)";
    if (!change.isEveryRowKnown()) {
        tx.insert(sql, change.table(), null, change.kind().name());
    }
    for (Map<String, Object> key : change.keys()) {   // here every watched table is keyed by id
        tx.insert(sql, change.table(), String.valueOf(key.get("id")), change.kind().name());
    }
});

db.transaction(tx -> {   // raw SQL is seen only when you report it
    tx.update("update orders set total = 0 where id = ?", 7);
    tx.tablesChanged("orders", TableChangeKind.UPDATED);
    return null;
});
```

Kotlin:

```kotlin
val live = db.events().onTablesChanged(listOf("orders")) { reload() }
```

A table handler runs on the committing thread inside the write call: only signal there, and re-run
the query elsewhere.

## Pitfalls

- Do not set a key column in a write to a watched table. Name the `upsert` update columns without the
  key: `upsert(rows, List.of("email"), List.of("name"))`.
- Skip the hook for a bulk import with `db.events().withoutRowChanges(() -> importAll())`. It covers
  the current thread only.
- `saveQuietly` does not switch the hook off.
- Database cascades and triggers are not reported.

Events, keys, limits and errors are in the docs, sections "Table changes" and "Row changes":
https://aristonis.org/open-source/diwan-database/docs/main/connections-and-transactions
