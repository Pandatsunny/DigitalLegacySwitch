# Runtime flows

## Overview
Approved flows are registration, login/session/logout and owner vault metadata
create/list/get. Implementation is in progress; diagrams express required
behavior, not executed traces. See [coverage](13-documentation-validation-and-coverage.md).
The [backend-owned OpenAPI](../../backend/openapi.yaml) is now present and
authoritative. It was inspected; backend execution evidence remains pending.

## Per-API / Per-Capability Flows
All paths have `/api/v1` prefix.

| Operation | Required order / outcome | Failure and retry guidance |
| --- | --- | --- |
| GET `/auth/csrf` | Obtain `{token,headerName}` before state changes | No hard-coded token/header assumptions; recover explicitly |
| POST `/auth/register` | CSRF → shared registration throttle → validate/normalize → PBKDF2 → unique account insert → 201 `{id,email}` | Not auto-login; email not verified; duplicate race must not create two accounts |
| POST `/auth/login` | CSRF → shared login throttle → credential verification → authenticated DB session → 200 account | Invalid credentials do not authenticate; fetch a fresh CSRF token after success |
| GET `/auth/me` | Validate session including absolute and idle age → 200 account | 401 without valid session |
| POST `/auth/logout` | CSRF → invalidate session → 204 | Refetch anonymous CSRF token; do not report successful logout on transport uncertainty |
| POST `/vaults` | Session/CSRF → UUID key and name validation → owner transaction/replay check → atomic cap/insert → 201 `{id,name,createdAt}` | Same owner/key/payload replays original; changed payload 409; no automatic uncertain-write retry |
| GET `/vaults` | Session → limit/cursor validation → owner keyset query → `{items,nextCursor}` | Default 20, allowed 1–100; never unbounded reads |
| GET `/vaults/{id}` | Session → owner-and-ID lookup → vault metadata | Foreign and missing both 404 |

## Cross-Cutting Runtime Behaviors
- RULE-CSRF-001: all state-changing auth/vault calls require CSRF.
- RULE-IDEMPOTENCY-001: unique `(owner_id, creation_key)` persists with vault;
  no expiring replay window. Replay should be resolved before rejecting a new
  creation at the 100-vault cap. Observed `VaultService.create` locks the account
  row, compares the normalized name, checks replay before quota, then inserts
  under a five-second transaction. Execution remains to be reported.
- RULE-ERROR-001: safe `{status,errorCode,detail,correlationId}` errors; exact
  codes now come from OpenAPI, including `IDEMPOTENCY_CONFLICT`,
  `VAULT_LIMIT_REACHED`, `VAULT_NOT_FOUND` and `DEPENDENCY_UNAVAILABLE`.
- RULE-BOUNDS-001: 16 KiB JSON, bounded pools/query/connection timeouts.
  Database timeout is not proof that a write never committed.
- Shared throttles use the actual remote IP, never forwarded headers.
  PostgreSQL outage must not bypass authentication/throttling.
- No external network provider or circuit breaker is required by this slice.
  No automatic mutation retry loop is permitted.
- Listing is ascending `(createdAt,id)` keyset pagination, not a cross-page
  snapshot. Cursor length is 1–256; unsupported/repeated query parameters are
  rejected. Clients treat the cursor as opaque.
- Names/passwords count Unicode code points; passwords are not trimmed.
  Names reject control characters; email uses normalized unquoted ASCII mailbox
  syntax. Throttle windows count CSRF-valid attempts and anchor to the first
  accepted attempt.

## Runtime Diagrams
```mermaid
sequenceDiagram
    actor Owner
    participant Web
    participant API
    participant DB as PostgreSQL
    Web->>API: GET auth/csrf
    API-->>Web: token and headerName
    Owner->>Web: Email and password
    Web->>API: POST auth/login with CSRF
    API->>DB: Check throttle and credentials
    alt Accepted
        API->>DB: Persist authenticated session
        API-->>Web: 200 account and session cookie
        Web->>API: GET auth/csrf again
    else Rejected or dependency unavailable
        API-->>Web: Safe error, no authenticated access
    end
```
The browser must not retain stale CSRF state after authentication changes.

```mermaid
flowchart TD
    Request["Authenticated create with CSRF and UUID key"] --> Validate["Validate trimmed name"]
    Validate --> Tx["Owner-scoped transaction"]
    Tx --> Replay{"Existing owner and key?"}
    Replay -->|Same payload| Existing["Return original 201 record"]
    Replay -->|Different payload| Conflict["409 without mutation"]
    Replay -->|No| Cap{"Fewer than 100 vaults?"}
    Cap -->|Yes| Insert["Insert unique vault and commit"]
    Cap -->|No| Reject["Safe limit failure"]
```
The observed account-row lock serializes each owner's cap and creation without
a global lock. Concurrency test execution remains pending.

```mermaid
flowchart TD
    Read["Read vault metadata"] --> Session{"Valid session?"}
    Session -->|No| Unauthorized["401"]
    Session -->|Yes| Query["Query by owner and vault ID"]
    Query --> Owned{"Owned record found?"}
    Owned -->|Yes| Metadata["200 metadata"]
    Owned -->|No| Missing["404 for missing or foreign"]
```
This read flow makes the owner boundary visible without exposing record existence.

```mermaid
stateDiagram-v2
    [*] --> Anonymous
    Anonymous --> Authenticated: Successful login
    Authenticated --> Anonymous: Logout
    Authenticated --> Expired: 30 min idle or 8 h absolute
    Expired --> Anonymous: Reauthenticate required
```
Activity may extend idle life but must not extend the absolute lifetime.
