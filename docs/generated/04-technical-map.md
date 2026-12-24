# Technical map

Evidence snapshot: 2026-12-24 during parallel implementation. File presence is
not proof of passing tests. [Coverage ledger](13-documentation-validation-and-coverage.md)
tracks this distinction.

## Package & Component Structure
- `backend/`: Maven module; `app.digitallegacy.Application` is the observed
  Spring Boot entry point with scheduling enabled.
- `backend/src/main/resources/`: application/dev settings and Flyway migration.
- `frontend/`: observed React/Vite/TypeScript manifest and Vitest tests;
  `App.tsx` owns session states, `AuthForm.tsx` registration/login,
  `Dashboard.tsx` vault list/create/detail/logout, `api.ts` bounded requests and
  CSRF lifecycle, and `validation.ts` form rules.
- Root `scripts/`, `compose.yaml`, `.github/workflows/ci.yml`: parent-owned
  setup, local DB and CI, not application modules.

## Controller / Service / Repository / Client Map
| Area | Observed evidence | Not yet established |
| --- | --- | --- |
| Auth API | `AuthController` → `AccountService` → `AccountRepository` | Backend execution report |
| Vault API | `VaultController` → `VaultService` → `VaultRepository` | Concurrent execution report |
| Request/error boundary | `RequestBoundaryFilter`, `Errors`, `ApiFailure` | Complete filter/error execution evidence |
| Security/config | `RuntimeConfiguration`, `SecurityConfiguration`, `SessionLifetimeFilter`, `AuthThrottleFilter`, `Throttle` | Security/deployment execution report |
| Persistence/cleanup | Flyway V1; `Retention.cleanup` | Cleanup/recovery execution report |
| Frontend | `App`, `AuthForm`, `Dashboard`, `ApiClient` | Real backend/browser integration |
| Tests | `FoundationTest`, `ApiTest`, `InputRulesTest`, `SecurityGuardTest`; frontend three suites | Frontend 74 passed parent-reported; backend results pending |

Do not infer passing backend execution from test names.
[Backend OpenAPI](../../backend/openapi.yaml) is now authoritative and inspected.

## Configuration
Observed `application.yaml` declares:
| Setting | Value / purpose |
| --- | --- |
| DB | `DLS_DB_URL`, `DLS_DB_USERNAME`, `DLS_DB_PASSWORD`; absent defaults empty |
| Throttle key | `DLS_THROTTLE_SECRET`; required 32–256 characters by `RuntimeConfiguration`; shared stable secret, generated independently from DB password |
| Hikari | max 8 / min 1; acquisition 3 s; validation 1 s; initialization 5 s |
| PostgreSQL | connect 3 s, socket 5 s; statement 3 s, lock 2 s, idle transaction 5 s |
| JDBC / transaction | Query 3 s / transaction 5 s |
| Session | 30 min; JDBC schema initialization disabled; standard cleanup cron disabled |
| Flyway | Enabled, connection retries 0 |
| HTTP | Port 8080 default; headers 8 KiB; max threads 32, queued accepts 32, connections 128; connection timeout 5 s |
| Forwarding | `forward-headers-strategy: none` |
| Dev | `application-dev.yaml` binds `127.0.0.1` |

Form/swallow limits are not proof of the required **JSON** 16 KiB enforcement.
Source now shows 8-hour absolute expiry from authenticated-at time, Secure cookies
outside dev, startup credential/budget guards, and `Retention.cleanup` every
60 seconds (initial delay 60 seconds), deleting at most 1,000 expired rows from
each of throttle and session tables per tick. Source observation does not replace
execution evidence.

## Exception & Error Mapping
Approved error envelope: `{status,errorCode,detail,correlationId}`. Configuration
hides default stack traces/messages/binding errors. Custom filter/controller
error mapping and correlation propagation have source files; runtime verification
is still pending. OpenAPI lists safe errors and correlation UUID shape.

## Security Hooks
Required: supported PBKDF2 hashing; authenticated owner predicates; shared
throttle; CSRF bootstrap/rotation; DB sessions; production Secure, HttpOnly,
SameSite=Lax cookies; no forwarded-header trust. Presence of security dependencies
alone does not demonstrate these controls. Observed `RuntimeConfiguration`
uses Spring Security PBKDF2-HMAC-SHA256, 16-byte salt, 600,000 iterations.
`Throttle` uses HMAC-SHA256 over actual remote address with the shared secret.

## Observability
Observed config reduces JDBC/security/pool/container logging to WARN. Metrics,
structured events, correlation handling and dashboards remain to be evidenced.
Never log passwords, cookies, CSRF tokens, vault names or raw throttle secrets.

## Testing Strategy & Guard Rails
Observed Maven Enforcer requires Java `[17,18)`, Maven `[3.9.9,4)`, release
dependencies and upper-bound consistency; H2 is banned. Tests use real embedded
PostgreSQL (`io.zonky.test:embedded-postgres` declared 2.2.3), not H2.
Observed frontend tests cover contract shapes, CSRF rotation, safe errors,
pagination encoding, cancellation, 10-second client timeout and input boundaries.
Parent reports 74 tests/3 suites passed after nine failing RED negative cases,
strict TypeScript/Vite build passed and npm audit returned zero vulnerabilities.
`api.ts` caps response reads at 256 KiB and the UI requests 20 items per page.
Real backend integration and backend concurrency/session/security execution
remain pending. No performance tests are in scope.

The embedded DB binary BOM currently defaults to 14.25.0; `postgres17` profile
selects 17.12.0. This differs from the local Compose PG17 target; a default test
pass alone does not prove PG17 parity.

**Integration discrepancy:** observed POM profile is `dependency-audit`, whereas
root CI invokes `-Psecurity`. Parent/backend must align these; an unknown Maven
profile can leave the intended vulnerability check unexecuted.

## Technical Diagrams
```mermaid
flowchart LR
    UI["React browser client"] --> API["Versioned Spring MVC boundary"]
    API --> Auth["Authentication and owner checks"]
    Auth --> JDBC["Bounded JDBC transactions"]
    JDBC --> PG["PostgreSQL"]
    Flyway["Flyway migrations"] --> PG
```
This is the intended component boundary, not a claim that all final components
have been inspected. See [entities](15-entity-attribute-catalog.md) for data semantics.

## Partial browser evidence and contract tolerance
Parent reports real backend-unavailable 502 produces reconnect UI; login layout
at 390×844 and 1440×1000 had no horizontal overflow with auth/me explicitly mocked
401. The mock was removed. No successful live backend login/vault journey is
claimed. Source client tolerates cursor length 2,048/CSRF token 4,096 whereas
OpenAPI limits both to 256; stricter server bounds remain authoritative and this
client validation looseness is a follow-up, not a server bypass.
