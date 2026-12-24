# Dependency catalog

| Dependency | Used by | Contract / source | Operational sensitivity |
| --- | --- | --- | --- |
| DEP-POSTGRES: PostgreSQL 17 | All four capabilities | Root Compose; Flyway V1 migration | Strong consistency for identity, owner isolation, cap, replay, sessions and throttles; do not bypass on outage |
| DEP-JAVA: Java 17 | Backend | `backend/pom.xml`; CI setup-java | Supported patch level required; local 17.0.11 outdated |
| Spring Boot 4.2.1 (declared) | Backend MVC, security, JDBC/session, validation, Flyway | `backend/pom.xml` | Actual resolution/support compatibility pending build evidence |
| PostgreSQL JDBC / Flyway PostgreSQL module | Backend DB access/migration | Boot-managed versions, not yet resolved in this ledger | Query/connect budgets and migration compatibility |
| PBKDF2 implementation | Account credential verification | Observed Spring Security PBKDF2-HMAC-SHA256, 16-byte salt, 600,000 iterations | Hash format and upgrade compatibility; hashing is not E2EE |
| DEP-NODE: Node 24.24.0 / npm 11 | Frontend build/test | `.nvmrc`; package engine bounds | Parent reports checksum-verified local Node; not a vulnerability scan |
| React / React DOM 19.3.1 | Browser UI | Lockfile v3 | Render untrusted names as text; never expose future controls as working |
| Vite 8.4.6 / TypeScript 7.1.2 / Vitest 5.1.2 | Development, build, tests | Lockfile v3 | Loopback dev server; parent reports 74 frontend tests and TS/Vite build pass |

See [risk register](dependency-risk-register.md) for remaining direct dependencies,
pins and scan evidence. Libraries are not independent production services.

## Boundary-to-data mapping
Auth APIs use `accounts`, `auth_throttle`, `spring_session` and session attributes.
Vault APIs use `vaults`, owner/account state, and sessions. These names are
observed in `V1__authenticated_vault_foundation.sql`; owner-scoped queries are
observed in `VaultRepository`. No external HTTP provider or messaging system is
approved in this slice. Embedded test binaries default to PG14.25.0, whereas
`postgres17` selects 17.12.0; obtain PG17 evidence for the Compose PG17 target.

## Operational contract
Root Compose binds PostgreSQL to `127.0.0.1:5432` and uses persistent
`database-data`; it requires `DLS_DB_PASSWORD`. No database credentials are
embedded in docs. Readiness checks do not certify migration compatibility,
backup restoration or end-to-end readiness.
