# Proposed architecture

Status: **candidate design**, based on the discussion of 24 December 2026.

Read [requirements and decisions](requirements-and-decisions.md) before treating
any recommendation below as a product contract. See the
[discussion record](discussion-2026-12-24.md) for its rationale and evolution.

## 1. Architectural direction

Start with a modular application and background workers, not many independent
microservices. The sensitive problem is reliably deciding when, to whom, and
under what authority content becomes accessible.

Suggested, not finalized, technology direction:

- A supported Spring Boot release for the application backend.
- PostgreSQL for transactional state.
- Private object storage for files/ciphertext and encrypted backups.
- Independently deployable workers using durable schedules.
- Mobile and/or web clients; first platform remains open.
- Notification and payment providers selected later.

No framework, provider, library, API version, or deployment environment has
been approved or installed.

```mermaid
flowchart TD
    Owner["Owner"] --> Client["Mobile or web client"]
    Nominee["Nominee"] --> Client
    Contact["Trusted contact"] --> Client
    Client --> Backend["Application backend"]
    Client --> Crypto["Local encryption for E2EE"]
    Backend --> Database["Relational database"]
    Backend --> Storage["Private object storage"]
    Workers["Background workers"] --> Database
    Workers --> Notifications["Notification providers"]
    Payments["Payment provider"] --> Backend
```

The diagram shows responsibilities, not a finalized upload/download protocol.
Any direct storage access must be explicitly authorized and bounded.

## 2. Modules and boundaries

| Module | Responsibility |
| --- | --- |
| Identity and devices | Authentication, MFA, enrollment, device revocation |
| Vault | Content, upload sessions, versions, encrypted metadata |
| Nominees | Invitations, acceptance, recipient keys, item assignments |
| Trusted contacts | Enrollment and release approval, not implicit content access |
| Policy and check-ins | Timing rules, reminder counts, policy versions |
| Release | Eligibility, grace, approvals, recipient access grants |
| Subscriptions | Entitlements, quota reservations, payment events |
| Audit and operations | Traceable decisions, alerts, intervention controls |

Keep business policies separate from notification, payment, and storage
adapters. External provider failures must not silently become successful
domain events.

Separate nominee and verifier permissions. Whether one person may hold both
roles is unresolved; separate people were recommended.

## 3. Conceptual data model

These are candidate entities inferred from the discussed responsibilities,
not a finalized schema or API contract.

| Entity | Purpose and important state |
| --- | --- |
| Account | Identity and authentication state; do not conflate password hashes with content keys |
| Device | Enrolled public-key identity and revocation status |
| Vault | Owner, protection/recovery mode, lifecycle |
| Vault item | Content category, object/version reference, size, encrypted metadata where applicable |
| Nomination / assignment | Recipient enrollment and authorized item scope |
| Trusted-contact enrollment | Verifier identity and active authorization |
| Legacy policy | Trigger mode, durations/counts, release mode, version |
| Check-in cycle | Last qualifying check-in, next deadline, cycle version |
| Reminder round / attempt | Logical reminder identity separated from transport retries/channels |
| Handover attempt | Eligibility, grace, approval, cancellation, and hold state |
| Approval | Verifier decision bound to the current attempt and policy |
| Access grant | Recipient, content scope, release attempt, idempotency identity |
| Encrypted key package | Content-key material encrypted for a recipient; release-gated |
| Encrypted key backup | Recoverable private-key material; absent in device-only mode |
| Subscription / entitlement | Plan and allowed storage |
| Upload reservation | Reserved size, expiry, completion state |
| Audit / outbox event | Durable decision evidence and reliable external delivery |

Exact identifiers, field bounds, indexes, retention, and state enumerations
remain to be specified.

## 4. Check-ins and trigger evaluation

Confirmed: each successful check-in resets the next notification time using
customizable timing.

Recommended: the same operation resets unanswered-reminder count and cancels
pending, not-yet-released handovers. The exact behavior remains open.

| Trigger mode | Proposed eligibility interpretation |
| --- | --- |
| Duration-only | Time since the last qualifying check-in reaches the configured limit |
| Reminder-count-only | Configured number of distinct reminder rounds go unanswered |
| Both | Both conditions are satisfied |

A round becomes unanswered only after its response window expires.
Multi-channel delivery and retries must not automatically count as separate
missed check-ins.

Failed delivery, unknown delivery, provider acceptance, device delivery, and
human response are different facts. Final delivery/counting rules are open.
Do not assume a receipt means a person read a message.

Use durable database schedules rather than one sleeping worker or long-running
timer per account. Store deadlines as UTC instants and apply the user's
timezone to display and any explicitly calendar-based rules.

All numerical intervals, minimums, maximums, and defaults remain open.

## 5. Handover flow

Keep vault lifecycle separate from each handover attempt.

```mermaid
flowchart TD
    Monitoring["Monitoring"] --> Eligibility["Selected trigger satisfied"]
    Eligibility --> Grace["Final grace period - recommended"]
    Grace --> Mode{"Release policy"}
    Mode -->|Automatic| FinalCheck["Atomic final eligibility check"]
    Mode -->|Verified| Approval["Await trusted-contact approval"]
    Approval -->|Valid approval| FinalCheck
    Approval -->|Missing or rejected| Hold["Pending or held under policy"]
    FinalCheck -->|Still authorized| Grant["Grant nominee access"]
    FinalCheck -->|Stale or cancelled| Stop["Do not release"]
    CheckIn["Owner check-in before grant"] --> Stop
```

The check-in cancellation path and rejection/hold behavior are proposed policies.
Do not silently convert missing verified approval into automatic release.

Before grant:

- Revalidate recipient authorization and enrollment.
- Relevant owner, policy, or recipient changes invalidate stale work.
- Serious uncertainty can hold the release rather than disclose.

After grant, do not promise that copied secrets or downloaded content can be
recalled.

## 6. Concurrency, idempotency, and the release boundary

Assign a version/identifier to each check-in cycle. A check-in updates its cycle
and next deadline atomically. Jobs reference the cycle they belong to, making
stale jobs ineffective.

Immediately before granting access, one database transaction must verify:

1. Cycle and policy versions remain current.
2. Trigger and adopted grace rules are satisfied.
3. Required approval remains valid.
4. Recipient and content assignments remain authorized.
5. There is no cancellation or applicable operational hold.

The grant must be idempotent: retries cannot create duplicate handovers or
broaden the authorized scope.

This transaction is the proposed release boundary. A check-in committed first
prevents release under the recommended cancellation rule. A check-in committed
after the grant cannot undo disclosure already authorized.

Bind approvals and grants to the current attempt; do not reuse approval for a
later cycle or materially changed policy.

## 7. Encryption and trust model

### Standard mode

- Encrypt in transit and at rest.
- Service-managed keys allow authorized decryption by the service.
- Apply strict permissions and audited recovery.
- Do not describe this mode as end-to-end encrypted.

### End-to-end mode

Candidate flow:

1. Generate a random content key for each item on the owner's device.
2. Encrypt content locally.
3. Encrypt the content key separately for the owner and assigned nominees.
4. Store ciphertext and encrypted key packages.
5. Withhold nominee packages until release authorization.
6. Let nominees decrypt locally after release.

Nominee enrollment must establish a usable, authenticated recipient public key.
A nominee's own private key can exist on their device before release; that is
not the same as possessing the item's content key.

Never hand over the owner's recovery key to nominees.

### Trust limits and unresolved protocol work

- The service is trusted to withhold nominee packages until the release gate.
- E2EE content privacy does not cryptographically prove inactivity or death.
- Protect against recipient public-key substitution; do not claim protection
  from a malicious service without a reviewed key-authentication design.
- The service may still see metadata such as file sizes, relationships, and
  activity times.
- Server-side previews, content search, and malware scanning are limited when
  the server cannot decrypt.
- Item reassignment, key rotation, versions, and compromised keys need exact
  procedures.
- Removing a nominee cannot revoke plaintext or keys already received.
- Client application integrity and device compromise remain relevant risks.

Encryption mode per vault and no instant conversion were recommended for the
first version. Safe conversion would need a separate migration design.

No algorithms or bespoke cryptographic implementation are specified here.
Use a reviewed protocol and obtain specialist review before implementation.

## 8. Recovery and device replacement

| Mode | Recovery behavior |
| --- | --- |
| Standard | Service-managed account recovery under a secure identity policy |
| E2EE with recovery | Recovery key or existing enrolled device restores protected private-key material |
| E2EE device-only | No recoverable backup; transfer while a usable device remains |

Recovery-key enrollment:

1. Explain the privacy and loss model before vault creation.
2. Generate keys securely on-device.
3. If enabled, generate and show a random recovery key.
4. Offer saving/printing outside the vault.
5. Recommend explicit acknowledgement and verification of saved material.
6. Store only appropriately encrypted backup material, not plaintext recovery
   secrets.

Suggested warning:

> Keep your recovery key somewhere safe, outside this vault. You will need it
> if you lose access to your enrolled devices. If you lose both your devices
> and recovery key, we cannot restore your encrypted vault. Resetting your
> password will not restore access.

The warning applies to the owner's encrypted access. For nominees, an available
owner might be able to authorize a new key; do not promise that this path
remains available after the owner becomes unavailable.

Proposed device-change flow:

```mermaid
flowchart TD
    Auth["Authenticate on new device"] --> Recover["Existing-device approval or recovery key entered locally"]
    Recover --> Keys["Restore private keys from protected material"]
    Keys --> Enroll["Enroll new device"]
    Enroll --> Notify["Notify account holder"]
    Notify --> Revoke["Offer old-device revocation"]
```

Authentication recovery and key recovery are separate. A forgotten-password
flow must not bypass the encryption model.

Each nominee manages their own recovery credentials. Recovering their private
key must not release the owner's content-key packages early.

Device revocation prevents future service access but cannot erase material
already copied. Recovery-key compromise and rotation need a finalized policy.

## 9. Subscription and quota handling

Suggested invariant:

```text
committed storage + active reservations + proposed upload <= plan quota
```

Define whether quota counts plaintext size, stored ciphertext, versions,
metadata, and backups before exposing plan promises.

Proposed upload lifecycle:

1. Validate supported format and bounded declared size.
2. Reserve quota atomically.
3. Issue bounded, expiring upload authorization.
4. Verify actual stored size.
5. Finalize committed usage and close the reservation.
6. Expire abandoned reservations and clean up orphaned objects.

Concurrent uploads must not bypass quota. Payment events and reservation
finalization must be safe to retry.

On downgrade, blocking new uploads rather than silently deleting existing
content was recommended.

Unresolved business policies include failed payments, retention grace periods,
post-release storage/access, and funding when the owner is no longer paying.

## 10. Security and operations

Recommended controls:

- MFA and fresh authentication for nominee, policy, key, and recovery changes.
- Resource-level authorization for every content and key-package request.
- No passwords, recovery keys, or sensitive content in logs/analytics/notices.
- Bounded worker batches, upload sizes, retries, and external-call deadlines.
- Explicit errors and operational visibility rather than success-shaped
  fallbacks.
- Durable outbox events for transactional state changes followed by external
  messaging.
- Duplicate-event handling for workers, callbacks, approvals, and billing.
- Audited emergency release hold without blanket operator content access.
- Restore tests covering ciphertext, encrypted backups/packages, permissions,
  policies, and access-grant consistency.

Alerts and dashboards should cover scheduler lag, notification failures,
unusual release rates, stuck approvals, storage inconsistencies, and restore
health. Numerical thresholds and service objectives remain open.

Required runbooks include:

- Notification-provider outage.
- Scheduler outage and safe resumption.
- Suspected incorrect or premature release.
- Suspected account/key compromise.
- Lost recovery material.
- Payment-provider failure and quota disagreement.
- Backup restoration and reconciliation of release state.

Do not immediately release every overdue vault after a prolonged outage.
The safe resumption policy requires explicit design.

## 11. India launch and legal boundaries

India is the confirmed initial market. No current legal-compliance research
or professional legal review was completed in this discussion.

Obtain appropriate review of applicable privacy/data-protection obligations,
owner and nominee consent, retention/deletion, nomination, succession, and
third-party account access.

Granting stored information is not automatically a legal ownership transfer,
a valid will, proof of death, or permission to access an external account.

India launch does not by itself establish a specific statutory hosting
location requirement. Hosting region and provider contracts remain decisions.

## 12. Verification and next deliverables

The [validation matrix](requirements-and-decisions.md#8-required-validation-scenarios)
lists the planned positive, negative, boundary, dependency-failure, recovery,
and concurrency scenarios.

Before implementation:

1. Finalize screen flows and the first client platform.
2. Resolve timing, counting, cancellation, verification, and retention rules.
3. Review the threat model and cryptographic/recovery protocol.
4. Define database constraints, API contracts, limits, and idempotency keys.
5. Specify deterministic tests, operational objectives, and runbooks.
6. Implement incrementally with verification and documentation updates.

No production-readiness pass, executed product tests, or legal certification
is claimed by this document.

## 13. First-slice implementation supplement — 24 December 2026

All preceding sections remain the preserved **candidate full-product design**.
They must not be read as implemented behavior. The approved first implementation
is narrower: web registration with unverified email, bounded DB-backed sessions,
and named owner vault metadata create/get/list.

The current declared stack is Java 17/Maven, Spring Boot 4.2.1 (build compatibility
pending verification), Node 24.24.0/React, and PostgreSQL 17. This supersedes the
earlier “no stack selected” statement only for this first slice, not for future
providers or cryptographic protocols.

No uploads, password vault, E2EE, nominees, release policies, reminders, release
worker or billing integration is implemented as part of this slice. Future UI
controls must remain disabled. Tens of millions of registered accounts is a
scale design intent, not measured concurrent throughput.

See [current context](generated/02-service-context.md),
[runtime flows](generated/03-runtime-flows.md) and
[verification status](generated/13-documentation-validation-and-coverage.md).
