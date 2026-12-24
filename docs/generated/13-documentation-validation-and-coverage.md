# Documentation validation and coverage

Baseline: 2026-12-24, after approved content review. Documentation structural
validation and documentation-focused quality review completed with explicit
evidence gaps; final acceptance pending. **No production quality-gate pass or
executed backend test result is claimed.**

## Evidence ledger
| Area | Evidence | Status |
| --- | --- | --- |
| Scope/contracts | Approved requirements; backend OpenAPI 3.0.3 now inspected; all 8 operations match machine catalogs | Source/contract observed; backend execution pending |
| Backend | Controllers/services/repositories/security/config/retention source, Flyway V1 and actual test methods inspected | Observed files; execution report not supplied |
| Frontend | 74 tests across 3 suites, strict TypeScript + production Vite build | Parent-reported pass after nine failing RED negative tests and hardening |
| Frontend audit | `npm audit --audit-level=high` | Parent reports zero vulnerabilities; not a universal security clearance |
| Browser availability | Live Vite HTTP 200; genuine backend-unavailable 502 showed reconnect error, not anonymous/empty success | Parent-reported partial browser pass; actual backend not running at report time |
| Browser responsive login | 390×844 and 1440×1000, no horizontal overflow | `/auth/me` explicitly MOCKED 401; mock removed; not live auth integration |
| Setup | Five settings, independently generated 32-byte database and throttle secrets, existing-file preservation | Parent-reported RED→GREEN pass; source inspected; throttle key stays stable across starts |
| CI syntax | Official checksum-verified actionlint 1.7.12; shellcheck/pyflakes excluded | Parent-reported local pass; not workflow execution |
| Compose | Pinned official PostgreSQL 17 manifest, loopback binding, required password | Observed config; runtime untested (Docker unavailable) |
| Backend dependency checks | Maven CVSS 7 intended gate | Result pending; POM/CI profile mismatch identified |
| GitHub CI | No pushed code or workflow execution reported | Pending |
| Archive | Original discussion SHA256 compared after generation | Byte-identical at content checkpoint |

## Traceability / required proof
| Capability/risk | Existing evidence reference | Required remaining evidence |
| --- | --- | --- |
| CAP-REGISTER | FoundationTest schema assertion; frontend validation tests | API bounds, normalized duplicate race, unverified email/no auto-login |
| CAP-SESSION | Frontend API tests describe CSRF login/logout rotation | Backend idle/absolute expiry, fixation, logout, cookie, CSRF and DB persistence |
| CAP-VAULT-CREATE | V1 unique owner-key; frontend request tests | Concurrent same-key replay/conflict and atomic 100-vault cap |
| CAP-VAULT-READ | V1 owner/time/ID index; frontend cursor tests | Cross-owner isolation, missing/foreign 404, page/cursor validation |
| RULE-BOUNDS-001 / RULE-CONFIG-001 | Config limits and empty secret defaults | JSON bound, cancellation/timeout, fail-closed startup, bounded cleanup |
| Browser UX | Partial real-error and mocked-401 responsive checks above; frontend source observed | Successful real registration/login/logout/vault flows and backend cookie/CSRF integration |

Test file references are real observed files, not pass assertions. The backend
schema test method is
`FoundationTest.migrationsCreateAccountVaultAndSharedSessionTables`; frontend
files are `frontend/tests/api.test.ts`, `frontend/tests/validation.test.ts` and
`frontend/tests/App.test.tsx`. Backend `ApiTest`, `InputRulesTest` and
`SecurityGuardTest` method references appear in the [rule inventory](14-rule-inventory.md);
method presence is not evidence of a passing run.

## Critical integration gaps
1. POM declares `dependency-audit`; CI currently invokes `-Psecurity`.
2. Embedded PostgreSQL defaults to 14.25.0; `postgres17` selects 17.12.0.
   Compose uses PG17. Obtain PG17-profile proof rather than infer deployment parity.
3. OpenAPI, concrete component map, source security guards and bounded retention
   are now observed; backend execution and full browser integration remain pending.
4. Configured Boot 4.2.1/Java 17 compatibility and actual dependency resolution
   need a build report; no support assertion based on a version string.
5. Client cursor/token guards allow 2,048/4,096 characters versus OpenAPI 256.
   This is looser client validation, not permission to exceed backend limits.

Resolved since content checkpoint: five-setting initialization now persists a
separate stable throttle secret. README imports it and no longer generates a
per-process replacement. Initial four-setting evidence is superseded, not
misrepresented as the latest test.

## Documentation adequacy (provisional)
| Audience | Coverage | Remaining gap |
| --- | --- | --- |
| Business | Capabilities, rules, future-scope distinction; content review approved | Final sign-off |
| Architecture | Context, dependencies, scale intent | Runtime topology/capacity and owner decisions |
| Developer/operator | Concrete runtime/technical map, controls/runbooks | Backend/runtime/production evidence |
| Machine | Seven artifacts with four capabilities, eight endpoints, eleven rules; YAML and cross-reference checks passed | Maintain as implementation evolves |

## Validation checks executed
- **All 28/28 required files present**; 30 generated files including risk register
  and scope ADR. Governance subset: **14/14**.
- Initial checkpoint checked 96 local links. Current validation checked **101
  local Markdown links and 1 heading fragment before adding this ledger's rule
  link; zero missing targets/anchors**. Final revalidation results follow below.
- Three supplemented historical files retain their full prior text as a prefix.
- Discussion archive SHA256 remains
  `766D2D9EE11316213E6AA16D16218C6DCFEA627B04E92B97F0EBC751C225F88A`.
- No absolute local session paths found in generated docs/root README.
- Scoped `git diff --check` reported no whitespace errors.
- Nine inline Mermaid diagrams plus one standalone graph reviewed for audience,
  scope and GitHub-compatible syntax. No graphical renderer execution claimed.
- All six machine YAML files plus backend OpenAPI parsed with duplicate-key
  rejection using isolated PyYAML 6.0.1 outside the repository. No application
  dependency/configuration changed.
- Four capability IDs, eleven rule IDs, five logical entities, dependency and
  API references checked; all eight operations match OpenAPI exactly.
- All rules have existing test references; backend method references resolve to
  observed source. Passing backend execution remains pending.

## Validation interpretation
Audience separation, architecture views, invariant/operational coverage, ADR
traceability, machine readability and six extraction dimensions are covered.
The main remaining gaps are verification/operations evidence, not missing
required documents. Do not transform a documentation completeness pass into a
security/test pass. Final quality review and sign-off are recorded below.

Final revalidation: **28/28 required files, 30 generated files, 7 YAML documents
including OpenAPI, 102 local links and 1 heading fragment passed**. Capability,
rule, entity, dependency, impact-map and existing-test references passed; eight
operations and the error-code enum match OpenAPI. Archive hash and three
historical prefixes remain intact. All seven PowerShell README code blocks
passed parser syntax checks (not execution); scoped whitespace checks passed.

## Documentation adequacy matrix
| Change area / risk | Required artifacts | Current state | Remaining gap / owner |
| --- | --- | --- | --- |
| Registration and unverified identity | Business/context, rules, auth contract | Goal/actor/trigger/outcome and no-auto-login explicit | Backend executed proof / backend contributor |
| Session, CSRF and owner privacy | Runtime, threat model, controls, rules | Cookie/age/rotation/owner boundaries and real source/test references | Backend security execution and live browser journey |
| Duplicate creates and atomic quota | Runtime, rules, entity catalogs, failures | Owner lock, normalized replay before cap, unique key documented | Concurrency result / backend contributor |
| Bounded listing and resources | Technical map, non-functional rules, machine API catalog | Keyset/index, page/body/query budgets captured | PG17 verification and actual budget execution |
| Local development and supply chain | Root README, dependencies/risk register, release checklist | Five stable settings, safe import, exact lock versions, frontend audit evidence | Backend audit-profile mismatch and resolved-tree report |
| Production operations and rollback | Ownership, runbook, SLOs, lifecycle, release | Non-destructive rollback and pending operator decisions explicit | Named owners, SLOs, alert/restore/retention evidence |
| Full legacy product versus slice | Business/glossary, historical supplements, ADR | Future features clearly unavailable; archive unchanged | Future design remains separately gated |
| Machine impact analysis | Seven machine artifacts | Parsed, stable IDs, contract/test/source references validated | Maintain after contributor changes |

## Invariant check results
Documentation covers versioned compatibility, symmetric bounds/defaults, no
uncertain-write retry, owner isolation, safe errors, transactional replay/cap,
component boundaries and secret handling. Examples contain no credentials or
private runtime/tooling paths. Local URL literals are explicit loopback examples,
not production configuration. No production/test/config edits were made here.
No destructive rollback script is proposed: the safe contract is compatible
binary rollback or reviewed forward migration with data preserved.

### Anti-Pattern Findings
**Anti-pattern scan: 0 findings in documentation changes and README examples.**
This is a documentation-only scope statement, not a whole-codebase security pass.
The approved multi-file baseline is not an accidental cross-code refactor.
Source integration discrepancies are listed above rather than silently “fixed”
outside documentation ownership.

### Socratic-Revealed Risks
**Socratic self-check: 0 new risks surfaced beyond the recorded gaps.**
The 11-question review considered overclaimed backend proof, incorrect private
access guidance, stale contracts, on-call needs, unavailable downstream DB,
unimplemented monitoring, in-flight writes, UTC/clock effects, rollback and
migration irreversibility. Observed session logic invalidates on backward clock
movement; alerting/clock-operation proof remains part of backend/ops validation.

## Regeneration and completeness
Originally only historical design documents existed. Created all 28 required
living artifacts plus a dependency risk register, scope ADR and root quickstart.
Merged current-slice supplements into three existing documents without removing
their original content. During review, corrected stale setup assumptions,
incorporated real source/OpenAPI references, added owner-read failure diagram,
recorded frontend/partial-browser evidence and resolved missing rule/test links.
No required documentation file is missing.

**Confidence: MEDIUM overall.** HIGH confidence in artifact completeness,
archive preservation, YAML/reference checks and explicit scope separation.
Backend execution, live end-to-end integration, PG17 parity, backend audit,
rendered diagrams and production operational controls remain unverified; they
cannot be replaced by prose or by frontend test success.

## Execution trace
| Step | Status | Output |
| --- | --- | --- |
| 1 ASSESS | Completed; plan approved | Complete artifact plan and preservation baseline |
| 2 BUSINESS VIEWS | Completed | Capabilities/context/glossary/impact/rules/entities |
| 3 RUNTIME/TECHNICAL | Completed | Flows, concrete component/config map |
| 4 GOVERNANCE/OPS | Completed | 14/14 governance subset, risk register, ADR, quickstart and historical supplements |
| 5 MACHINE MANIFEST | Completed; content approved | Seven machine artifacts |
| 6 VISUALIZE | Completed | Nine inline diagrams and one graph; source reviewed |
| 7 VALIDATE | Completed | File, YAML, link/anchor, ID, OpenAPI and archive checks |
| 8 QUALITY GATE | Completed; final acceptance pending | Adequacy matrix, evidence gaps and confidence statement |
