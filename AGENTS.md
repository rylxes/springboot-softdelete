# AGENTS.md

Instructions for AI coding agents working in this repository.

## Project

Laravel-style soft delete for Spring Data JPA, published as `io.github.rylxes:spring-boot2-softdelete-starter`
and `…:spring-boot3-softdelete-starter`.

| Module | Java | Contents |
|---|---|---|
| `softdelete-core` | 8 | No JPA/Hibernate types: annotations, properties, policy resolution, retention, tombstones, events |
| `softdelete-spring-boot2` | 8 | `javax.persistence`, Hibernate 5.6, Boot 2.6/2.7 |
| `softdelete-spring-boot3` | 17 (Java 8 style) | `jakarta.persistence`, Hibernate 6.x, Boot 3.x |
| `*-starter`, `spring-boot-softdelete-relocation` | – | POM-only |

## Commands

```bash
./mvnw clean verify                                   # everything (JDK 17+)
./mvnw -Pboot35 -pl softdelete-spring-boot3 -am verify  # Boot 3.5 / Hibernate 6.6
scripts/check-mirror.sh                               # Boot 2 and 3 modules must mirror
```

`validation/` holds the Docker MySQL harness (see `validation/README.md`); it is not part of the build.

## Rules

1. **Boot 2 and Boot 3 modules mirror each other**, tests included. Write the Boot 3 file, then copy it with
   `jakarta.` → `javax.`. Only `HibernateCompat`, `SoftDeleteDeleteEventListener` and `spring.factories`
   may differ; `scripts/check-mirror.sh` enforces this.
2. **Java 8 style in both Boot modules** (no `var`, `List.of`, records, text blocks, `Optional.isEmpty`) so the
   copy compiles on Java 8. The build uses `--release`, so a newer API fails the Boot 2 compile.
3. **Nothing permanently deletes an active row** unless the user asked (forceDelete, declared CASCADE on a hard
   delete, purge). Default relation action SAFE must keep that true.
4. **Every ORM delete path goes through `SoftDeleteEngine`** (the DELETE listener wraps Hibernate's). Internal
   hard deletes run inside `HardDeleteScope`.
5. Every `@Bean` gets `@ConditionalOnMissingBean`; optional integrations use string-form `@ConditionalOnClass`.
   The app must start with JPA auto-configuration excluded.
6. Bug fixes: confirm the new test fails without the fix.
