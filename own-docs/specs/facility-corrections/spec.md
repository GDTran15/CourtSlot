# Facility corrections

Status: approved, implemented, tested and developer-accepted on 2026-12-16. The user confirmed verification and authorized commit/push after completion of T1-T5.

## Sources and scope

User requested fixes for the six backend facility review findings. References: CourtSlot_PRD.md FR-01/AC-01b, FR-02/AC-02b, BR-09, section 4.1, and the user-supplied authorization and facility-before-court locking invariants. The correction-specific approval is recorded in DECISIONS.md; the broader PRD remains a draft. This document does not approve unrelated PRD proposals.

Keep the existing /api/v1/facility routes. Correct authorization, status transitions, timezone history protection, missing-resource responses, owner-list authorization, and response status visibility. No frontend changes or new booking/blackout mutation APIs.

## Acceptance criteria

1. Status mutation derives the caller ID from authenticated JWT claims. Missing/invalid authentication returns 401; CUSTOMER returns 403; a different OWNER returns 403 without changing data. Service-level role and ownership enforcement is required.
2. Status mutation honors ACTIVE and INACTIVE and returns 204. Activation does not run the deactivation booking guard. Deactivation rejects any CONFIRMED booking across the facility's courts with endsAt > now, returning 409. Cancelled and ended bookings do not block it. No records are deleted.
3. Acquire the existing facility write lock before ownership and booking/history checks and hold it through mutation. Future scheduling writers must use the same facility-before-court protocol; this task cannot certify nonexistent booking writers.
4. A different timezone is rejected if any booking (including cancelled or past) or any stored blackout exists under the facility. An unchanged timezone is permitted. A rejected multi-field PATCH rolls back all changes. Approved history-conflict response: 422, matching PRD D8f's recommendation.
5. Missing facility detail and status resources return 404, consistent with ordinary facility PATCH.
6. Owner-list access requires OWNER; guests receive 401 and customers 403. Only the caller's facilities are returned, including inactive facilities.
7. Facility responses expose the persisted status. Existing fields and response envelopes remain compatible.

## Review decisions

- Approved: 422 for timezone changes blocked by history.
- Approved: status transitions as described above, including activation and reapplication of a requested state under the same guards.
- Approved: additive status response field and retention of existing route names.
- Public inactive-detail status and timezone-format validation policy are outside these six fixes; existing behavior remains pending a separate contract decision.

## Verification

Exercise authentication, role, ownership, both status transitions, missing resources, list scoping, response status, all booking states/time boundaries, blackout history and transactional rollback. Use PostgreSQL Testcontainers with Flyway for database, locking, and concurrency checks; H2 or mocks are not substitutes. Use an injected Clock for exact endsAt == now boundaries. Existing facility regression tests must also pass. Report unavailable tooling or unresolved dependency resolution without claiming completion.
