# Spring Boot Soft Delete

> **[Full Documentation](https://rylxes.com/docs/spring-boot-soft-delete)** — Complete usage guide, configuration reference, and API docs.

**Laravel-style soft deletes for Spring Data JPA** — Spring Boot 2 and 3, any database, no configuration.

[![Java 8+](https://img.shields.io/badge/java-8%2B-blue)](https://openjdk.org)
[![Spring Boot 2.6+ / 3.x](https://img.shields.io/badge/spring--boot-2.6%2B%20%7C%203.x-green)](https://spring.io/projects/spring-boot)
[![License: MIT](https://img.shields.io/badge/license-MIT-yellow)](LICENSE)

`delete()` sets `deleted_at` instead of removing the row, and every query — `findAll`, derived
`findByEmail`, `@Query` JPQL, collections — leaves deleted rows out. Restore them, purge them after a
retention period, re-create records with the same unique values, and keep related tables consistent.

## Quick start

### 1. Add the starter

| Spring Boot | Dependency |
|---|---|
| 3.x (`jakarta.persistence`) | `io.github.rylxes:spring-boot3-softdelete-starter:2.0.0` |
| 2.6 / 2.7 (`javax.persistence`) | `io.github.rylxes:spring-boot2-softdelete-starter:2.0.0` |

```xml
<dependency>
    <groupId>io.github.rylxes</groupId>
    <artifactId>spring-boot3-softdelete-starter</artifactId>
    <version>2.0.0</version>
</dependency>
```

### 2. Extend the base entity and repository

```java
@Entity
public class Post extends SoftDeletableEntity {      // adds deleted_at
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @SoftDeleteUnique                                // optional: lets "slug" be reused after delete
    @Column(unique = true)
    private String slug;
}

public interface PostRepository extends SoftDeleteRepository<Post, Long> {
    Optional<Post> findBySlug(String slug);          // excludes deleted rows automatically
}
```

No `@EnableJpaRepositories(repositoryFactoryBeanClass = …)` and no `@EnableScheduling` needed. Your schema
needs a nullable `deleted_at` timestamp column on each soft-deletable table.

### 3. Use it

```java
posts.delete(post);                     // soft delete (also em.remove, deleteBy…, cascade REMOVE)
posts.restore(post);                    // undo, with the children deleted alongside it
posts.forceDelete(post);                // permanent

posts.findAll();                        // active only
posts.findAllTrashed();                 // deleted only
SoftDelete.withTrashed(() -> posts.findBySlug("hello"));   // any query, deleted rows included
SoftDelete.onlyTrashed(() -> posts.findBySlug("hello"));

posts.save(new Post("hello"));          // fine even if a deleted post had slug "hello"
posts.purgeTrashedOlderThan("6M");      // permanently remove rows deleted more than 6 months ago
```

## Features

| | |
|---|---|
| **Every delete path** | `delete`, `deleteById`, `deleteAll*`, `deleteAllInBatch`, derived `deleteBy…`, `em.remove`, JPA `cascade = REMOVE` and orphan removal all soft-delete |
| **Every query** | Filter on every EntityManager (Boot's and your own), inside and outside transactions, with Open Session in View; collections too, including many-to-many |
| **Re-create after delete** | Unique values are freed on delete, or the old row is revived — [docs/RECREATE.md](docs/RECREATE.md) |
| **Purge** | Scheduled or on demand, retention per table (`90d`, `6M`, `1y`, `never`) — [docs/PURGE.md](docs/PURGE.md) |
| **Per-table switch** | `softdelete.tables.audit_log.enabled=false` makes that table's deletes permanent |
| **Related tables** | Cascade, restrict, detach or leave children; safe default that never orphans or loses data — [docs/RELATIONS.md](docs/RELATIONS.md) |
| **Deleted by** | `SoftDeletableAuditedEntity` records who deleted the row (from `AuditorAware` / Spring Security) |
| **Events** | `EntitySoftDeletedEvent`, `EntityRestoredEvent`, `EntityRevivedEvent`, `EntityForceDeletedEvent`, `TrashPurgedEvent` |
| **Actuator** | `GET /actuator/softdelete`: deleted counts, purge-eligible counts, orphan report |
| **Startup check** | Refuses to start if a table lacks its soft-delete column |

All settings: [docs/CONFIGURATION.md](docs/CONFIGURATION.md). Upgrading from 1.x: [CHANGELOG.md](CHANGELOG.md).

## Repository API

| Method | Description | Laravel |
|---|---|---|
| `softDelete(e)`, `softDeleteById(id)`, `softDeleteAllById(ids)` | Soft delete; refused if the table is switched off | `$model->delete()` |
| `restore(e)`, `restoreById(id)`, `restoreAllById(ids)`, `restoreAllTrashed()` | Restore | `$model->restore()` |
| `forceDelete(e)`, `forceDeleteById(id)` | Permanent delete | `$model->forceDelete()` |
| `findAllWithTrashed()`, `findByIdWithTrashed(id)`, `countWithTrashed()` | Include deleted | `withTrashed()` |
| `findAllTrashed()`, `findAllTrashed(pageable)`, `countTrashed()` | Only deleted | `onlyTrashed()` |
| `countTrashedOlderThan("90d")`, `purgeTrashedOlderThan("90d")` | Purge | `prunable` |
| `entity.isDeleted()` | Is it soft-deleted? | `$model->trashed()` |

## Limits

- `em.find` / `getReferenceById` and to-one associations (`order.getCustomer()`) can still load a deleted
  row; use `findById` (filtered) or check `isDeleted()`.
- Hand-written bulk JPQL/SQL `DELETE` statements are permanent.
- Re-create (REVIVE) applies to `save()` through the repository, not `em.persist`.
- Purge, orphan report and Actuator cover the primary persistence unit (filtering and soft deletes cover all).
- `orphanRemoval` replacing a child with the same unique value needs a `flush()` in between (IDENTITY ids).

## Requirements

Java 8+ (Boot 2) or 17+ (Boot 3), Spring Boot 2.6+ or 3.x, Spring Data JPA with Hibernate.

## License

MIT
