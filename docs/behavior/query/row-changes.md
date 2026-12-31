# Row change hooks

A row hook (`RowChangeListener`) receives the rows a write changed, inside the transaction of that
write, so an application can keep a change log that is saved with the data or not at all. It is
registered with `ConnectionEvents.onRowsChanged` or `onRowsChangedExcept`, or with the same calls
on `Connection.builder()` and `DatabaseManager.builder()`.

```java
connection.events().onRowsChangedExcept(List.of("change_log"),
        (tx, change) -> writeLog(tx, change));
```

## When the hook runs

1. A write of the query builder, a model or a relation to a watched table runs in a new transaction,
   or a savepoint inside one. The hooks run in it after the write, in registration order.
2. A write is watched when a hook does not skip the table, hooks are not switched off on the thread,
   no row hook is running on it and the connection does not pretend.
3. A write that changed no row calls no hook. `truncate` always calls it.
4. Rows skipped by `insertOrIgnore`, and rows an `upsert` with no update columns left as they were,
   are not reported.
5. Writes made inside a hook call no hook, and neither do the writes of an after-commit or
   after-rollback callback the hook adds.
6. A write usually calls each hook once. A very large write may call it more than once, each time
   with other rows.
7. Data migrations written with the builder call the hooks.

## What the hook receives

- `table()` is the table as the write named it: without alias, with its schema, without the prefix.
- `kind()` is `INSERTED`, `UPDATED`, `DELETED` or `AFFECTED`. An upsert is `AFFECTED`. More kinds
  may come, so a caller keeps an `else` branch.
- `keys()` holds one map per row, from key column to the value the database returned, in key order.
  A number can come as `Integer`, `Long` or `BigDecimal` depending on the database, and a binary key
  as `byte[]`, so a change log writes each value by itself, bytes as hex.
- `columns()` holds the columns an update or upsert set, else nothing.
- `isEveryRowKnown()` is `false`, and `keys()` empty, for `truncate` and a raw SQL report.

## The key

The key is the primary key with `not null` columns (on SQLite also an `integer primary key`). A
declared primary key that allows null, possible on SQLite, cannot be used, and no unique index
stands in for it. A table without a primary key uses the usable unique index with the fewest
columns, then by name. A usable index has only `not null` columns, no condition and no expression;
on PostgreSQL a deferrable primary key or index does not count. The key is read from the database
on every watched write. On SQLite a `without rowid` table is refused with `ROW_KEY_MISSING` even
with a primary key, because the writes find their rows by `rowid`.

A table with no usable key refuses the write with `ROW_KEY_MISSING` before any row is written, and
so do a table that does not exist and a view. A
write that sets a key column is refused with `ROW_KEY_CHANGED`, because the old key would be lost.
An upsert that only repeats its `uniqueBy` columns is allowed. On SQLite, setting `rowid`,
`_rowid_` or `oid` on a table keyed by an `integer primary key` is refused too.

## Switching off

- `onRowsChangedExcept` names the tables to skip. A name is compared, ignoring case, with the whole
  table text of the write without its alias, so `public.orders` and `orders` are two names.
- `withoutRowChanges` switches the hooks off for work on the current thread and calls nest.
  Table-change listeners still hear of the writes.
- It does not cover what runs after a commit or a rollback: writes in `afterCommit` and
  `afterRollback` callbacks, commit listeners and `onTablesChanged` handlers call the hooks, also
  when the commit happens inside the block.

## Raw SQL

`Connection.tablesChanged(table, kinds)` reports a table raw SQL changed. The hook gets no keys. One
distinct kind is passed on; none or several become `AFFECTED`, and with none the table event gets
all three kinds. Inside a transaction the hook runs at once and the table event follows the commit.
Outside one the hook runs in its own transaction, after the raw SQL is already saved. In pretend
mode nothing happens.

## Failure

The failure reaches the caller as it is. The write and what the hooks wrote are undone, also when
the caller's transaction catches the failure, later hooks do not run and no table change is
announced. For a raw SQL report the statement itself is undone only when the failure leaves its
transaction. A retried transaction runs the hooks again, so a hook does database work only.

A connection that is not one of the library's own but has row hooks, or a database that cannot
report changed rows, refuses the write with `ROW_CHANGE_UNSUPPORTED`.

## Limits

All databases:

- Rows the database changes by itself (cascades, set null, triggers) are not reported, and neither
  is a key a trigger or a generated column changes.
- Raw SQL is seen only when the application reports it.
- All keys of one bulk write are in memory while the hooks run.
- A listener that fails after the commit makes the call throw although the row is saved.

SQLite:

- A list insert runs row by row, so a table that refers to itself needs parents before their
  children in the list. An update or delete of more than 20,000 of its rows runs in several
  statements and can fail between them.
- An update that a conflict clause or a trigger partly skips is refused with
  `ROW_CHANGE_UNSUPPORTED`; the rows a delete skips are left out of the keys.
- A watched `truncate` runs in a transaction, so a table that refers to itself with
  `on delete restrict` can be refused.
- A watched write that opens its own transaction waits for another writer. Inside a transaction
  that has already read, `transaction_mode` `immediate` avoids a busy error.

PostgreSQL:

- The database user needs the right to read the key columns.
- A parent table with inheritance children can report one key for two rows.
- Each watched write in a transaction takes a savepoint, so a list write is preferred to many
  single writes.
