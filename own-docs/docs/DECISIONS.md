# Approved decisions

## 2026-12-16: Facility frontend F3

The user instructed "continue F3", accepting continuation after F2 and authorizing activation/deactivation confirmations, empty 204 handling, booking-conflict feedback, guarded submission and authoritative refresh. F4 remains a separate task.

## 2026-12-16: Facility frontend F2

The user instructed "continue with F2", accepting continuation after F1 and authorizing the planned shared create/edit dialog, changed-field PATCH, contextual error handling and learning-guide extension. F3 status controls and F4 final integration work remain separate tasks.

## 2026-12-16: Facility frontend F1

The user approved the facility-frontend design/specification/plan and starting F1 with "yes start with F1". Keep the existing owner visual style; introduce Tailwind for new facility components without a global reset; use the implemented owner-list API; display status and timezone on desktop/mobile; explain the code in plain English. Scope remains the current facility backend. Edit/status UI is designed but implementation belongs to subsequent tasks F2/F3. No backend contract changes or unrelated redesign approved.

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
