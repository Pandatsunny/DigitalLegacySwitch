# Living documentation — first implementation slice

Baseline: **24 December 2026**. Approved documentation scope; implementation is
being completed in parallel. **This is not a production-readiness certification.**

| Reader | Start here |
| --- | --- |
| Business/product | [Capabilities](01-business-capabilities.md), [glossary](glossary.md) |
| Architect/platform | [Context](02-service-context.md), [dependencies](05-dependency-catalog.md), [decisions](adr/README.md) |
| Developer | [Runtime flows](03-runtime-flows.md), [technical map](04-technical-map.md), [rules](14-rule-inventory.md), [entities](15-entity-attribute-catalog.md) |
| Operator/security | [Runbook](06-operations-runbook.md), [release/rollback](07-release-readiness-and-rollback.md), [threat model](11-security-threat-model.md) |
| Automation/LLM | [Service manifest](machine/service-manifest.yaml), [document index](machine/doc-index.yaml), [impact map](machine/change-impact-map.yaml) |

## Scope and evidence
Registration, sessions and **metadata-only owner vaults** are the approved slice.
Uploads, password storage, E2EE, nominees, policies, reminders, release and
billing are future scope; UI controls must remain disabled.

- **Approved requirement:** accepted behavior to implement, not evidence of execution.
- **Observed:** directly inspected source/configuration/contract.
- **Reported pass:** result supplied by the implementing/integration owner.
- **Pending:** not yet demonstrated; never interpreted as a pass.

[Coverage ledger](13-documentation-validation-and-coverage.md) and
[dependency risks](dependency-risk-register.md) record gaps. API authority is the
now-present [backend OpenAPI](../../backend/openapi.yaml); the
[contract catalog](machine/api-contract-catalog.yaml) provides a normalized summary.
Parent reports frontend 74 tests/3 suites, strict TypeScript/Vite build and npm
audit (zero reported vulnerabilities) passed. Partial browser checks include a
real backend-unavailable error and mocked-401 responsive login only; successful
backend/browser integration and backend test/audit results remain pending.

## Governance navigation
[Ownership](ownership-and-operating-rules.md) ·
[Non-functional rules/scaling](non-functional-rules.md) ·
[Change impact](change-impact-patterns.md) ·
[Data controls](08-data-classification-and-controls.md) ·
[SLOs/observability](09-slos-alerts-and-observability.md) ·
[Failure modes](10-known-failure-modes.md) ·
[Data lifecycle](12-data-lifecycle.md)

Use the [root README](../../README.md) for local commands.
The [original discussion](../discussion-2026-12-24.md) is an unchanged archive.
[Proposed architecture](../proposed-architecture.md) retains future design ideas;
it is not a claim that the full legacy product is implemented.
