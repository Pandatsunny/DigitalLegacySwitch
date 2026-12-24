# Requirements and decision register

Baseline: **24 December 2026**.

Sources: [discussion record](discussion-2026-12-24.md).
Technical proposal: [proposed architecture](proposed-architecture.md).

This is a requirements/design baseline. It makes no claim that the application
or any listed test already exists.

## 1. Business goal

Let owners prepare digital information for selected nominees and arrange its
release after user-configured non-response conditions, with automatic or
trusted-contact-approved authorization.

The desired outcome is correct, timely, limited disclosure to authorized
recipients. A sent notification alone is not evidence of a successful handover.
Non-response is not evidence of death or incapacity.

## 2. Actors

| Actor | Role |
| --- | --- |
| Owner | Stores content, assigns nominees, configures policy, checks in |
| Nominee | Accepts enrollment and receives assigned content after authorization |
| Trusted contact | Approves a verified release; does not inherently receive content |
| Operator | Supports reliability and incidents under narrowly scoped permissions |
| Payment provider | Supplies subscription/payment events; provider not selected |
| Notification provider | Delivers reminders and notices; channels/providers not finalized |

## 3. Confirmed requirements

| ID | Requirement | Discussion source |
| --- | --- | --- |
| R01 | Store documents, videos, photos, passwords, contacts, and instructions | Section 2 |
| R02 | Allow multiple nominees | Section 5 |
| R03 | Let users choose automatic or verified release | Section 3 |
| R04 | Use a trusted contact for verified release | Section 5 |
| R05 | Offer duration-only, reminder-count-only, or both trigger conditions | Section 4 |
| R06 | A successful check-in resets the next notification time | Section 5 |
| R07 | Let users customize check-in/notification timing | Section 5 |
| R08 | Allocate storage according to subscription | Section 5 |
| R09 | Launch in India initially | Section 5 |
| R10 | Offer optional end-to-end encryption | Section 5 |
| R11 | Offer device-only protection without backup recovery as a choice | Section 6 |
| R12 | Support recovery-key-based device replacement when recovery is enabled | Section 7 |
| R13 | Warn before vault creation that the recovery key must be saved and that lost recovery material can mean permanent loss of access | Section 7 |
| R14 | Preserve the discussion in this repository's docs folder and publish the initial documentation commit on main | Section 9 |

R12 is the selected direction after discussion of security questions. It does
not approve a specific cryptographic algorithm, backup format, or authentication
protocol. No raw unencrypted storage mode is recommended.

## 4. Proposed safeguards and policies

These are design recommendations, not individually finalized requirements.

| ID | Recommendation | Reason |
| --- | --- | --- |
| P01 | Keep transit and at-rest encryption even without E2EE | Avoid an unprotected storage tier |
| P02 | Require a final grace period before disclosure | Allow an owner to stop an unintended handover |
| P03 | Reset missed-reminder count and cancel unreleased attempts on check-in | Prevent stale release processes |
| P04 | Use explicit authenticated check-ins rather than passive activity | Avoid ambiguous evidence of owner presence |
| P05 | Count logical reminder rounds, not retries or channels | Prevent accidental early eligibility |
| P06 | Separate delivery failure/unknown status from an unanswered reminder | Prevent provider failures from masquerading as non-response |
| P07 | Assign content per nominee and verify recipient identity | Limit disclosure to the intended scope |
| P08 | Keep trusted-contact approval separate from nominee content permissions | Avoid implicit access escalation |
| P09 | Recheck eligibility atomically at the access-grant boundary | Resolve cancellation/release races |
| P10 | Keep usable nominee content keys unavailable until release | Enforce the intended release gate |
| P11 | Keep recovery credentials separate for each account | Avoid sharing the owner's complete access |
| P12 | Never allow security questions to bypass cryptographic recovery | Avoid guessable recovery material |
| P13 | Confirm recovery-key storage during onboarding | Reduce predictable loss of access |
| P14 | Select encryption mode per vault; defer conversion support | Avoid unsafe partial re-encryption |
| P15 | Block new uploads when over quota rather than silently deleting legacy content | Preserve existing information |
| P16 | Use an operational release hold during serious scheduling/delivery uncertainty | Avoid mass release after outages |
| P17 | Require MFA/fresh authentication for sensitive permission, policy, and key changes | Reduce account-takeover impact |

## 5. Superseded or narrowed ideas

| Earlier idea | Current position |
| --- | --- |
| Deliver a usable content-decryption key to a nominee immediately | Enroll the nominee's own key pair; withhold encrypted content-key packages until release |
| Store data without encryption when E2EE is declined | Recommend standard service-managed encryption instead |
| Recover encrypted access with user ID, password, and questions alone | User accepted recovery-key warnings; questions are not an E2EE bypass |
| Device replacement itself means permanent data loss | Loss occurs when usable devices, recovery material, and applicable recovery paths are all unavailable |
| Account password reset restores encrypted content | Authentication recovery and cryptographic recovery are distinct |
| Revoking access recalls disclosed material | It prevents future service access but cannot erase copies already obtained |

## 6. Open decisions

| ID | Decision | Why it blocks a complete specification |
| --- | --- | --- |
| O01 | Mobile, web, or both for the first release | Determines enrollment, secure key storage, recovery UX, and local encryption constraints |
| O02 | What qualifies as a check-in | Login, explicit action, and support interaction are different evidence |
| O03 | Confirmation of check-in cancellation/count-reset semantics | Changes the release state machine |
| O04 | Timing limits and defaults | Need minimum/maximum inactivity, spacing, response-window, and grace values |
| O05 | Delivery counting policy | Must define failures, unknown receipts, and multi-channel rounds |
| O06 | Trusted-contact rules | Need approval count, expiry, rejection, absence, replacement, and escalation behavior |
| O07 | Whether a nominee can also be the verifier | Determines conflicts of interest |
| O08 | Nominee limits and fallback behavior | Need backup-recipient policy and handling of unavailable nominees |
| O09 | Exact encryption/key-management protocol | Needs key authentication, wrapping, recovery, rotation, and threat-model review |
| O10 | Recovery-key loss or suspected compromise | Need supported rotation and reauthorization procedures |
| O11 | Storage plans and limits | Need plan sizes, allowed formats, per-file bounds, and quota accounting definition |
| O12 | Nonpayment, downgrade, and retention | The owner may stop paying before nominees need the content |
| O13 | Post-release behavior | Need access duration, future content changes, download permissions, and owner-return rules |
| O14 | Pause/travel mode and policy edits during handover | Multiple safe behaviors are possible |
| O15 | India-specific legal and privacy obligations | Need current specialist review of consent, nomination, data protection, and third-party account access |
| O16 | Hosting and provider selection | India launch alone does not settle data-location obligations or vendor choices |
| O17 | Operational objectives and ownership | Need measurable SLOs, alert thresholds, restore objectives, and support roles |
| O18 | Final technology stack and resource limits | Proposed stack is not approved; workloads and budgets are unknown |

## 7. Primary journeys

1. Create an account and enroll a device.
2. Create a vault and select protection/recovery settings.
3. Save and acknowledge recovery material if enabled.
4. Upload content within the subscription quota.
5. Invite nominees, complete key enrollment, and assign content.
6. Enroll a trusted contact when using verified release.
7. Configure the non-response policy and check in over time.
8. Evaluate eligibility and apply a final grace period if adopted.
9. Obtain trusted-contact approval when required.
10. Grant authenticated nominees access to their assigned content.
11. Recover on a new device without bypassing release rules.
12. Change/cancel arrangements before disclosure according to finalized rules.

## 8. Required validation scenarios

These are planned scenarios, not executed tests or final Gherkin acceptance
criteria. Numerical boundary tests depend on O04, O08, O11, and O18.

| Area | Positive evidence needed | Negative/boundary evidence needed |
| --- | --- | --- |
| Trigger policies | Each selected mode becomes eligible under its exact rules | Duration-only must not require a reminder count; both must require both; one unmet condition prevents eligibility in both mode |
| Timing | Check-in reschedules correctly | Before/at/after deadlines; UTC/timezone behavior; stale deadlines ignored |
| Reminders | Qualifying rounds count once after their response window | Retries, duplicate callbacks, and alternate channels do not inflate count |
| Delivery | Valid delivery evidence is handled under the chosen policy | Failed/unknown delivery does not silently count as confirmed non-response |
| Release | Authorized nominee receives assigned content | Wrong recipient, revoked assignment, missing approval, and stale policy cannot grant access |
| Concurrency | Atomic grant produces one deterministic outcome | Check-in versus grant, policy edit versus grant, and repeated worker execution |
| Verification | Valid approval is tied to the current attempt | Old, expired, unauthorized, rejected, and replayed approvals |
| Recovery | Correct recovery material restores a valid private key | Wrong key, tampered backup, lost material, and security-question bypass attempts |
| E2EE | Intended recipient decrypts only assigned items after release | Service cannot decrypt; wrong recipient cannot decrypt; recovery cannot release early |
| Storage | Valid upload reserves and commits quota | Concurrent uploads, exact quota, one unit over, size mismatch, and abandoned uploads |
| Billing | Valid payment event updates entitlements once | Duplicate, reordered, invalid, or failed provider events |
| Operations | Workers resume safely and backups restore | Outages, retry exhaustion, clock anomalies, and interrupted deployments do not cause mass release |
| Revocation | Future access is blocked under policy | No false claim that downloaded content has been erased |

## 9. Completion and quality status

- Discussion preservation: covered by the linked documents.
- Business/product scope: captured, with unresolved rules explicitly listed.
- Architecture: candidate design, not validated implementation.
- Cryptography: no final protocol or independent review completed.
- Legal compliance: not evaluated or certified.
- Application code, tests, API contracts, and deployment: not created.
- Documentation scope: conversation archive and design delta, not full
  regeneration of implementation-derived service documentation.

### Implementation risk preview

| Risk pattern | Area | Mitigation direction |
| --- | --- | --- |
| Premature disclosure | Release workflow | Final eligibility transaction, grace/cancellation rules, and operational holds |
| Duplicate processing | Reminders, releases, billing | Idempotency and logical-event identifiers |
| Unrecoverable key loss | Recovery | Explicit choices, warnings, and tested recovery paths |
| Premature key delivery | E2EE | Withhold nominee content-key packages until release |

### Self-review risks

| Question | Risk | Treatment |
| --- | --- | --- |
| What is the worst incident? | Irreversible release to the wrong person or too early | Keep authorization and race-safety requirements explicit |
| What happens after an outage? | Many stale schedules become due together | Open recovery policy plus proposed release hold |
| What happens when payment stops? | Legacy expires before it can serve its purpose | Explicit unresolved retention/funding decision |
| What can rollback undo? | Revoking software or permissions cannot undo copied secrets | Document release irreversibility and prevent unsafe grants |

No code anti-pattern scan was performed: this change contains documentation
only. No production-readiness pass is claimed.

## 10. Approved first implementation slice — 24 December 2026

The preceding requirements and open decisions remain the preserved full-product
baseline. Approval of a narrow slice does not resolve future encryption,
nomination, reminder, release, billing or legal decisions.

Approved now:
- Email/password registration with normalized unique **unverified** email;
  successful registration does not log in.
- Login/logout and protected DB-backed sessions with CSRF on state changes,
  30-minute idle and 8-hour absolute limits.
- Owner-only metadata vault create/get/list, trimmed name 1–100, bounded pages,
  atomic maximum 100 vaults/account and permanent owner/UUID-key replay.
- Shared database abuse throttles, safe versioned errors, explicit resource
  budgets and fail-closed production configuration.

Not implemented in this slice: uploads, password-vault storage, E2EE, nominees,
policies, reminders, release or billing. Those controls remain disabled.
The full-product validation scenarios above remain future requirements, not
executed tests.

Current [rules](generated/14-rule-inventory.md),
[data catalog](generated/15-entity-attribute-catalog.md),
[runtime contract summary](generated/03-runtime-flows.md) and
[evidence ledger](generated/13-documentation-validation-and-coverage.md) describe
the approved slice and distinguish observed files from pending execution.
