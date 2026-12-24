# Release readiness and rollback

**Current disposition: not certified production-ready.** Requirements/design/test
plan approval does not substitute for execution evidence.

## Before release
- Reconcile authoritative OpenAPI, frontend and backend.
- Obtain passing unit/API, real-PostgreSQL, concurrency, session/security, contract,
  frontend and browser evidence; no performance tests requested.
- Resolve the `dependency-audit` versus CI `security` profile mismatch.
- Preserve the independently generated, stable shared `DLS_THROTTLE_SECRET`;
  five-setting initialization is now aligned with backend startup requirements.
- Obtain `-Ppostgres17 verify` evidence: default embedded PostgreSQL is 14.25.0,
  not the Compose PG17 target.
- Verify dependency scans actually execute: npm high threshold, Maven CVSS 7;
  no suppression without owner, rationale, mitigation and expiry.
- Use patched supported Java 17; local 17.0.11 is stale.
- Demonstrate Secure production cookies/TLS, fail-closed startup, bounded cleanup
  and safe error handling. Do not deploy with the `dev` profile.
- Assign on-call/security/privacy owners; approve alert thresholds, backup restore,
  retention/deletion and RPO/RTO.
- Record artifact digest, migration version, configuration version and approval.

## Migration and deployment
Observed Flyway V1 creates accounts, vaults, shared throttle and Spring Session
tables with constraints/indexes. Do not edit an applied migration. Future changes
need a new migration; rehearse with representative synthetic data in isolation.
Check locks, statement budgets, privileges and backward compatibility before
rollout. An application startup timeout is not permission to delete migration history.

Use an expand/contract approach for incompatible changes. Authorize only a
bounded rollout and verify auth/owner isolation/replay before widening traffic.
This document does not claim a deployment controller or migration job exists.

## Non-destructive rollback
1. Stop rollout and reduce/hold writes when correctness is uncertain.
2. Preserve DB, Flyway history and safe diagnostic evidence.
3. Check whether the prior binary understands the current schema and session data.
4. Roll back the binary/config only when that compatibility is established;
   otherwise use a reviewed forward fix.
5. Verify login/logout, cross-owner 404, session expiry and idempotency.

**Do not run destructive down migrations, drop tables, erase replay identities,
or use `docker compose down -v` as recovery.** Backup restoration is a separate,
approved incident procedure with explicit data-loss analysis and reconciliation.

## Evidence
Five-setting setup tests and local CI syntax validation are parent-reported passes.
Frontend 74 tests/3 suites, strict TS/Vite build and npm audit (zero reported
vulnerabilities) passed per parent. Partial browser checks cover real unavailable
backend error handling and mocked-401 responsive login, not live auth/vault flow.
Docker/Compose runtime and GitHub workflow executions remain pending.
See [coverage](13-documentation-validation-and-coverage.md).
