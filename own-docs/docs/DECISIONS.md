# Approved decisions

## 2026-12-16: Facility corrections

The user approved `specs/facility-corrections/spec.md`, its plan, and the first task with "yes apply the plan please" after being presented the plan and proposed 422 response.

- Enforce OWNER role and authenticated ownership for facility status changes (FR-01/AC-01b, FR-02/AC-02b).
- Honor ACTIVE/INACTIVE, preserving BR-09 and facility-before-court locking.
- Reject timezone changes after booking/blackout history with 422; unchanged timezone is allowed (AC-02b, section 4.1, D8f).
- Return 404 for missing facilities, enforce owner-list role/scoping, and add persisted status to facility responses.
- Keep current route names and implement one task at a time with developer review checkpoints.

This approval is limited to the correction specification; it does not approve other PRD proposals. Implementation and verification status belongs in PROGRESS.md.

### Execution authorization update

The user accepted the T1 checkpoint by requesting T2, then instructed "finsh T3 T4 and t5". This authorizes completing T3-T5 sequentially without pausing for separate intermediate approvals. The specification and acceptance criteria remain unchanged; final developer acceptance is still recorded separately from implementation/test evidence.
