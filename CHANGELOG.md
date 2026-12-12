# Changelog

## 2.0.0

### Upgrading

- **New artifacts.** Use `spring-boot3-softdelete-starter` (Boot 3) or `spring-boot2-softdelete-starter`
  (Boot 2.6/2.7). The 1.x coordinate `spring-boot-softdelete` relocates to the Boot 3 starter.
- **`@EnableJpaRepositories(repositoryFactoryBeanClass = SoftDeleteRepositoryFactoryBean.class)` is no longer
  needed.** Keeping it still works.
- **Column name settings now take effect.** In 1.x `@SoftDeleteColumn` and `softdelete.column-name` were
  ignored and `deleted_at` was always used. If you set either, your deleted rows are in `deleted_at`; the
  startup check refuses to start and prints the `UPDATE` that copies them across.
- **Every delete path soft-deletes now**, including derived `deleteBy…`, `deleteAllInBatch`, `em.remove`,
  `cascade = REMOVE` and orphan removal. Use `forceDelete` for permanent deletes.
- **Related soft-deletable children are soft-deleted with their parent** (default action `SAFE`). Set
  `softdelete.relations.default-action=NONE` for 1.x behaviour.
- `SoftDeleteFilterAspect` is gone; the filter is set when each EntityManager is created.

### Added

- Spring Boot 2.6/2.7 support (Java 8, `javax.persistence`, Hibernate 5.6) next to Boot 3.x (Hibernate 6.x).
- Re-create after delete: `@SoftDeleteUnique` with `FREE_UNIQUE` (tombstoned values) or `REVIVE`.
- Purge with retention per table: scheduler, dry run, lock hook, `purgeTrashedOlderThan`.
- Per-table switch: `softdelete.tables.<table>.enabled`.
- Relation actions `SAFE`, `CASCADE`, `RESTRICT`, `DETACH`, `NONE` and an orphan report.
- `SoftDelete.withTrashed(..)` / `onlyTrashed(..)` for any query.
- `SoftDeletableAuditedEntity` (`deleted_by`), events, `/actuator/softdelete`, startup column check.
- Repository: `softDeleteAllById`, `restoreAllById`, `restoreAllTrashed`, `findAllTrashed(Pageable)`,
  `countTrashedOlderThan`, `purgeTrashedOlderThan`.

### Fixed

- Derived queries and `@Query` JPQL returned deleted rows when called outside a transaction.
- `@SoftDeleteColumn` and `softdelete.column-name` had no effect.
- `softDeleteById` and the query scopes re-enabled the filter even when the caller had disabled it.
- `findById` (used for soft-delete filtering) ignored `@Lock`, `@EntityGraph` and query hints declared on it.

### Internal

- Multi-module build (`softdelete-core`, `softdelete-spring-boot2`, `softdelete-spring-boot3`, starters),
  mirror check, CI on JDK 17 and 21, Boot 3.5 profile, Docker MySQL validation harness (`validation/`).
- Release profile: GPG signing uses loopback pinentry (plugin 3.2.7) and publishing uses
  central-publishing-maven-plugin 0.11.0, matching the SigNoz starter.
