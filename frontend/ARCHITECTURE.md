# Learning the CourtSlot frontend

This is a map of the code that exists today. Start with a public page, follow its data request, then study the owner forms. The frontend displays information and collects input; Spring Boot remains responsible for authorization, booking rules and database changes.

## 1. How the application starts

```mermaid
flowchart TD
    HTML["index.html: root element"] --> Main["main.tsx: mount React + BrowserRouter"]
    Main --> App["App.tsx: choose a route"]
    App --> Home["HomePage / LoginPage / SignUpPage"]
    App --> Public["PublicLayout: header + Outlet + footer"]
    App --> Owner["OwnerLayout: session/role check + Outlet"]
    Public --> Directory["PublicFacilitiesPage"]
    Public --> Detail["PublicFacilityPage"]
    Detail --> Courts["Courts → CourtCard or CourtDetail"]
    Detail --> Hours["PublicHours"]
    Owner --> Overview["OwnerHomePage"]
    Owner --> Facilities["FacilitiesPage"]
    Facilities --> List["FacilityList"]
    Facilities --> Dialogs["Create/edit/status/courts/hours dialogs"]
```

A **component** is a function that returns UI. A **page** is a component selected by a URL. A **layout** wraps several pages in shared navigation. React Router's `Outlet` is where the selected child page appears.

`App.tsx` also starts session restoration. Public pages can load while that happens. `OwnerLayout` waits for session information and checks owner access; the backend still checks every protected request.

| URL | Page | Layout |
| --- | --- | --- |
| `/` | `HomePage` | Home page renders its own shared site components |
| `/login`, `/signup` | `LoginPage`, `SignUpPage` | Authentication pages |
| `/facilities` | `PublicFacilitiesPage` | `PublicLayout` |
| `/facilities/:facilityId` | `PublicFacilityPage` | `PublicLayout` |
| `/facilities/:facilityId/courts/:courtId` | `PublicFacilityPage`, including `CourtDetail` | `PublicLayout` |
| `/owner` | `OwnerHomePage` | `OwnerLayout` |
| `/owner/facilities` | `FacilitiesPage` | `OwnerLayout` |
| `/booking` | BookingPage | Review, customer confirmation and receipt. Redirects without a selection |

Within the owner facility list, `ManageCourtsDialog` opens `BlackoutDialog` for a single court. `src/api/blackouts.ts` uses the authenticated client for GET and POST on `/api/v1/court/{id}/blackouts` and DELETE on its `/{blackoutId}` child. The create request carries local date-times without offsets. The list returns UTC instants, which the dialog renders with the facility timezone and offset. The server verifies ownership and validates dates and conflicts. The dialog refetches the list after successful writes.

`:facilityId` means a variable part of the URL. `useParams()` reads it. `?page=1` is a query parameter; `useSearchParams()` reads and updates it. Directory URL pages are zero-based.

## 2. Where code belongs

```text
frontend/
  index.html                  Browser entry document
  vite.config.ts              Development server and /api proxy
  src/
    main.tsx                  Mount React, router and global styles
    App.tsx                   URL-to-page routing
    pages/                    Compose complete screens
      owner/                  Owner screens
    components/
      layout/                 Shared site header/footer
      home/                   Landing page sections
      auth/                   Auth UI and useSession
      public/                 Public layout, hours, read states and hook
      court/                  CourtCard
      owner/                  Owner layout, lists, dialogs and list hook
    api/                      JSON types, requests and response handling
    index.css                 Global styles
    facility-tailwind.css     Tailwind entry with tw: prefix
  tests/*.test.mjs             API, validation and session tests
  tests/e2e/*.spec.ts          Browser interaction tests
```

| Responsibility | Example to read | What it does |
| --- | --- | --- |
| Screen composition | [PublicFacilityPage.tsx](src/pages/PublicFacilityPage.tsx) | Reads route IDs and puts courts/hours together |
| Reusable display | [CourtCard.tsx](src/components/court/CourtCard.tsx) | Receives a court through props and renders a link/card |
| Async read state | [usePublicResource.ts](src/components/public/usePublicResource.ts) | Tracks loading/data/error, retry and stale responses |
| Public API contract | [public.ts](src/api/public.ts) | Calls public endpoints and checks returned data |
| Hours contract and validation | [facilityHours.ts](src/api/facilityHours.ts) | Parses weeks, checks local times, builds replacement payloads |
| Session and protected transport | [auth.ts](src/api/auth.ts) | Holds session/token in memory and handles refresh |
| Shared HTTP behavior | [http.ts](src/api/http.ts) | Sends fetch requests and converts failures to `ApiError` |
| Feature styling | [public.css](src/components/public/public.css) | Public layouts, cards and responsive rules |

`.ts` contains TypeScript logic. `.tsx` allows JSX: the HTML-like expressions used to describe React UI. A TypeScript type describes expected data during development; it does not automatically validate JSON from the server. That is why public helpers also check response values at runtime.

## 3. Follow one public read

Open `/facilities/EXAMPLE_ID` and trace this flow in the code:

```mermaid
sequenceDiagram
    participant User as Browser
    participant Page as PublicFacilityPage
    participant Hook as usePublicResource
    participant API as public.ts / http.ts
    participant Server as Spring Boot
    User->>Page: Navigate with facilityId
    Page->>Hook: Key + memoized loader
    Hook->>API: getPublicFacility(id, signal)
    API->>Server: GET /api/v1/facility/{id}
    Server-->>API: JSON or error response
    API-->>Hook: Validated facility or ApiError
    Hook-->>Page: data / loading / error
    Page-->>User: Render facility or recovery message
    Note over Page,Server: After facility success, courts and hours load independently
```

Read [PublicFacilityPage.tsx](src/pages/PublicFacilityPage.tsx) in this order: the exported page at the bottom, `FacilityContent`, then `Courts` and `CourtDetail`. Open [PublicHours.tsx](src/components/public/PublicHours.tsx) next.

The key separates one resource from another. For example, changing the facility ID must not temporarily show the previous facility's data. The hook aborts old requests and ignores late responses. `reload()` changes a revision so the hook runs a fresh read.

Courts and hours have separate loading/error state. An hours failure must not hide valid courts or claim that the facility is closed. Before displaying an individual court, the page checks that its ID appears in this facility's court list because the court-detail DTO does not include a facility ID.

## 4. Understand the React pattern

This pattern comes from `PublicHours.tsx`:

```tsx
const load = useCallback(
  (signal: AbortSignal) => getPublicHours(facilityId, signal),
  [facilityId],
)
const { data, error, loading, reload } = usePublicResource(
  `hours-${facilityId}`,
  load,
)
```

`facilityId` is a **prop**: input supplied by the parent. `load` describes how to fetch the selected week. `useCallback` keeps that function's identity stable until the ID changes, so rendering a response does not restart the effect. `usePublicResource` is a **custom hook**: a reusable function that combines React hooks to manage request state.

| React concept | Meaning here |
| --- | --- |
| Props | Input from a parent, such as `facilityId`, `timezone`, or `onClose` |
| `useState` | Remembers values; a setter schedules a render with the next value |
| `useEffect` | Synchronizes with an external system, such as an HTTP request; cleanup cancels obsolete work |
| `useRef` | Remembers a DOM element or mutable guard without triggering a render |
| `useCallback` | Stabilizes a function reference until its dependencies change |
| `useSession` | Subscribes React to the shared auth client's session snapshot |
| Event handler | Runs after a user action, for example `onClick={reload}` |

The rendering branches mean: show a loading message while waiting, recovery UI on failure, and content only after a valid response. Calling a state setter causes React to evaluate the component again; you do not manually rewrite the DOM.

## 5. Follow an owner save

```mermaid
flowchart TD
    List["FacilityList: Opening hours action"] --> Page["FacilitiesPage: select hoursFacility"]
    Page --> Dialog["FacilityHoursDialog: load saved week"]
    Dialog --> Draft["User edits draft state"]
    Draft --> Validate["validateDraft + hoursInput"]
    Validate --> API["replaceFacilityHours"]
    API --> Auth["auth.request: attach token"]
    Auth --> HTTP["http.ts: PUT JSON"]
    HTTP --> Backend["Backend: ownership, booking protection, locks, transaction"]
    Backend --> Result["Saved week or error"]
    Result --> Dialog
```

Read [FacilitiesPage.tsx](src/pages/owner/FacilitiesPage.tsx) to find `hoursFacility`, then [FacilityHoursDialog.tsx](src/components/owner/FacilityHoursDialog.tsx). Focus first on the load effect, `change()`, and `submit()`.

The **baseline** is the last saved week. The **draft** is the user's unsaved input. `hoursChanged()` compares them. `validateDraft()` checks open days have valid same-day times. `hoursInput()` includes only open days and allowed request fields: `dayOfWeek`, `opensAt`, `closesAt`. Omitted weekdays become closed because PUT replaces the complete schedule.

A successful save updates both baseline and draft from the server response. Validation or booking-conflict errors preserve input. If a save's outcome is uncertain, the dialog requires a read before another save. This is why write flows need more state than a simple public read.

## 6. Public requests and authenticated requests

```text
Public page → publicRequest → send + requireSuccess → backend
Owner action → auth.request → send + requireSuccess → backend
                              ↑
                   token / refresh handling
```

Public helpers do not attach a bearer token or wait for auth refresh. The shared `send()` still uses `credentials: 'include'`, so applicable cookies may be sent. Protected helpers use `auth.request`, which attaches the in-memory access token and can refresh/retry once after a 401. It does not retry a 403.

The UI's owner check helps navigation; it is not a security boundary. The backend verifies the authenticated owner and all booking invariants. Never send an owner ID from a form to prove ownership.

During development, Vite forwards `/api` to the configured backend target (default `http://localhost:8080`). Production hosting must provide its own API forwarding and return `index.html` for frontend routes.

## 7. Practice reading and changing code

Start with one small change at a time:

1. Change the public hours heading in `PublicHours.tsx`. Open a facility and find the result. Update browser assertions if they deliberately depend on the heading.
2. Change spacing in `.public-hours` in `public.css`. Check both narrow and wide layouts.
3. Add a presentational line to `CourtCard` using an existing prop, such as the court number. Do not invent a new API field.
4. Follow the directory's Next button: `setParams` changes the URL, the page number changes, the loader changes, and the hook fetches the next page.
5. Read one API test and its matching browser test before changing request behavior. Explain what failure each test would catch.

For an actual new feature, follow the project workflow: review requirements and decisions, review its spec/plan/tasks, implement one approved task, run relevant checks, review it and update progress. Start by writing the API contract and UI states before adding JSX.

From the `frontend` directory:

```powershell
npm run dev
# Run these checks after your code change:
npm run build
npm run lint
npm test
npm run test:e2e
```

Stop the foreground dev server or use another terminal before running the remaining commands. Build checks TypeScript and production bundling; lint checks code; unit tests check helpers; Playwright checks browser interactions. Existing browser tests mock API responses, so passing them does not prove live backend/database integration.

Use browser DevTools: **Network** shows the endpoint, payload and response; **Console** shows runtime errors; **Elements** shows rendered markup and CSS. To diagnose an empty screen, follow route → page → hook → API → response → render branch.

The facility page loads live availability separately from weekly operating hours. `src/api/availability.ts` validates the public GET response. In `src/components/availability/`, `Availability.tsx` keys the schedule by facility and date, `ScheduleGrid.tsx` aligns cells by instant, `selection.ts` checks contiguous elapsed hours and `time.ts` formats facility-local labels. The selected range keeps the original UTC timestamps. Continue passes all selected ranges and one random idempotency key to /booking via browser history state. Login preserves that state.

BookingPage displays an estimate from public court rates. Customer confirmation calls src/api/booking.ts through the authenticated client. POST /api/v1/booking sends the Idempotency-Key header and the court ID and UTC timestamps for each range. The review page retains the account and original key for manual retries after an uncertain response. Reloading the page never initiates a booking. A valid 201 receipt supplies the booking reference and final price.

Weekly hours remain facility-local wall-clock strings. Currency and sport are absent from the public court DTO.
