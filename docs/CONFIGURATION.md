# Configuration

Everything works without configuration. All properties live under `softdelete`.

| Property | Default | Meaning |
|---|---|---|
| `softdelete.column-name` | `deleted_at` | Soft-delete column. `@SoftDeleteColumn("…")` overrides it per entity. |
| `softdelete.default-enabled` | `true` | Soft delete on for every entity extending `SoftDeletableEntity`. |
| `softdelete.tables.<table>.enabled` | – | Switch one table on or off. Key: table or entity name, case, `-` and `_` ignored. |
| `softdelete.tables.<table>.retention` | – | Purge retention for one table. |
| `softdelete.tables.<table>.recreate-strategy` | – | `FREE_UNIQUE` or `REVIVE` for one table. |
| `softdelete.recreate.strategy` | `FREE_UNIQUE` | See [RECREATE.md](RECREATE.md). |
| `softdelete.recreate.tombstone-separator` | `~del~` | Separator in freed unique values. |
| `softdelete.purge.enabled` | `false` | Run the scheduled purge. Manual purges work either way. |
| `softdelete.purge.retention` | `365d` | `90d`, `2w`, `6M`, `1y`, `12h`, ISO-8601 (`P1Y6M`) or `never`. |
| `softdelete.purge.cron` | `0 0 3 * * *` | When the scheduled purge runs. |
| `softdelete.purge.zone` | `UTC` | Zone for the cron and for month/year arithmetic. |
| `softdelete.purge.batch-size` | `500` | Ids read per page. |
| `softdelete.purge.dry-run` | `false` | Count and log, delete nothing. |
| `softdelete.relations.default-action` | `SAFE` | Action for relations without `@OnSoftDelete`. See [RELATIONS.md](RELATIONS.md). |
| `softdelete.relations.actions.<ChildEntity>.<field>` | – | Action for one relation, e.g. `actions.Order.customer=CASCADE`. |
| `softdelete.startup-check.enabled` | `true` | Fail startup if a table lacks its column, or deleted rows sit in a legacy `deleted_at`. |
| `softdelete.actuator.enabled` | `true` | Register `/actuator/softdelete` (Actuator on the classpath; expose it as usual). |

Precedence for per-table values: `softdelete.tables.<table>.*` → entity annotation → global property.

```yaml
softdelete:
  purge:
    enabled: true
    retention: 1y
  tables:
    audit_log:
      enabled: false          # deletes on audit_log are permanent
    unmatched_pwbt_transaction:
      retention: 90d
    customers:
      recreate-strategy: REVIVE
  relations:
    actions:
      Order:
        customer: RESTRICT
```

## Annotations

| Annotation | On | Purpose |
|---|---|---|
| `@SoftDeleteColumn("removed_at")` | entity | Column name for this entity |
| `@SoftDeleteUnique` | field | Unique among active rows; freed or matched on re-create |
| `@SoftDeleteRecreate(REVIVE)` | entity | Re-create strategy |
| `@SoftDeleteRetention("6M")` | entity | Purge retention (`never` to keep forever) |
| `@OnSoftDelete(CASCADE)` | association field | What deleting the parent does to these children |

## Beans you can provide

| Bean | Default |
|---|---|
| `SoftDeleteActorProvider` | `AuditorAware` if present, then the Spring Security principal |
| `SoftDeletePurgeLock` | none (every instance purges; already-removed rows are skipped) |

Every library bean is `@ConditionalOnMissingBean`.
