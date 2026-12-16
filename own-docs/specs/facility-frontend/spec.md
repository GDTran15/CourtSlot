# Facility frontend

Status: design/specification approved on 2026-12-16. F1/F2 accepted through continuation requests. User authorized F3 with "continue F3"; F3 implemented, verification in progress. F4 not started.

## Sources and goal

References: CourtSlot_PRD.md FR-02, AC-01b, AC-02b, BR-09, owner journey and U03; approved facility-corrections specification and DECISIONS.md. The user requested a frontend for the implemented facility backend and help learning to read the code.

Deliver owner facility management using the existing authenticated API. Keep React, TypeScript and React Router. Add Tailwind for the new facility UI to align with the specified stack; preserve the current owner shell and existing unrelated CSS. The current application has ordinary CSS and no Tailwind dependency; a site-wide migration is outside scope.

## Current gaps

- Both owner overview and facility page use the public list, which includes other owners' ACTIVE facilities.
- Facility TypeScript type omits timezone, status and canEdit.
- Create exists; edit and status actions do not.
- Existing browser tests still describe a shared directory; an edit test describes UI that has not been implemented.
- Frontend README incorrectly says the backend has no owner list or edit endpoint.

## API contract: implemented backend is authoritative

| Action | Method and path | Success |
| --- | --- | --- |
| Owner list, including inactive | GET /api/v1/facility/owner/facilities?page=0&size=8&sort=createdAt,desc&sort=id,desc | 200 content + page envelope |
| Create | POST /api/v1/facility | 201, empty body, Location header |
| Edit | PATCH /api/v1/facility/{id} | 200 FacilityResponse |
| Activate/deactivate | PATCH /api/v1/facility/{id}/status | 204, empty body |

FacilityResponse fields: id, name, address, area, createdAt, timezone, canEdit, status (ACTIVE or INACTIVE). Creation/edit fields are name/address/area/timezone. Edit sends only changed allowlisted fields. No client-supplied owner ID. Status request is only {status}.

Use existing authenticated request/refresh handling. Backend authorization remains authoritative. A status 204 must not be parsed as JSON. Use owner-list records for editing inactive facilities; public detail intentionally cannot supply them.

## Proposed user experience

- /owner/facilities becomes My facilities, scoped to the signed-in owner. Display total owned facilities, name, address, area, timezone, readable status and actions. Retain pagination and newest-first ordering. No fake revenue/court counts, unavailable search/filter API, or backend features outside facility scope.
- Desktop uses a readable table; mobile uses stacked cards with the same information and actions. Retain forest-green, cream and muted lime styling, with visible text contrast and focus indicators.
- Add facility opens a labelled dialog. Edit opens a prefilled dialog; users can inspect and edit timezone, with a short explanation of the history restriction. The frontend cannot infer whether history exists.
- Deactivate asks for confirmation naming the facility and explains that unfinished confirmed bookings prevent deactivation. Activate also uses a clear confirmation. Successful state changes refresh authoritative list data.
- Owner overview uses the owner list and appropriate management copy, including inactive records. No public-directory copy remains in management views.

## Acceptance criteria

1. Guests are directed to login and customers see the existing owner-access denial. Owner pages use the owner list, never the public list for management. UI actions respect canEdit while backend remains authoritative.
2. Loading, empty, failed-load/retry, pagination and success states are usable on desktop and mobile. Late/aborted requests cannot replace newer list state.
3. Create retains validation and duplicate handling, preserves entered values on failure, and refreshes page zero after success.
4. Edit submits changed fields only, excludes response-only fields, disables Save when unchanged or saving, and preserves user entries on errors. Enforce required values and current backend limits (name/address 255, area/timezone 64). Server validation wins.
5. Status action targets the requested ACTIVE/INACTIVE state. Disable repeated submission while pending; show success only after server success. Do not optimistically display a status that the backend rejected.
6. Explain 400 field validation, 403 permission loss, 404 missing resource, 409 duplicate/deactivation conflicts and 422 timezone-history restrictions in context. Do not expose raw stack traces. Preserve editing state for recoverable errors; offer reload when a resource disappears.
7. Handle the distinction between successful mutation and failed list refresh: never report a committed write as failed or automatically resend it because the refresh failed.
8. Dialogs support labels, keyboard focus, Escape/cancel when not saving, focus restoration and accessible errors/status feedback. Status uses text as well as color.
9. Production uses real API calls. Browser mocks are explicitly test fixtures and are not presented as real-backend verification.
10. Provide a beginner reading guide using actual implementation paths and one end-to-end Edit walkthrough. Explain JSX, props, state, hooks, events, async/await, TypeScript DTOs and Tailwind classes only where they appear in the flow.

## Scope boundaries and review choices

Approved design: keep the existing visual style; add Tailwind only for this UI; use an owner list with create/edit dialogs and status confirmation; update the owner overview; write the code guide in plain English. Implementation authorization covers F1-F3. No backend contract change is needed. Court management, operating hours, blackouts, booking dashboards, public discovery redesign and deployment are separate features.

No conflicting product decisions are resolved implicitly: existing singular API routes, current status codes and 64-character area limit follow the approved backend corrections/current contract. Tailwind alignment is explicit here.
