# SLOs, alerts and observability

No numerical service-level objective, dashboard or deployed alert is yet verified.
The 30-minute/8-hour session limits and IO timeouts are correctness/resource
constraints, **not availability or latency SLOs**.

## Required signals and actionable ownership
| Signal | Why it matters | Action / runbook |
| --- | --- | --- |
| Auth success/failure/throttled counts by operation | Abuse or widespread login failure | Auth/proxy triage |
| CSRF rejection and session expiry/invalidation counts | Broken client token lifecycle or expired sessions | Session/CSRF triage |
| Owner vault create/replay/conflict/cap outcomes | Duplicate risk and capacity boundary behavior | Uncertain create investigation |
| DB acquisition/query/lock timeout and pool utilization | Saturation, contention or outage | Database recovery |
| Session/throttle cleanup last success, rows/batch, age of expired rows | Disabled/unbounded cleanup and growth | Cleanup escalation |
| Safe 5xx count and operation latency | Service failures | Correlation-based triage |
| Backup age and restore exercise outcome | Recoverability | Isolated restore procedure |

See [operations runbook](06-operations-runbook.md). Service owner must select
thresholds, windows, paging routes and review cadence before launch.

## Telemetry hygiene
Use bounded operation labels, status and correlation ID in structured events.
Do not use email, vault name, session ID, idempotency key or IP as metric labels.
Do not log request/response bodies, credentials, cookies or CSRF values.
No metrics/admin endpoint path is asserted until verified in code.

## Pending acceptance evidence
Demonstrate correlation propagation across filter/controller/database failures,
redaction, bounded cardinality, synthetic alert exercise and incident routing.
No test or production monitoring pass is claimed.
