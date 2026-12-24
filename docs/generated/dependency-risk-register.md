# Dependency risk register

Snapshot: 2026-12-24. **Frontend npm audit: parent reports zero vulnerabilities.
Backend and image vulnerability results remain pending.**
Declared versions, lockfile versions and checksum identity are different evidence.
No “CVE clean” or supported-runtime certification is claimed.

## Backend and infrastructure
| Component | Observed version/pin | Risk / mitigation and verification |
| --- | --- | --- |
| Java | Target 17; local reported 17.0.11 | Outdated local patch; use maintained patched 17 for production; CI setup-java selects current 17 patch |
| Maven | Enforcer `[3.9.9,4)` | Verify runtime and enforce release/upper-bound dependencies |
| Spring Boot parent | Declared 4.2.1 | Resolution/support compatibility pending; build plus dependency audit required |
| Boot starters | webmvc, security, validation, jdbc, session-jdbc, flyway, test; parent-managed | Framework attack surface; exact effective versions/tree and audit pending |
| Flyway PostgreSQL / JDBC / Spring Security test | Parent-managed, unresolved in ledger | Migration/driver/security compatibility; inspect resolved tree and integration tests |
| embedded-postgres | 2.2.3, test-only | Native executable supply chain; isolated synthetic DB; verify platform compatibility |
| Embedded PostgreSQL binaries BOM | Default 14.25.0; postgres17 profile 17.12.0 | Default test DB differs from PG17 deployment target; obtain profile-specific verification |
| Maven Enforcer / exec plugin | 3.6.2 / 3.6.3 | Build-time code execution; verify pinned plugin resolution and least-privileged CI |
| OWASP dependency-check | 12.2.0; CVSS threshold 7 | Audit freshness/API availability; optional NVD_API_KEY; OSS Index and Central analyzers disabled in observed POM; profile mismatch blocks reliable gate |
| PostgreSQL image | `postgres:17@sha256:00bac32e99d4924150fa2a55aa5ae7ef0cea493b04f9484af55219ca20152a57` | Parent reports official manifest retrieved Dec 24, updated Dec 22; digest immutability is not a scan; runtime/image audit pending |

## Frontend direct lockfile entries
Source: `frontend/package-lock.json`, lockfileVersion 3, directly inspected.

| Dependency | Locked version | Exposure / verification |
| --- | --- | --- |
| react | 19.3.1 | Browser runtime; safe rendering and npm audit |
| react-dom | 19.3.1 | Browser DOM boundary; no unsafe HTML injection; browser test/audit |
| @testing-library/dom | 10.4.2 | Test-only; npm audit |
| @testing-library/jest-dom | 8.0.0 | Test-only; npm audit |
| @testing-library/react | 16.3.3 | Test-only; npm audit |
| @types/node | 24.19.5 | Build declarations; locked reproducibility |
| @types/react | 19.3.4 | Build declarations; typecheck |
| @types/react-dom | 19.3.0 | Build declarations; typecheck |
| jsdom | 31.3.0 | Test DOM/parser; do not treat synthetic DOM tests as browser proof |
| typescript | 7.1.2 | Build tooling; typecheck/build |
| vite | 8.4.6 | Dev/build server; loopback only, never public production hosting |
| vitest | 5.1.2 | Test runner; npm test/audit |

Transitive versions remain authoritative in the lockfile. Parent reports
`npm audit --audit-level=high` returned zero vulnerabilities on this revision.
This is a point-in-time advisory result, not a guarantee that dependencies are
vulnerability-free or the newest. Full backend resolved tree/audit remains pending.

## CI/tool identity evidence
| Tool | Pin / reported verification |
| --- | --- |
| actions/checkout v6 | `d23441a48e516b6c34aea4fa41551a30e30af803` |
| actions/setup-java v5 | `b6effb05e454b25005698d916606bdc6ffcbf961` |
| actions/setup-node v6 | `249970729cb0ef3589644e2896645e5dc5ba9c38` |
| Node | 24.24.0; parent reports official checksum verification |
| actionlint | 1.7.12; parent reports official checksum verification and local syntax pass |

## Gate and exception policy
CI intends `npm audit --audit-level=high` and Maven dependency-check threshold 7.
An empty report, network failure or unused profile is **not a clean scan**.
Record scanner version, dependency revision, advisory database freshness,
execution time and result. Any exception needs owner, rationale, compensating
control and expiry. No exception or CVE-specific mitigation is asserted here.
