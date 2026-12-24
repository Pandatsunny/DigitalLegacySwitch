# DigitalLegacySwitch documentation

Design discussion date: **24 December 2026** (India Standard Time).

## Purpose

DigitalLegacySwitch is a proposed digital legacy application. Owners store
documents, videos, photos, passwords, contacts, and instructions, designate
nominees, and configure when their legacy may be released after non-response.

This documentation preserves the product and architecture discussion. It is
**not a description of an implemented application**, a verified cryptographic
protocol, a legal opinion, or a production-readiness certification.

## Reading guide

| Document | Purpose |
| --- | --- |
| [Discussion record](discussion-2026-12-24.md) | Chronological user requests, answers, recommendations, and how the design evolved |
| [Requirements and decisions](requirements-and-decisions.md) | Confirmed requirements, proposed safeguards, unresolved questions, and validation scenarios |
| [Proposed architecture](proposed-architecture.md) | Components, runtime flows, release safety, encryption, recovery, subscriptions, and operations |

Start with the requirements register for the current position. Use the
discussion record to understand the original reasoning and superseded ideas.
The architecture document describes a candidate implementation, not a chosen
technology contract.

## Status vocabulary

- **Confirmed:** explicitly requested or selected by the user.
- **Recommended:** suggested during discussion; not independently finalized.
- **Open:** requires a product, engineering, security, or legal decision.
- **Superseded:** an earlier idea replaced or narrowed later in the discussion.

Broad permission to proceed with design is not treated as approval of every
suggested safeguard, technology, limit, or legal assumption.

## Scope of this archive

The documents cover the conversation from the initial application idea through
the proposed architecture and the request to save it in this repository.
Repeated explanations are consolidated; user wording and selection outcomes
are recorded in the discussion document. Tool output, unrelated workspace
content, and internal assistant instructions are not part of the archive.

No application code, API implementation, migrations, dependencies, numerical
service-level objectives, or executed product tests are included.
