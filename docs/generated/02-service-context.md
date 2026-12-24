# Service context

## Service Boundary & Responsibilities
The first slice owns account authentication, bounded sessions and owner-scoped
vault metadata. The web client is not an authorization boundary: backend checks
must enforce ownership. PostgreSQL is the shared durable state boundary.
This describes approved design; [evidence](13-documentation-validation-and-coverage.md)
distinguishes observed files from verified behavior.

## Upstream Callers
A browser-based owner client calls the versioned HTTP JSON API under `/api/v1`.
Production requires HTTPS and Secure cookies. Loopback HTTP is a development-only
exception. No forwarded headers are trusted; deployment proxy design must
preserve the intended client-address/throttling semantics.

## Downstream Dependencies
| Stable ID | Dependency | Purpose / failure impact |
| --- | --- | --- |
| DEP-POSTGRES | PostgreSQL | Accounts, vaults, sessions, idempotency and shared throttles; unavailable DB means protected operations cannot safely succeed |
| DEP-JAVA | Maintained Java 17 | Backend runtime; local 17.0.11 is not an acceptable production patch baseline |
| DEP-NODE | Node 24.24.0 | Frontend build/development tooling, not a database or identity provider |

No object store, mail/SMS service, payment provider or release worker is part of
this slice. Email addresses are unverified; there is no verification provider.

## Capability-to-Backend Mapping
| Capability | Logical data touched |
| --- | --- |
| CAP-REGISTER | Account and registration throttle |
| CAP-SESSION | Account password hash, session and login throttle |
| CAP-VAULT-CREATE | Owner/account serialization boundary, vault, idempotency identity |
| CAP-VAULT-READ | Owner-scoped vault index and session |

Logical entities are not claims about final SQL table names; see
[entity catalog](15-entity-attribute-catalog.md).

## Ownership & Team
Backend contributor owns `backend/` and the authoritative `backend/openapi.yaml`.
Frontend contributor owns `frontend/`. Integration owner owns root setup,
Compose and CI. Production service owner/on-call is **unassigned** and a release
gap; see [operating rules](ownership-and-operating-rules.md).

## Context Diagrams
```mermaid
flowchart LR
    Owner["Account owner"] --> Browser["Web client"]
    Browser -->|Versioned HTTP API| Backend["Account and metadata service"]
    Backend -->|Transactional state| Database["PostgreSQL"]
```
All private-data access passes through the backend. This diagram intentionally
omits future content storage, nominees, encryption and handover components.
