# Authenticated vault foundation — backend

Scope: durable accounts, cookie authentication, shared JDBC sessions, and private
**empty vault metadata**. This does not implement email verification, file/content
storage, encryption, recovery, nominees, release policies, or providers.
The authoritative HTTP contract is [openapi.yaml](openapi.yaml).

## Build and run tests

Java **17** and Maven **3.9.9+ / 3.x** are required (verified with 17.0.11 / 3.9.11).
From this directory:

```powershell
mvn -B -ntp test
mvn -B -ntp clean package
```

Tests start real isolated PostgreSQL processes via test-scoped Zonky; no Docker,
installed PostgreSQL, H2, or mocked repository is used. The first execution
downloads public Maven artifacts and platform binaries. Embedded databases are
ephemeral, on random loopback ports, and closed on completion, including failures.

**Windows environment limitation:** this session's administrative Windows token
causes the published PostgreSQL 17.12 and 16.16 binaries to refuse `initdb`.
The default test binary is explicitly pinned to **14.25.0**, the working Zonky
baseline. PostgreSQL 14 is end-of-life: this is a **test/development-only exception,
not a production recommendation**. Production deployment targets the parent's
PostgreSQL 17 setup. Run the matching supported binary as a non-administrative
user/CI runner before release:

```powershell
mvn -B -ntp -Ppostgres17 clean verify
```

That profile pins 17.12.0. Do not disable PostgreSQL's administrator/root checks.
Do not use the embedded test server or its trust authentication in deployment.

## Local browser smoke: no installed database required

This command starts an isolated real PostgreSQL instance **and** the API.
It generates transient local secrets internally; it does not print credentials.

```powershell
mvn -B -ntp test-compile exec:java "-Dexec.mainClass=app.digitallegacy.DevServer" "-Dexec.classpathScope=test"
```

API: `http://127.0.0.1:8080/api/v1`. The parent's frontend should proxy `/api`
to that address (same-origin browser requests; credentialed cross-origin CORS
is deliberately not enabled). Stop with **Ctrl+C** for application/database
shutdown. Data is lost on stop. The launcher is test-only and excluded from the
production jar. It uses the real system clock, not the integration-test clock.

Optional flags:
- `-Ddls.dev.port=18081`: alternative API port.
- `-Ddls.dev.seconds=120`: stop and clean up automatically after 120 seconds
  (allowed 1..3600; omitted/0 runs until stopped).
- `-Ppostgres17`: use supported PostgreSQL 17 binaries on a compatible,
  non-administrative environment.

## Run the packaged API with an existing database

Supply secrets through your environment/secret manager; never commit them:

| Variable | Required | Meaning |
| --- | --- | --- |
| `DLS_DB_URL` | Yes | `jdbc:postgresql://<host>:<port>/<database>`; production should use verified TLS (`sslmode=verify-full`) |
| `DLS_DB_USERNAME` | Yes | Dedicated database role |
| `DLS_DB_PASSWORD` | Yes | Nonblank database credential |
| `DLS_THROTTLE_SECRET` | Yes | Shared high-entropy HMAC secret, 32..256 characters; identical on all API nodes |
| `PORT` | No | API port, default 8080 |
| `SPRING_PROFILES_ACTIVE` | Local only | `dev` enables loopback-only HTTP cookie exception |
| `NVD_API_KEY` | Audit only | Credential for dependency vulnerability-data retrieval |

For the parent's local Compose setup, use `DLS_DB_URL=jdbc:postgresql://127.0.0.1:5432/digitallegacy`,
`DLS_DB_USERNAME=digitallegacy`, an externally supplied `DLS_DB_PASSWORD`,
and `SPRING_PROFILES_ACTIVE=dev`. Also supply `DLS_THROTTLE_SECRET` (a separate,
high-entropy 32..256-character secret shared by all API nodes). There are no
default secrets and no additional required environment variables.

```powershell
java -jar target/digital-legacy-backend-0.1.0.jar
```

No default database credentials exist. Missing credentials/secrets fail startup.
Production cookies are always Secure even if the immediate backend request is
HTTP; deploy behind trusted TLS termination with a same-origin frontend.
`dev` binds `127.0.0.1`, cannot coexist with `prod`/`production`, and rejects a
public bind address. Never activate it in deployment.
Forwarded headers are explicitly ignored; proxy client-IP support is not included.
Consequently clients behind one reverse proxy share that proxy's auth quota.

## Contract and behavior

All routes use `/api/v1`.

| Method/path | Success | Notes |
| --- | --- | --- |
| `GET /auth/csrf` | 200 `{token,headerName}` | Creates/uses anonymous JDBC session |
| `POST /auth/register` | 201 `{id,email}` | Does **not** log in or verify email |
| `POST /auth/login` | 200 `{id,email}` | Rotates session ID and invalidates CSRF token |
| `GET /auth/me` | 200 `{id,email}` | 401 when unauthenticated/expired |
| `POST /auth/logout` | 204, no body | Revokes shared session; refetch CSRF |
| `POST /vaults` | 201 `{id,name,createdAt}` | Requires UUID `Idempotency-Key`; replay also 201 |
| `GET /vaults?limit=20&cursor=...` | 200 `{items,nextCursor}` | Limit 1..100; cursor 1..256 when present |
| `GET /vaults/{id}` | 200 vault | Foreign/absent IDs have identical 404 semantics |

State changes, **including register/login/logout**, require `X-CSRF-TOKEN` from
the CSRF endpoint and the associated `DLS_SESSION` cookie. Refetch after
login/logout; stale tokens are rejected. Cookie is HttpOnly, SameSite=Lax,
host-only, path `/`, browser-session lifetime. Idle limit is 30 minutes and
absolute authenticated lifetime is 8 hours. Time rules use an injected `Clock`.
All nodes must maintain synchronized clocks; backward time fails closed.

Email is stripped/lowercased, 3..254 characters, unique, unquoted ASCII mailbox
syntax (local part 1..64, domain labels 1..63). Unicode/internationalized email
addresses and quoted local parts are not supported. Passwords are 12..128
Unicode code points, never trimmed/truncated; invalid surrogate sequences are
rejected. Hashing is Spring Security PBKDF2-HMAC-SHA256, 600,000 iterations,
16-byte random salt, 256-bit output. No BCrypt byte-limit truncation.
Hashes are never included in API DTOs or application logs.

Vault names are stripped, nonblank, 1..100 Unicode code points, no controls.
Owner IDs come only from the authenticated principal, never request fields.
Unknown JSON fields and unsupported/duplicate vault query parameters are rejected.

Errors: `{status,errorCode,detail,correlationId}` with safe detail, no raw input,
SQL, stack trace, credentials, or account identifier. Codes:
`VALIDATION_FAILED` 400; `AUTHENTICATION_REQUIRED` / `INVALID_CREDENTIALS` 401;
`CSRF_INVALID` 403; `VAULT_NOT_FOUND` 404; `ACCOUNT_CONFLICT`,
`IDEMPOTENCY_CONFLICT`, `VAULT_LIMIT_REACHED` 409; `PAYLOAD_TOO_LARGE` 413;
`RATE_LIMITED` 429; `DEPENDENCY_UNAVAILABLE` 503; `INTERNAL_ERROR` 500.

## Persistence, concurrency, boundedness, and operations

- Flyway V1 owns `accounts`, `vaults`, `auth_throttle`, `spring_session`, and
  `spring_session_attributes`. No automatic destructive schema initialization.
- Vault creation locks the **owner account row** in a 5-second transaction,
  checks replay **before** quota, and then counts at most 100 owner rows.
  `(owner_id,creation_key)` uniqueness is a database backstop. Same normalized
  name replays exactly the original ID/name/creation time; different name is 409.
  Keys are retained for vault lifetime.
- `(owner_id,created_at,id)` supports ascending keyset pagination. Queries fetch
  only `limit+1` (at most 101) rows. Cursors are bounded base64url metadata, not
  authority: every query still filters by the authenticated owner. Pagination
  is not a multi-request snapshot.
- Authentication throttle is a single atomic PostgreSQL upsert, shared across
  nodes: 10 login attempts/60 seconds, 5 registrations/3600 seconds, per direct
  remote IP. Windows are anchored to the first accepted attempt, not sliding.
  All CSRF-valid attempts count before JSON parsing, including malformed input.
  Raw IP is never stored: HMAC-SHA256 with the shared secret is stored instead.
  Distributed/IP-rotating attacks require additional edge controls.
- Retention runs once/minute, deleting at most 1000 expired throttle rows and
  1000 expired sessions per tick. Monitor backlog; deletion throughput is bounded.
  No local account/session/throttle cache or sticky-session requirement.
- JSON body cap is **16384 bytes**, checked from Content-Length and by reading
  at most 16385 bytes for unknown-length/chunked input. Request buffering is
  bounded; header cap 8 KiB. Tomcat workers 32, connections 128, accept queue 32,
  connection timeout 5 seconds.
- Hikari maximum 8/minimum 1; acquisition 3 seconds, validation 1 second;
  PostgreSQL connect 3 seconds/socket 5 seconds; statements 3 seconds, lock wait
  2 seconds, idle transaction 5 seconds. Spring transactions 5 seconds.
  Config guards reject disabled/oversized budgets and URL overrides.
- No application-level retries of uncertain writes. Clients may replay vault
  creates with their original key; a registration conflict requires login.
- Logs use generated UUID correlation ID, fixed operation name, status outcome,
  and monotonic latency. `X-Correlation-ID` is returned. Request bodies, cookies,
  headers, emails, IPs and credential-bearing exception causes are not logged.
  Configure database/proxy logs separately to prevent PII disclosure.
- Application dependency errors are safe 503 responses. Retention outages log a
  safe fixed outcome. Metrics/dashboard/alert ownership belongs to the parent.
  Monitor 5xx/429 rates, latency, pool waits, disk/DB availability, retention lag.
- Session attributes use Spring Session's JDBC serialization of server-owned
  objects. Restrict database access: anyone able to edit session rows is inside
  the authentication trust boundary. No untrusted uploaded object deserialization.

### Migration/rollback

V1 is additive for a new database. A failed migration prevents startup; backups
and production migration credentials are operator responsibilities. Prefer
rolling back the API binary while **retaining schema and data**. Do not drop
accounts/vaults/sessions as routine rollback. Destructive teardown is only for
disposable environments: drop session attributes, sessions, throttle, vaults,
then accounts and Flyway history after confirming there is no retained data.
There is no retention/delete-account feature in this slice.

## Test evidence and remaining release gates

Initial RED: `FoundationTest` expected 4 schema tables, found 0; actual PostgreSQL
started and shut down. Second RED: 13 HTTP tests failed because API/security
behavior did not exist. GREEN and hardening then executed successfully.

Final backend verification (2026-12-24): `mvn -B -ntp clean package` —
**59 tests, 0 failures, 0 errors, 0 skipped**, no compiler warnings.
The standalone launcher also passed register/login/me/vault-create/list/read/
logout/revoked-access HTTP smoke, then its timed shutdown closed the API and
PostgreSQL successfully. No test/development PostgreSQL process was left running.

| Test file | Evidence |
| --- | --- |
| `FoundationTest` | Fresh real PostgreSQL, actual Flyway migration, shared schema |
| `ApiTest` | HTTP contracts, registration uniqueness, Unicode password authentication, generic failures, CSRF/fixation/cookies, multi-node/restart/logout, fixed-clock idle/absolute expiration, ownership 404, idempotency/quota races, stable keysets, body limits, throttle windows/concurrency/forwarded spoofing, database/session failure envelopes, rollback/uniqueness, actual statement cancellation |
| `InputRulesTest` | Null/empty/malformed inputs; before/at/over email/password/name bounds; Unicode/surrogate handling; canonical UUIDs |
| `SecurityGuardTest` | Fail-closed configuration, production cookie flags, bounded database budgets, layering/forbidden APIs, explicit controller/service coverage mapping, version guards |
| `RequestBoundaryFilterTest` | Safe generic 500 and pre-controller dependency 503; captured logs exclude sensitive URI/exception text and untrusted correlation data |
| `ContractAssertions` | Actual responses checked against every endpoint's OpenAPI schema, required/extra fields, types, bounds, UUID/time formats, status and no-content behavior |

Auth quotas are **not disabled** in tests. Each scenario truncates its isolated
database tables; bulk quota/concurrency scenarios use the real transactional
service to avoid unrelated auth fixture traffic. Throttle-specific tests execute
the actual atomic SQL and exact limits. Concurrency is at most eight workers
with bounded queue/futures. No sleeps or performance/load tests.

Remaining release gates: repeat PostgreSQL 17 integration on a compatible
non-admin runner; complete vulnerability audit; parent frontend/browser
integration and documentation/operational review. This is not a production
security certification or a complete product implementation.

## Approved third-party inventory and risk handoff

Versions are pinned through Boot parent **4.2.1**, explicit test BOM, and plugin
versions. `mvn dependency:tree` provides the full resolved inventory.

| Dependency | Resolved version | Purpose / risk treatment |
| --- | --- | --- |
| Spring Boot starters: webmvc, security, validation, jdbc, session-jdbc, flyway, test | 4.2.1 | Java 17; deny-by-default, bounded servlet/JDBC config; test starter test-only |
| Spring Security (+ test) | 7.2.1 | PBKDF2, CSRF/context storage; behavior and cookie guards |
| Spring Session JDBC | 4.2.0 | Durable sessions; restrict DB writes and retain versioned schema |
| PostgreSQL JDBC | 42.7.15 | Prepared bindings, bounded connect/socket/query waits |
| Flyway core/PostgreSQL | 12.11.0 | Versioned migrations; no destructive auto-initialization |
| HikariCP | 7.1.0 | Bounded pool and acquisition wait |
| Tomcat embedded | 11.0.30 | Bounded headers/connections/threads; same-origin deployment |
| Jackson databind | 3.1.9 | Unknown-field rejection, bounded bodies, separate credential-free DTOs |
| Logback / SnakeYAML | 1.6.8 / 2.7 | No untrusted logging config; contract test uses safe YAML constructor and limits |
| Zonky embedded-postgres | 2.2.3 | Test/dev only; real PostgreSQL cleanup; never packaged |
| Zonky binaries BOM | 14.25.0 default / 17.12.0 profile | **Known EOL test exception** and administrator-token limitation above |
| JUnit / Mockito | 6.1.3 / 5.24.0 | Boot-managed test tooling; no mocked database invariants |
| Maven Enforcer / Exec | 3.6.2 / 3.6.3 | Release/upper-bound/artifact safeguards; local dev launcher |
| OWASP Dependency-Check | 12.2.0 | Optional audit profile, fails on CVSS >=7; no suppressions |

Audit command:

```powershell
mvn -B -ntp -Psecurity verify
```

`security` binds the pinned OWASP plugin to `verify`, failing at CVSS **7.0**
or higher. Plain `mvn test` / `mvn verify` do not download CVE data.
The earlier `dependency-audit` profile remains a compatibility alias.

The audit was actually attempted on 2026-12-24 and **failed** while fetching NVD:
HTTP **429**, incomplete database (`NoDataException`). No clean-vulnerability
result is claimed. Retry with `NVD_API_KEY` or an approved populated NVD mirror/cache.
Public repository/OSS Index analyzers are disabled; source is not uploaded.
Parent CI must enforce this profile before release, not treat its failure as
passing. No vulnerability suppressions were added.
