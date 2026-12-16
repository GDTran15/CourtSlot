# Facility frontend implementation plan

Status: approved on 2026-12-16. F1/F2 accepted through continuation requests. F3 authorized and implemented, verification in progress; F4 remains pending.

## Screen layout

Retain owner navigation: Overview | Facilities | account/sign out.

Page heading: My facilities, a short ownership description, and Add facility.
Panel heading: owned facility count and Newest first.
Desktop columns: Facility (name/address) | Area and timezone | Status | Actions.
Actions: Edit, then Deactivate for ACTIVE or Activate for INACTIVE.
Panel footer: record range, Previous, page indicator, Next.
Mobile: a card per facility with labelled metadata, status badge and full-size actions.
Dialogs: clear title, labelled fields or confirmation explanation, inline error, Cancel and one primary action.

## Code structure and reading order

1. src/api/facilities.ts: API DTO types and small list/create/update/status functions. Compare to backend request/response DTOs. Separate public and owner list helpers by name to prevent accidental reuse.
2. components/owner/useFacilityPage.ts: fetch owner data, track loading/error and cancel stale requests. Keep its responsibilities limited to list retrieval and refresh.
3. pages/owner/FacilitiesPage.tsx: compose the page and coordinate selected facility, dialogs, pagination and success feedback. Use descriptive event handlers.
4. components/owner/FacilityFormDialog.tsx (proposed): shared create/edit fields and submit lifecycle, with explicit mode-specific behavior. Replace or wrap CreateFacilityDialog only as needed to avoid maintaining duplicate field validation.
5. components/owner/FacilityStatusDialog.tsx (proposed): state-change confirmation and API error feedback.
6. components/owner/FacilityList.tsx (proposed): responsive record rendering, accessible status and action callbacks. Extract only meaningful display responsibilities.
7. docs/facility-frontend-guide.md: annotated reading route using the final file names. Explain page -> event handler -> API helper -> backend -> state update -> render, plus small safe learning exercises.

Prefer ordinary typed functions and explicit branches. Format JSX across readable lines. Avoid new state libraries, generic CRUD frameworks, unnecessary providers or clever abstractions. Comment the reason for non-obvious decisions, such as not parsing 204 or preserving input after 422.

## Styling and compatibility

Integrate Tailwind with the existing Vite setup using current verified package documentation during implementation. Isolate utility styling/preflight so existing landing, authentication and owner-shell CSS are not inadvertently reset. Keep the existing palette and navigation. Do not restyle unrelated pages.

## Verification

- API helper tests: exact owner URL, PATCH allowlist/changed fields, response handling and empty-body status success.
- Playwright: owner-scoped list, create/edit success, preserved inputs on errors, timezone 422, deactivation 409, activation, load failure/retry, pagination, keyboard dialogs, guest/customer access and mobile overflow.
- npm test, npm run build and npm run lint. Use Playwright screenshots to inspect desktop/mobile layout.
- Real-backend smoke, if a suitable local backend and owner test account are available: list/create/edit/deactivate/reactivate with disposable test data. Do not claim mocked browser coverage validates the real database/cookie path. Do not create an owner account or mutate existing user data without an authorized setup.
- Update frontend README and PROGRESS.md with exact test evidence and limits. Preserve backend and unrelated frontend changes.

Each approved task includes the relevant tests and a brief explanation of its code. Present task results for developer review per the project workflow; the user can explicitly authorize sequential completion without intermediate pauses.
