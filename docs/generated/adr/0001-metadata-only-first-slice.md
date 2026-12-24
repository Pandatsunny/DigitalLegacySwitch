# ADR 0001 — Metadata-only authenticated first slice

Date: 2026-12-24  
Status: approved implementation scope; verification pending.

## Context
The historical product includes sensitive content, optional E2EE and nominee
release after non-response. Those features require independent protocol,
privacy, legal and release-safety decisions. Implementing their screens without
their controls would misrepresent the service.

## Decision
Deliver email/password registration (unverified email, no auto-login),
login/logout/protected DB-backed sessions, and owner-only metadata vault
create/get/list. Use PostgreSQL transactional constraints, permanent owner-key
idempotency and an atomic 100-vault/account cap. Keep future features disabled.

## Consequences
This establishes a small testable access/data boundary without making promises
about content storage, password vaults, recovery, encryption or inheritance.
DB sessions/throttles support shared-instance correctness but make DB
availability, bounded cleanup and connection budgeting operational concerns.
No measured concurrent throughput is promised.

## Alternatives and reconsideration
Implementing the full legacy workflow now is outside approved scope.
Per-process session/throttle state would not meet shared-state requirements.
Revisit scope only through a new approved design and append-only ADR.

## Evidence
Source: approved first-slice requirements and preserved
[historical design](../../requirements-and-decisions.md).
See [coverage](../13-documentation-validation-and-coverage.md) for implementation proof.
