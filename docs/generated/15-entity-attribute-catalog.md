# Entity and attribute catalog

These are **approved logical entities**. The initial Flyway migration has now
been inspected; runtime use and test execution remain pending.
All persist in DEP-POSTGRES.
Compatibility sensitivity is high for public identifiers, email normalization,
owner relationships, idempotency identity and cursor ordering.

| Entity / purpose | Logic-bearing attributes (logical types) | Rules | Capability / API family | Classification / lifecycle |
| --- | --- | --- | --- | --- |
| Account — identity | id: UUID; email: normalized string; passwordHash: encoded PBKDF2 value | RULE-ACCOUNT-001, RULE-OWNER-001 | CAP-REGISTER, CAP-SESSION; auth | Email confidential, hash restricted; created at registration, no delete/reset API in slice |
| Session — access | opaque session identifier; account reference; created/last-active times: instants; expiry state | RULE-AUTH-001, RULE-CSRF-001 | CAP-SESSION; auth and protected vault APIs | Restricted authentication state; anonymous/authenticated state as implemented, then expired/invalidated |
| Vault — metadata organization | id: identifier; owner: account reference; name: trimmed string; createdAt: instant | RULE-VAULT-001, RULE-OWNER-001, RULE-PAGE-001 | CAP-VAULT-CREATE, CAP-VAULT-READ; vaults | Confidential; created then read; no update/delete/content lifecycle |
| Idempotency identity — duplicate prevention | owner reference; key: UUID; original payload identity; original result linkage | RULE-IDEMPOTENCY-001 | CAP-VAULT-CREATE; POST vaults | Confidential; permanent lifetime association; physical representation may be on vault row |
| Auth throttle — shared abuse control | actual remote IP identity; operation; window boundary; count | RULE-THROTTLE-001 | CAP-REGISTER, CAP-SESSION; registration/login | Confidential personal/operational data; bounded-window decisions; cleanup policy needs evidence |

## Important relationships and constraints
- Observed migration: `accounts`, `vaults`, `auth_throttle`, `spring_session`,
  `spring_session_attributes`; account creation timestamp is not stored.
- Idempotency identity is represented by `vaults.creation_key`, not a separate
  table. Throttle uses `subject_hash`, operation, window/count and expiry.
- Account owns vaults; no nominee relationship exists in this slice.
- Owner plus idempotency key is unique; scope is not global across accounts.
- Listing requires an owner-leading `(owner, created_at, id)` index.
- Password plaintext is transient input only, never a stored entity attribute.
- Vault name can itself disclose sensitive context; “metadata-only” does not mean public.

## Data diagram
```mermaid
erDiagram
    Account ||--o{ Vault : owns
    Account ||--o{ Session : authenticates
    Vault ||--|| IdempotencyIdentity : deduplicates
```
Logical relationships only: this does not assert separate idempotency tables,
specific primary-key types or migration names.

See [controls](08-data-classification-and-controls.md), [lifecycle](12-data-lifecycle.md)
and [machine entities](machine/entity-catalog.yaml).
