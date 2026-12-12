# Soft Delete 2.0 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Turn `spring-boot-softdelete` 1.0.0 into a zero-config library for Boot 2.7 and Boot 3.x with recreate-after-delete, purge, per-table switches, orphan-safe relations, query scopes, events and an Actuator endpoint.

**Architecture:** Java 8 `softdelete-core` holds everything that touches no JPA type (annotations, properties, registry of per-entity policies, retention parser, tombstone codec, events, exceptions, hard-delete scope). Two mirrored Boot modules hold the JPA/Hibernate code: a Hibernate `Integrator` reads the boot metadata, resolves each soft-deletable entity's column/policy into the registry, adds the filters with the resolved column, and wraps the `DELETE` event listener so every ORM delete path goes through one `SoftDeleteEngine`. Repositories, purge, scopes, orphan scan and Actuator all call the engine.

**Tech Stack:** Maven multi-module; Boot 2.7.18 / Hibernate 5.6 / javax (Java 8); Boot 3.2.5 / Hibernate 6.4 / jakarta (Java 17), Boot 3.5.x / Hibernate 6.6 in a profile; H2; JUnit 5 + AssertJ.

**Spec:** `docs/superpowers/specs/2026-12-12-softdelete-boot2-boot3-design.md`

## Global Constraints

- groupId `io.github.rylxes`, version `2.0.0`; artifacts `softdelete-core`, `softdelete-spring-boot2`, `softdelete-spring-boot3`, `spring-boot2-softdelete-starter`, `spring-boot3-softdelete-starter`; old `spring-boot-softdelete` = relocation POM → `spring-boot3-softdelete-starter`.
- Package `com.github.rylxes.softdelete` (sub-packages `.config`, `.purge`, `.relation`, `.actuator`, `.event`, `.support`).
- Java 8 source in core and **both** Boot modules' code style (no `var`, `List.of`, records, text blocks, switch expressions) so the Boot 2 copy is a mechanical `jakarta.`→`javax.` port; Boot 3 module compiles at 17.
- Boot 2 and Boot 3 sources/tests mirror each other; `scripts/check-mirror.sh` diffs them ignoring `javax`/`jakarta` and the listed Hibernate-SPI files, and runs in CI.
- Every `@Bean` `@ConditionalOnMissingBean`; features gated by `softdelete.<feature>.enabled`; optional deps (Actuator, Spring Security, Spring Data auditing) via string-form `@ConditionalOnClass`.
- Defaults: `softdelete.column-name=deleted_at`, `softdelete.default-enabled=true`, `softdelete.recreate.strategy=FREE_UNIQUE`, `softdelete.recreate.tombstone-separator=~del~`, `softdelete.purge.enabled=false`, `softdelete.purge.retention=365d`, `softdelete.purge.cron=0 0 3 * * *`, `softdelete.purge.zone=UTC`, `softdelete.purge.batch-size=500`, `softdelete.purge.dry-run=false`, `softdelete.relations.default-action=SAFE`, `softdelete.startup-check.enabled=true`, `softdelete.actuator.enabled=true`.
- Filter names: `softDeleteFilter` (`<col> IS NULL`), `softDeleteOnlyTrashedFilter` (`<col> IS NOT NULL`).
- Nothing publishes, pushes or writes user data at startup.

## Review Focus

1. A derived query (`findByEmail`) called **outside** any transaction must not return a trashed row — pinned in Task 3 (`derivedQuery_outsideTransaction_excludesTrashed`).
2. Deleting an entity that is already trashed must be a no-op (no new timestamp, no double tombstone) — Task 4 (`softDelete_alreadyTrashed_isNoOp`).
3. A unique value close to the column length must fail cleanly before writing anything — Task 4 (`tombstone_overflow_throws_andLeavesRowActive`).
4. A purge run where one row fails on an FK must still purge the rest — Task 6 (`purge_fkFailureOnOneRow_continuesWithOthers`).
5. Restoring a parent must not restore a child that was deleted earlier on its own — Task 5 (`restoreParent_leavesEarlierDeletedChildTrashed`).

---

## File map (Boot 3 module; Boot 2 identical paths under `softdelete-spring-boot2`)

| File | Responsibility |
|---|---|
| core `SoftDeletable`, `SoftDeleteColumn`, `SoftDeleteUnique`, `SoftDeleteRecreate`, `RecreateStrategy`, `SoftDeleteRetention`, `OnSoftDelete`, `RelationAction` | public annotations/contracts |
| core `config/SoftDeleteProperties` | all `softdelete.*` properties incl. `tables.<name>` and `relations.<Entity>.<field>` maps |
| core `support/RetentionPeriod` | parse `90d`/`2w`/`6M`/`1y`/`never`/ISO; `Instant cutoff(Instant now, ZoneId)` |
| core `support/Tombstone` | `String apply(String v, Instant at, String sep)`, `String strip(String v, String sep)`, `boolean isTombstoned(...)` |
| core `support/HardDeleteScope` | thread-local bypass: `static <T> T run(Supplier<T>)`, `static boolean active()` |
| core `support/SoftDeleteRegistry`, `EntityPolicy`, `RelationPolicy` | resolved per-entity / per-relation policy, filled by the integrator |
| core `event/*`, `SoftDelete*Exception`, `SoftDeleteActorProvider`, `purge/SoftDeletePurgeLock`, `purge/PurgeResult` | events, errors, hooks |
| boot `SoftDeletableEntity`, `SoftDeletableAuditedEntity` | mapped superclasses with `@FilterDef`s |
| boot `support/SoftDeleteIntegrator` | metadata → registry, column rename, filters on entities + collections, delete-listener wrap |
| boot `support/SoftDeleteDeleteEventListener` | routes ORM deletes to the engine (Hibernate-version specific) |
| boot `support/SoftDeleteEngine` | softDelete / restore / forceDelete / revive / tombstone / relations / events |
| boot `SoftDeleteRepository`, `SoftDeleteRepositoryImpl`, `SoftDeleteRepositoryFactoryBean` | repository API |
| boot `SoftDelete` | static `withTrashed` / `onlyTrashed` scopes |
| boot `purge/SoftDeletePurger`, `purge/SoftDeletePurgeScheduler`, `support/SoftDeleteMaintenance` | purge + backfill |
| boot `relation/SoftDeleteOrphanScanner`, `support/SoftDeleteStartupChecker` | orphan report, startup validation |
| boot `actuator/SoftDeleteEndpoint` | `/actuator/softdelete` |
| boot `config/SoftDeleteAutoConfiguration` (+ `SoftDeleteActuatorAutoConfiguration`) | wiring |

---

### Task 1: Multi-module skeleton, core module, 1.0.0 tests green on Boot 3

**Files:** root `pom.xml` (parent, modules, profiles `boot35`, `release`), `softdelete-core/**`, `softdelete-spring-boot3/**` (move existing `src/main` + `src/test`), `softdelete-spring-boot2/pom.xml`, starter POMs, `spring-boot-softdelete-relocation/pom.xml`, `.github/workflows/ci.yml`, `AGENTS.md`, `scripts/check-mirror.sh`.

**Produces:** core types listed in the file map (`RetentionPeriod`, `Tombstone`, `HardDeleteScope`, `SoftDeleteRegistry`, properties, annotations, events, exceptions).

- [ ] Write core unit tests: `RetentionPeriodTest` (`"90d"`→90 days, `"2w"`, `"6M"` from 2026-12-12T00:00Z → 2026-06-12T00:00Z, `"1y"`, `"P1Y6M"`, `"PT12H"`, `"never"` → `isNever()`, `"abc"` → `IllegalArgumentException` naming the value); `TombstoneTest` (`apply("ada@x.com", Instant.ofEpochMilli(1702000000000L), "~del~")` = `"ada@x.com~del~" + Long.toString(1702000000000L, 36)`; `strip` round-trips; `strip` of untombstoned value returns it unchanged; value containing the separator earlier strips only the last suffix).
- [ ] Implement core; `mvn -pl softdelete-core test` passes.
- [ ] Move 1.0.0 code into `softdelete-spring-boot3`, depend on core; `mvn -pl softdelete-spring-boot3 -am test` → 15 tests pass.

### Task 2: Integrator — resolved column, filters, registry (fixes bug 1)

**Produces:** `SoftDeleteIntegrator implements Integrator` (old 3-arg `integrate`, works on 5.6 + 6.x), registered by a `HibernatePropertiesCustomizer` under `hibernate.integrator_provider`; fills `SoftDeleteRegistry` with `EntityPolicy{Class type; String entityName; String table; String column; boolean enabled; RetentionPeriod retention; RecreateStrategy strategy; List<Field> uniqueFields; int[] uniqueLengths}`.

- [ ] Tests (`ColumnNameTest`): entity `@SoftDeleteColumn("removed_at")` → table has `removed_at`, a trashed row is excluded from `findAll`; with `softdelete.column-name=gone_at` a plain entity uses `gone_at`; `@SoftDeleteColumn` beats the property.
- [ ] Remove `@Filter` from `SoftDeletableEntity`; keep both `@FilterDef`s; integrator renames the `deletedAt` property column and `addFilter`s with the resolved column on every soft-deletable `PersistentClass`, and on every one-to-many collection whose element is soft-deletable.
- [ ] Startup fails with `SoftDeleteConfigurationException` when: switch-on of an entity without the column; `@SoftDeleteUnique` on a non-String field with FREE_UNIQUE; unknown `tables.<key>` only WARNs.

### Task 3: Zero-config + filter on every EntityManager (fixes bugs 2, 3, 4)

- [ ] Tests: test app **without** `@EnableJpaRepositories(repositoryFactoryBeanClass=…)` → `softDelete` works; `derivedQuery_outsideTransaction_excludesTrashed`; `jpqlQuery_excludesTrashed`; 1.0.0-style app with the factory bean still works.
- [ ] `SoftDeleteRepositoryBaseClassPostProcessor` (BeanPostProcessor, `postProcessBeforeInitialization`): for `JpaRepositoryFactoryBean` whose `getObjectType()` is assignable to `SoftDeleteRepository` → `setRepositoryBaseClass(SoftDeleteRepositoryImpl.class)`.
- [ ] `SoftDeleteEntityManagerFactoryPostProcessor`: on `AbstractEntityManagerFactoryBean`, `setEntityManagerInitializer(em -> enable softDeleteFilter)` (exists in Spring 5.3.31 and 6.1); filter toggles in the repository save/restore prior state instead of forcing on. Delete the AOP aspect.

### Task 4: Engine + delete interception + recreate strategies

**Produces:** `SoftDeleteEngine` methods `void softDelete(Object)`, `void restore(Object)`, `void forceDelete(Object)`, `<T> T saveOrRevive(T, JpaEntityInformation)`; `SoftDeleteDeleteEventListener`.

- [ ] Tests: `em.remove`, `deleteByName` (derived), `deleteAllInBatch`, `cascade=REMOVE` child → all soft; `softDelete_alreadyTrashed_isNoOp`; FREE_UNIQUE: delete `ada@x.com` then save new `ada@x.com` succeeds and old row holds tombstone; restore strips; restore with active clash → `SoftDeleteRestoreConflictException`, row stays trashed; `tombstone_overflow_throws_andLeavesRowActive` (`@Column(length=12)`, value 10 chars); REVIVE: save new with same email returns entity with old id, `deletedAt==null`, new name copied, `EntityRevivedEvent` fired; REVIVE matches a tombstoned row too; switched-off table: `delete` hard-deletes, `softDelete` throws `SoftDeleteDisabledException`, previously trashed row stays hidden and restorable; `deletedBy` set from `SoftDeleteActorProvider` bean and cleared on restore.
- [ ] Engine sets `deletedAt` (same instant for a whole cascade), tombstones, `deletedBy`, publishes events; listener delegates to the original listener when `HardDeleteScope.active()`, entity not soft-deletable, or table switched off.

### Task 5: Relations / orphans

**Produces:** `RelationPolicy{Class parent; Class child; String childFkAttribute; String parentCollectionAttribute; RelationAction action}` in registry; engine applies them on soft delete, restore and hard delete.

- [ ] Tests (Customer soft → Order soft, Customer soft → Note hard, Shop hard → Item soft, explicit `@OnSoftDelete(RESTRICT)`, `DETACH`, `NONE`): SAFE cascades soft child with identical `deletedAt`; `restoreParent_leavesEarlierDeletedChildTrashed`; SAFE leaves hard child, purge of parent postponed while hard child exists; declared CASCADE purge hard-deletes hard child first; RESTRICT throws `SoftDeleteRestrictedException` with active children; DETACH nulls FK; hard parent delete with CASCADE hard-deletes soft children incl. trashed; cycle (self-referencing parent) terminates.

### Task 6: Purge

**Produces:** `SoftDeletePurger.purgeAll(): List<PurgeResult>`, `purge(Class<?>): PurgeResult` (`entity, cutoff, purged, skipped, failed, dryRun`); repo `long purgeTrashedOlderThan(String)`, `long countTrashedOlderThan(String)`; scheduler via own `ThreadPoolTaskScheduler` + `CronTrigger`, only when `purge.enabled`.

- [ ] Tests: only rows older than retention removed; `@SoftDeleteRetention("never")` untouched; per-table `retention` property beats annotation; dry-run deletes nothing and reports count; batches of `batch-size`; `purge_fkFailureOnOneRow_continuesWithOthers`; child retention longer than parent postpones parent; `TrashPurgedEvent` fired; `SoftDeletePurgeLock` bean returning false skips the run; scheduler bean absent when disabled.

### Task 7: Scopes, bulk repo methods, maintenance, startup check

- [ ] Tests: `SoftDelete.withTrashed(() -> repo.findByName("x"))` finds trashed; `onlyTrashed` returns only trashed; previous filter state restored after; `findAllTrashed(Pageable)`, `softDeleteAllById`, `restoreAllById`, `restoreAllTrashed`; `SoftDeleteMaintenance.tombstoneExistingTrash(Class, boolean dryRun)` tombstones untombstoned trash only; startup check fails when resolved column missing in DB (`ddl-auto=none` + pre-created table) and when legacy `deleted_at` holds data but resolved column differs; `startup-check.enabled=false` skips.

### Task 8: Actuator + orphan scanner

- [ ] Tests: `GET /actuator/softdelete` (`management.endpoints.web.exposure.include=softdelete`) returns per entity `trashed`, `purgeEligible`, `retention`, `column`, `recreateStrategy`, `enabled`, and `orphans` per relation (`activeChildrenOfTrashedParent`, `childrenOfMissingParent`); app without Actuator starts.

### Task 9: Boot 2 port + mirror check + Boot 3.5 profile

- [ ] Copy Boot 3 `src` to Boot 2 with `jakarta.`→`javax.`; hand-adapt `SoftDeleteDeleteEventListener` (`onDelete(DeleteEvent, Set)`), anything else that differs; register auto-config in both `spring.factories` and `AutoConfiguration.imports`.
- [ ] `mvn clean verify` green (both modules); `mvn -Pboot35 -pl softdelete-spring-boot3 -am verify` green; `scripts/check-mirror.sh` clean.

### Task 10: Docs

- [ ] README (quick start both Boots, short), `docs/CONFIGURATION.md`, `docs/RECREATE.md`, `docs/PURGE.md`, `docs/RELATIONS.md`, `CHANGELOG.md` (Upgrading/Added/Fixed), update `PUBLISHING.md`, `deploy.sh`.

### Task 11: Docker-DB validation against the owner's app models (owner request, 2026-12-12)

Not an integration: nothing is added to the app repos. A throwaway harness under `validation/` in this repo:

- [ ] `validation/docker-compose.yml` with the DB engine(s) the apps use (from the app survey), on free ports.
- [ ] One small Spring Boot app per target app on **that app's Boot major** (2.7 → boot2 starter, 3.x → boot3 starter), containing copies of 3–6 of its real entities (related pairs + unique business keys), with soft delete applied in the harness copy only.
- [ ] A scenario runner (JUnit against the Docker DB) per harness app covering: filter on findAll/derived/JPQL, recreate (FREE_UNIQUE + REVIVE), per-table off switch, relations (SAFE/CASCADE/RESTRICT/DETACH), purge (retention, never, dry-run, FK failure), scopes, startup check, Actuator.
- [ ] `validation/README.md` + a results table (scenario × app, pass/fail) in `validation/RESULTS.md`.
