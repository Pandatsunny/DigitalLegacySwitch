# Business capabilities — first slice

## Service Overview
The approved first slice lets a person register, sign in, and organize named
private vaults. A vault contains **metadata only**: its name, identifier and
creation time. It does not yet store files, passwords or a digital legacy.

This is the approved implementation baseline, not proof of deployed behavior.
See [verification status](13-documentation-validation-and-coverage.md). Uploads,
password vaults, E2EE, nominees, policies, reminders, release and billing are
future features; their controls must remain disabled.

## Actors & Stakeholders
| Actor | Goal and interaction |
| --- | --- |
| Visitor | Register an account using email and password |
| Account owner | Sign in/out and create or read their own vault metadata |
| Operator | Maintain the service without exposing credentials or private metadata |
| Product/security reviewer | Confirm scope, privacy claims and evidence before release |

Nominees and trusted contacts have no active role in this slice.

## Core Business Capabilities
| ID | Goal / value | Actor and trigger | Outcome | Rules / important failure |
| --- | --- | --- | --- | --- |
| CAP-REGISTER | Establish a distinct account | Visitor submits registration | Account exists; email remains unverified; separate login required | RULE-ACCOUNT-001; invalid or duplicate identity is not created |
| CAP-SESSION | Limit access to signed-in owners | Owner signs in, opens protected screen or signs out | Bounded session or explicit authentication failure | RULE-AUTH-001, RULE-CSRF-001, RULE-THROTTLE-001; no access after expiry/logout |
| CAP-VAULT-CREATE | Organize information without duplicating a request | Owner submits a name | One metadata vault, including safe replay | RULE-VAULT-001, RULE-IDEMPOTENCY-001; conflict or cap prevents new creation |
| CAP-VAULT-READ | Discover only one's own vaults | Owner opens list or individual vault | Bounded list or owned metadata | RULE-OWNER-001, RULE-PAGE-001; another owner's vault is indistinguishable from missing |

## Business Rules Summary
The [rule inventory](14-rule-inventory.md) is the detailed catalog.
Account emails are normalized and unique, not verified. A trimmed vault name is
1–100 characters. Each account may have at most 100 vaults. Repeating a create
request with the same request identity and payload must not create another vault.
An authenticated owner cannot read another owner's vault.

## Business Process Diagrams
```mermaid
flowchart LR
    Visitor["Visitor"] --> Register["Register account"]
    Register --> SeparateLogin["Sign in separately"]
    SeparateLogin -->|Accepted| Owner["Signed-in owner"]
    SeparateLogin -->|Rejected| Stop["No private access"]
    Owner --> Logout["Sign out"]
```
Registration is not email verification and does not sign the visitor in.

```mermaid
flowchart LR
    Owner["Signed-in owner"] --> Name["Submit vault name"]
    Name --> Check{"Valid and within limit?"}
    Check -->|Yes| Vault["Create metadata once"]
    Check -->|No| Reject["Explain safe failure"]
    Owner --> Read["List or open own vaults"]
    Read --> Private["Only owner metadata"]
```
No step uploads content or authorizes a future recipient.

## Key Business Outcomes
- Success: an owner creates “Family documents” and sees that name in their list.
- Safe retry: retrying the same creation does not add a second “Family documents”.
- Privacy: a different owner cannot distinguish that vault from an unknown ID.
- Not an outcome: transfer, recovery, encryption of uploaded content or legal inheritance.

See [context](02-service-context.md) and [historical proposals](../proposed-architecture.md).
