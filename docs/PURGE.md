# Purging old deleted rows

Rows that have been in the trash longer than their retention are permanently deleted.

```yaml
softdelete:
  purge:
    enabled: true          # scheduled run; off by default
    retention: 1y
    cron: "0 0 3 * * *"
  tables:
    unmatched_pwbt_transaction:
      retention: 90d
    ledger_entries:
      retention: never
```

Retention: `90d`, `2w`, `6M` (calendar months), `1y`, `12h`, `30m`, ISO-8601 (`P1Y6M`), or `never`.
Per entity also `@SoftDeleteRetention("6M")`.

## On demand

```java
repository.countTrashedOlderThan("6M");
repository.purgeTrashedOlderThan("6M");     // returns rows deleted
softDeletePurger.purgeAll();                // every entity with its own retention
softDeletePurger.purge(Post.class);
```

## How a run works

- Ids are read a page at a time (`batch-size`); each row is deleted in its own transaction.
- Related rows follow the relation rules ([RELATIONS.md](RELATIONS.md)): a parent waits (is *postponed*)
  while it has active children, hard children under SAFE/RESTRICT, or deleted children whose own retention
  has not passed (e.g. `never`). It is retried on later runs.
- A row that fails (a foreign key the library doesn't know about) is logged, counted and skipped.
- `dry-run: true` counts eligible rows and deletes nothing.
- Each run returns a `PurgeResult` per entity (purged, postponed, failed) and publishes `TrashPurgedEvent`.

## Several instances

Every instance purges unless you define a `SoftDeletePurgeLock` bean (backed by ShedLock, a DB lock, …).
Concurrent runs are safe: rows already removed are skipped.
