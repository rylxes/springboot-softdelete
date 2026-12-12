# Validation results — 2026-12-12

MySQL 8.0.46 (Docker), library 2.0.0 installed locally. `./run.sh`: **all 24 scenarios pass**.

| Scenario | middleware (2.7) | websocket / notification (2.7) | coralpay (2.6) | indulge (3.4) |
|---|---|---|---|---|
| Zero config: starter only, repositories get the soft-delete base class | ✅ | ✅ | ✅ (via `spring.factories`) | ✅ |
| Delete hides the row from `findAll` / derived queries outside a transaction | ✅ | ✅ | ✅ | ✅ |
| `SoftDelete.withTrashed` / `onlyTrashed` on derived queries | ✅ | ✅ | – | ✅ |
| Re-create the same unique value after delete (MySQL unique index) | ✅ terminal serial, merchant id | ✅ `unique_id`, `client_id` | ✅ terminal id | ✅ account number |
| Restore refused while the value is taken again | ✅ | ✅ | – | ✅ |
| Restore after the replacement is removed | | | ✅ | |
| REVIVE on a composite key (`merchant_terminal_id`, `currency_code` length 3) | ✅ same id, version bumped, new limits | | | |
| `em.remove` with JPA `cascade = ALL` → whole tree soft-deleted | ✅ | | | |
| Derived `deleteBy…` → soft delete | | | | ✅ |
| `deleteAllInBatch` → soft delete | | ✅ | | |
| Parent delete cascades to soft children (same `deleted_at`), restore brings them back | ✅ 3 levels | | | ✅ |
| `deleted_by` from the app's `AuditorAware` | ✅ | | | |
| Per-table switch off (`pwbt_source`): permanent delete | ✅ | | | |
| …with an active soft child: refused by the database FK, nothing deleted | ✅ | | | |
| …with only trashed children: those are removed with it | ✅ | | | |
| Purge: per-table retention (90d / 30d), dry run, paging (batch 2), whole tree | ✅ | ✅ | | ✅ |
| Actuator `/actuator/softdelete` | ✅ | | | ✅ |
| Startup check on MySQL metadata (`ddl-auto=none`, column missing → refuses to start) | ✅ | | | |
| App with JPA auto-configuration excluded starts with the starter present | | ✅ | | |

## Findings that affect integration later

1. **Composite keys with short columns need REVIVE.** `merchant_terminal_currency_limits` is unique on
   `(merchant_terminal_id, currency_code)` with `currency_code` length 3: a tombstone cannot fit, and the
   FK part is not a string. The harness marks it `@SoftDeleteRecreate(REVIVE)`; re-adding NGN for a terminal
   then reuses the deleted row.
2. **coralpay's `host_configuration.deleted` boolean** maps to this library's `deleted_at`; the hand-written
   `findByTerminalIdAndDeleted(.., false)` becomes `findByTerminalId(..)`. A data migration
   (`deleted = 1` → `deleted_at = <some time>`) is needed at integration.
3. **Liquibase-managed schemas (`ddl-auto: none`)** need a changeset adding `deleted_at DATETIME(6) NULL`
   (plus `deleted_by` where `SoftDeletableAuditedEntity` is used) per table; the startup check names any
   table that is missing it.
4. **Switched-off parents with active soft children** still fail on the foreign key, as they would without
   the library (SAFE never deletes active rows). Declare `CASCADE` or `DETACH` where that is wanted.
