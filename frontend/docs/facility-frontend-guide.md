# Reading the facility frontend

Start at `/owner/facilities`. F1 loads your facilities and displays their status. F2 adds a shared create/edit form. F3 adds activation/deactivation confirmations. You do not need to understand every file at once.

## 1. Start with the data: src/api/facilities.ts

`Facility` is the TypeScript equivalent of your backend `FacilityResponse` DTO. It describes the JSON fields that the browser expects. `FacilityStatus` permits only the strings `ACTIVE` and `INACTIVE` in TypeScript code. It does not validate a server response at runtime.

`FacilityPage` matches Spring's `content` array and `page` metadata. `FacilityInput` describes the fields sent when creating a facility. The response and input differ: the server decides the ID and ownership.

`listOwnerFacilities` makes the GET request to `/api/v1/facility/owner/facilities`. `await` waits for its response without blocking the browser UI. `response.json()` reads the response body. `Promise<FacilityPage>` means the function returns a result that becomes available later.

The existing `auth.request` handles credentials, token refresh and HTTP errors. This helper does not decide who owns a facility; the backend does. The public helper `listFacilities` remains separate and is not used by the owner pages.

## 2. Follow the request: components/owner/useFacilityPage.ts

A custom hook is a function that groups reusable React behavior. Here, it fetches a page and exposes `data`, `loading`, `error` and `reload` to a component.

- `useState` stores information between renders. Calling its setter asks React to render again with the new value; changing an ordinary local variable would not do that.
- `useEffect` starts the request after rendering and runs again when its dependencies change.
- `page` is the requested page number. The API uses zero-based pages, so page 0 is the first page.
- `revision` changes after successful creation, editing or status changes; `retry` changes when the user clicks Try again. Both trigger another load even if the page number is unchanged.
- `key` identifies which load the stored result belongs to. If the result belongs to an older load, the hook exposes loading instead of displaying the old page under the new page number.
- `AbortController` cancels an old request when the user leaves the page or a new load starts. The `signal.aborted` checks also prevent a late response from updating state.
- `try/catch` converts a request failure into a message the page can display. Cancelling a request is not shown as an error to the user.

This is UI state, not database state. The backend remains the source of truth.

## 3. Read the page: pages/owner/FacilitiesPage.tsx

The page owns the current page number, create-dialog state, and selected records for editing or changing status. It calls the hook and decides what to display: a loading message, error with retry, empty state, or facility list.

The HTML-looking syntax is JSX. For example:

```tsx
<FacilityList facilities={data.content} onEdit={openEditDialog} onChangeStatus={openStatusDialog} onAddCourt={openCourtDialog} />
```

`FacilityList` is a React component. `facilities` is a prop: data passed from a parent to a child, similar to passing an argument to a function. The braces mean “evaluate this JavaScript expression.”

An event handler such as `onClick={() => setPage(value => value + 1)}` runs when the button is clicked. It passes a function rather than changing the page while rendering. The setter receives the previous page number and returns the next one.

When a write succeeds, `saved()` closes the dialog, shows a success message and increments `revision`. Creation also resets the page to 0; editing keeps your current page. The hook then fetches the list again. Write success and list refresh failure are separate: a failed refresh must not cause another POST or PATCH.

## 4. Read the display: components/owner/FacilityList.tsx

This component receives facilities and renders them. It does not fetch data or decide permissions. Separating display from fetching makes both easier to read and test.

`facilities.map(...)` turns each record into JSX. `key={facility.id}` gives React a stable identity for that row or card. A database ID is better than an array index because pagination and insertion change positions.

There are two layouts: a desktop table and mobile cards. CSS hides the unused layout, including from the accessibility tree. Both use the same records. `FacilityStatusBadge` renders a dot and visible text, so the user does not need to distinguish colors to understand the status.

## 5. Read a few Tailwind classes

The `tw:` prefix keeps these utilities distinct from existing CSS class names. Each utility does one styling job:

| Class | Meaning |
| --- | --- |
| `tw:flex` | Arrange children with flex layout |
| `tw:gap-4` | Add spacing between children |
| `tw:text-sm` | Use the small text size |
| `tw:rounded-full` | Give the status badge fully rounded corners |
| `tw:hidden tw:md:block` | Hide by default; show as a block at the medium breakpoint and above |
| `tw:md:hidden` | Hide at medium widths and above |

`src/facility-tailwind.css` imports theme and utilities without Preflight, Tailwind's global reset. This preserves the existing styles on the landing page, authentication forms and owner shell. Existing `owner-*` classes still style those parts.

## Trace one action: Next page

1. You click Next in FacilitiesPage.
2. `setPage` changes the page state.
3. React renders again. The hook sees a new request key and exposes loading.
4. The effect calls `listOwnerFacilities` with the new page number.
5. The backend authenticates the owner and returns their facility page.
6. `setResult` stores that response and triggers another render.
7. The page passes `data.content` to FacilityList; the rows/cards update.

## Small exercises

1. Find which field controls the total facility count. Why is `content.length` not the total?
2. Follow Try again to `reload`, then `retry`, then the effect. Why is no browser reload necessary?
3. Find the status badge's color selection. Change a color locally and verify the Active/Inactive text still communicates the status.
4. Explain why filtering the public list in JavaScript would not replace the owner-only API.

Browser tests use mocked HTTP responses. They verify UI behavior and request contracts, not real database ownership enforcement. The backend has its own PostgreSQL tests.

## F2: Read the Edit flow

Read these files in this order: FacilityList.tsx -> FacilitiesPage.tsx -> FacilityFormDialog.tsx -> api/facilities.ts.

### The button sends an event upward

FacilityList receives an `onEdit` prop from the page. Clicking Edit runs `onEdit(facility)`. A callback prop is a function passed to a child so the child can notify its parent. The list displays the button only when `canEdit` is true, but the backend still checks ownership independently.

In FacilitiesPage, `openEditDialog` stores the chosen record in `editing`. React renders again and mounts FacilityFormDialog with that record as its `facility` prop. No public detail request is needed: the owner-list response already supplies the editable fields, including inactive facilities.

### The dialog owns a draft

`values` is a separate state object containing only name, address, area and timezone. The original `facility` prop stays unchanged. This separation lets Cancel discard the draft and lets us compare original values with edited ones.

An input uses `value={values[field.name]}` and `onChange` to update state. This is a controlled input: React state supplies its visible value. `setValues(previous => ({ ...previous, [field.name]: ... }))` copies the previous object and replaces one field. The spread syntax preserves the other three fields; the computed property chooses which field changed.

The dialog has two modes. With a `facility` prop it edits; without one it creates. Both modes reuse the same labels, required-field checks, length limits and error display. `key={editing?.id ?? 'create'}` on the dialog ensures selecting a different facility creates fresh form state rather than carrying over another draft.

### Only changed fields go to PATCH

`getFacilityChanges` walks an explicit list of editable fields. For example:

```ts
// Original name: "Harbour Sports Centre"
// New name: "Harbour Courts"; other values unchanged
// PATCH body:
{ name: 'Harbour Courts' }
```

The helper omits timezone when it has not changed and leaves untouched server whitespace alone. This avoids accidentally rewriting other fields. `Partial<FacilityInput>` means each property of FacilityInput is optional, which matches a PATCH request.

`updateFacility` allowlists the fields again before serializing JSON, so a response object cannot accidentally send id/status/ownerId. It awaits the backend's 200 JSON response. Create still uses POST and its empty 201 response.

### Submitting and handling errors

The form's `onSubmit` calls `submit`. `preventDefault()` stops a normal browser form navigation. The handler validates values, sets `saving`, and awaits create or update. `saving` disables inputs, Cancel and Save; a ref called `submitting` immediately blocks a second submit and Escape while the request is pending. State controls the display, while a ref holds a mutable value that does not itself trigger rendering.

Save is disabled when editing has no changes. Errors do not reset `values`:

| Response | What the form does |
| --- | --- |
| 400 | Displays backend field validation |
| 403 | Explains permission loss and keeps the draft |
| 404 | Keeps the draft, disables Save and offers an explicit close-and-reload action |
| 409 | Explains the duplicate name/address conflict |
| 422 | Explains the timezone-history rule; restoring the original timezone lets other edits be submitted |

`finally` clears the saving flags after success or failure. `onSaved` runs only after a successful write, outside the error handler. The page then announces success and refreshes the list. If that GET fails, Try again repeats only GET, never PATCH.

### Keyboard and focus

The native dialog opens with `showModal()` and focuses Facility name. Closing without saving returns focus to the Edit/Add button. After a successful save, list refresh removes the old row temporarily, so the page moves focus to its stable heading instead. A tall dialog can scroll; its fields and action buttons remain keyboard-accessible.

Both dialogs use `useLayoutEffect` for opening and cleanup. Unlike the fetching hook's `useEffect`, this runs during React's DOM update before the next paint. Closing the dialog and restoring its opener must finish before the page's scheduled heading focus; otherwise late cleanup can steal focus after saving.

### Trace one complete edit

1. Click Edit on a facility row/card.
2. FacilityList calls the page's `onEdit` callback.
3. The page stores the record and mounts a prefilled dialog.
4. Typing updates the dialog's draft state.
5. Submit computes changed fields and sends PATCH through `auth.request`.
6. Your backend validates authentication, ownership, fields and timezone history, then commits or rejects.
7. On success, the dialog passes the server's saved name to the page.
8. The page closes the form and refreshes the owner list. On rejection, the form stays open with your draft.

Try reading the 422 branch and explaining why the frontend does not permanently disable the timezone input in advance. Then find the browser test proving that a failed list refresh does not submit the edit twice.

## F3: Trace a status change

Read `FacilityList.tsx`, `FacilitiesPage.tsx`, `FacilityStatusDialog.tsx`, then `changeFacilityStatus` in `api/facilities.ts`.

1. The list shows Deactivate for ACTIVE records and Activate for INACTIVE records. Actions require `canEdit`; the backend still checks permission on every write.
2. Clicking the action passes the facility to the page's `openStatusDialog`. The page stores it in `changingStatus`, which mounts the confirmation dialog.
3. The dialog derives `targetStatus` from the current record. It names the facility and explains the effect. Cancel receives initial focus; opening or dismissing the dialog sends no PATCH.
4. Confirming calls `submit`. The immediate `submitting` ref prevents duplicate writes; `saving` disables buttons and changes the visible label while awaiting the response.
5. `changeFacilityStatus` sends only `{ status: targetStatus }` to `PATCH /api/v1/facility/{id}/status`. Its `Promise<void>` means there is no result value. HTTP 204 has no JSON body, so the helper does not call `response.json()`.
6. On success, `onChanged` calls the page's `statusChanged`. It announces success, closes the dialog and increments `revision`. The hook fetches the owner list again; badges come from that response.

The frontend never guesses whether bookings permit deactivation. Your backend checks BR-09 and returns 409 if confirmed bookings have not ended. The dialog explains that conflict and leaves the displayed status unchanged. Permission loss (403) or a missing facility (404) requires reloading the list.

A network/server failure can leave the result uncertain: the server might have committed before its response was lost. The dialog therefore asks you to reload before trying again. Separately, if PATCH succeeds but the following GET fails, the page keeps the success message and offers Try again for GET only. It does not repeat the successful PATCH.

Learning exercise: follow `onChangeStatus` from the list to the page, then `onChanged` back from the dialog. These callback props let a child report an event while the parent owns page state. Find the browser tests that count status requests and prove a refresh retry does not send a second write.

## F4: Verify what you read

From `frontend`, run `npm test` for request/session contracts, `npm run build` for TypeScript and production bundling, `npm run lint` for static checks, and `npx playwright test --workers=1` for browser behavior. The browser suite uses API fixtures, including forbidden and conflicting responses. It verifies frontend behavior, not PostgreSQL rules or actual JWT/cookie delivery.

In `tests/e2e/owner.spec.ts`, read the mobile keyboard scenario. It edits a facility on page 2, confirms a status change using the keyboard, checks focus inside the dialog, and verifies that both changes keep the current page. Compare its request assertions to the two API helpers.

For a real-backend smoke check, use a disposable facility belonging to an existing local owner test account. Create it, edit its address, deactivate it, reactivate it, and reload the page to confirm persisted data. Check the browser Network panel for a changed-field edit payload and an empty 204 status response. Use existing controlled booking test data to check the 409 branch; do not create bookings on real customer records for this exercise. This smoke check has not been run here: no backend was listening on the default port 8080 during F4 verification.
