# Validation harness (Docker MySQL)

Checks the library against the data models of the agency-banking services, on each service's own
Spring Boot version, with a real MySQL 8. **Nothing here is wired into those services**: each harness is
a small throwaway Spring Boot app holding copies of a few of the service's entities, with soft delete added
to the copies only.

| Harness | Copies models from | Boot / Hibernate / Java | Starter |
|---|---|---|---|
| `middleware-boot27` | middleware (`middleware-domain`): merchant → terminal → currency limit, PWBT source, unmatched PWBT | 2.7.18 / 5.6 / 17 | boot2 |
| `websocket-boot27` | websocket-service, agencybanking-pwbt-websocket-notification; a notification-style app with JPA excluded | 2.7.18 / 5.6 / 17 | boot2 |
| `coralpay-boot26` | coralpay-proxy `HostConfiguration` | 2.6.4 / 5.6.5 / 8 | boot2 |
| `indulge-boot34` | indulge-account-service `VirtualAccountEntity` (+ a harness-only child) | 3.4.1 / 6.6 / 17 | boot3 |

## Run

```bash
./run.sh            # starts MySQL (port 33071), installs the library to ~/.m2, runs all harnesses
./run.sh --down     # same, then removes the container
```

MySQL runs as container `softdelete-validation-mysql` (image `mysql:8.0`, test-only root password in
`docker-compose.yml`), one schema per harness (`mysql-init/`). Schemas are created by Hibernate
(`ddl-auto=create`) except in the startup-check scenario, which uses `ddl-auto=none`.

Results: [RESULTS.md](RESULTS.md).
