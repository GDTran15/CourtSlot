# CourtSlot development progress

## 2026-12-16 update: facility frontend F2

User authorized continuing after F1 with F2. F2 is implemented and tested, awaiting developer acceptance; F3/F4 remain pending.

- Replaced CreateFacilityDialog with FacilityFormDialog shared by create/edit. Edit uses owner-list records, including inactive facilities, and keeps a separate controlled draft. Required/max-length validation, unchanged-save disabling, immediate double-submit protection, Escape/cancel guards and focus restoration are included.
- Added getFacilityChanges and updateFacility helpers. PATCH contains changed allowlisted fields only; untouched values, status, IDs and owner fields are not copied into the request. The saved name comes from the backend response.
- Added canEdit-gated actions to desktop rows/mobile cards. Permission, field-validation, duplicate, missing-resource and timezone-history errors preserve inputs. A 404 disables Save and offers explicit close-and-reload; restoring the original timezone after 422 permits other edits.
- Successful writes and subsequent list refresh are separate. Refresh failure leaves the success notification visible and retries GET only. Creation still resets to page zero; edits keep the current page.
- Verification: npm test passed 13 tests; npm run build and npm run lint passed; full `npx playwright test --workers=1` passed 12 scenarios with no exclusions/skips. Enabled and updated the prior edit-flow test. Added tests for 422/inactive edit, 404 reload, 403 and 400/409 preserved inputs, successful-write/failed-refresh separation, canEdit, whitespace validation, saving guards and keyboard focus. An older create assertion initially matched both name and action cells; targeting the new Edit button resolved it.
- Desktop list, timezone-conflict dialog and mobile form screenshots inspected. Tests use HTTP mocks; no real-backend E2E or user data mutation is claimed. Backend unchanged. Diff reviewed for payload scope, stale-draft isolation, retry behavior and task boundaries. No commit/push performed.
- Extended frontend/docs/facility-frontend-guide.md with the full Edit flow, controlled inputs, callback props, state vs ref, Partial DTOs and error handling. README updated; F1's temporary browser-test exclusion removed.

## 2026-12-16 update: facility frontend F1

User approved F1 after reviewing the facility-frontend design and plan. F1 is implemented and tested, awaiting developer acceptance; F2-F4 remain pending.

- Added Tailwind 4.3.5 with its Vite plugin, prefixed utilities and no Preflight to preserve existing global CSS. No backend changes.
- Facility TypeScript response now includes timezone, canEdit and ACTIVE/INACTIVE status. Added a dedicated listOwnerFacilities helper; both owner pages use it through useFacilityPage. Public listing remains separate.
- Replaced the shared-directory management view with My facilities, an owned count, desktop table/mobile cards, readable status badges and timezones. Retained create, pagination, loading, empty, retry and success behavior. Owner overview now uses ownership-specific copy and status badges.
- Kept list fetching/cancellation in a readable hook, page coordination in FacilitiesPage and display in FacilityList/FacilityStatusBadge. Added frontend/docs/facility-frontend-guide.md explaining DTOs, hooks, JSX/props, events and Tailwind with a Next-page walkthrough. README now matches the current backend/UI.
- Verification: npm test passed 11 tests; npm run build and npm run lint passed. `npx playwright test --workers=1 --grep-invert "owner edits only"` passed 6 scenarios: owner create/list/pagination/session behavior, customer/guest denial, empty state, delayed loading and mobile retry/dialog dismissal. Desktop and mobile screenshots inspected. One intermediate browser rerun exposed an ambiguous status selector during refresh; naming the success region and targeting it fixed the test.
- Browser tests use HTTP fixtures, including a separate public list to detect accidental use; this is not a real-backend end-to-end run. The pre-existing edit test remains excluded because edit is F2, so the full browser suite is not claimed green. No production or local user records were mutated for testing.
- Reviewed endpoint scoping, stale-response cancellation, status text accessibility, empty-body create handling and scope boundaries. No edit/status controls added before their tasks. No commit or push performed for F1.

## 2026-12-16 developer acceptance

The user confirmed "i have verified" and requested a conventional commit and push to GitHub. Facility corrections T1-T5 are now Done under the project definition of done. The 90-test verification evidence and remaining out-of-scope limitations below still apply. Earlier pending-review statements describe historical checkpoints.

## 2026-12-16 update: facility corrections T3-T5

The user's "finsh T3 T4 and t5" authorized sequential completion without intermediate approval pauses and accepted continuation after T2. T3-T5 are implemented and verified; final developer acceptance remains pending. Earlier entries below describe historical checkpoints.

### T3: PostgreSQL verification

- Added Spring Boot-managed Testcontainers PostgreSQL/JUnit dependencies (resolved version 2.0.5). FacilityPostgresTest starts an isolated PostgreSQL 17 Alpine container and overrides the test datasource; Flyway runs V1-V7 and Hibernate validates mappings. Docker is required; unavailable Docker is not silently skipped.
- Clean migration/entity validation passed before T4 implementation. Final tests also exercise actual facility uniqueness and booking overlap exclusion, including allowed half-open adjacency. No applied migration was edited.
- CourtBlackout's missing package declaration was fixed in T5 to enable entity scanning and its history repository; the final PostgreSQL run validates that mapping too.

### T4: Facility status transitions

- Renamed the service operation to changeFacilityStatus and updated its controller/interface call sites. ACTIVE and INACTIVE are honored. Only INACTIVE checks CONFIRMED bookings with endsAt > injected Clock instant, across all courts in the facility.
- Preserved transactional facility locking and role/ownership enforcement; changes are persisted by JPA dirty checking. Existing bookings and cancellation history are retained.
- PostgreSQL tests verify deactivation/reactivation/repeated states, activation with unfinished bookings, future and ongoing blockers, exact end boundary, ended/cancelled exclusions, other-facility isolation, invalid status requests and authorization.
- A coordinated transaction test observes an actual PostgreSQL lock wait using pg_blocking_pids, commits a booking under the facility lock, then verifies waiting deactivation sees it and returns 409.

### T5: Timezone history protection

- A changed timezone checks for any booking or stored blackout across the facility under the existing facility write lock. Historical/cancelled bookings count. Conflicts return the approved 422; unchanged or omitted timezone remains allowed.
- Added booking/blackout repository existence predicates and corrected the blackout entity package. No new mutation APIs or schema changes.
- PostgreSQL tests cover past/future confirmed/cancelled bookings, past/future blackouts on another court in the same facility, other-facility isolation, successful changes without own history, unchanged/omitted timezone, and rollback of name/address/area/timezone/updatedAt after a rejected multi-field PATCH.
- Coordinated lock tests prove a waiting timezone PATCH rejects after a booking or blackout writer commits history under the facility lock.

### Final verification and limitations

- `mvn -Dspring.profiles.active=test test`: PASS, 90 tests, 0 failures/errors/skips, including 27 real PostgreSQL tests. Main and test sources compile. Evidence: backend/courtslot-backend/target/facility-final-regression.log and target/surefire-reports/.
- Earlier sequential checks: clean PostgreSQL harness 1/1 passed; T4 PostgreSQL checks 12/12 passed; initial T5 checks 24/24 passed before final validation cases brought PostgreSQL coverage to 27.
- `git diff --check` passed. Implementation reviewed for all service call sites, authorization-before-mutation, transaction/lock scope, history query scoping, response semantics and schema preservation. Existing uncommitted work was preserved; no commit or deployment made.
- Legacy H2 enum DDL and JVM agent warnings remain in the existing suite. They do not affect the successful PostgreSQL migration and validation run and are not substituted for PostgreSQL evidence.
- These lock tests represent compliant scheduling writers using real transactions; booking/blackout mutation endpoints remain outside scope. They do not certify full booking-vs-blackout API concurrency, idempotency, cancellation policy, or DST scheduling behavior for unimplemented features. No full-stack/UI tests were run for these backend-only corrections.

## 2026-12-16 update: facility corrections T2

The user's "continu with task 2" accepted the T1 checkpoint and authorized T2. T2 is implemented and tested, awaiting developer review before T3.

- Owner-list controller passes authenticated JWT identity directly; service enforces OWNER before repository access. Owner scoping remains in the repository query and includes inactive facilities.
- Missing facility detail and status targets now use the same 404 ResponseStatusException as ordinary facility PATCH. This correction is confined to facility code; unrelated resource exceptions are unchanged.
- FacilityResponse now includes persisted status via the shared mapper; existing fields, routes and pagination envelopes remain intact.
- Added five regression tests for missing detail/status targets, owner-list 401/403, isolation with two owners and both statuses, empty owner lists, and public ACTIVE-only listing with explicit nonempty status assertions. Extended existing PATCH/detail assertions to check status.
- Verification: `mvn -Dspring.profiles.active=test -Dtest=Facility*Test test` passed: 44 tests, 0 failures/errors/skips, including 20 FacilityUpdateIntegrationTest cases. Main/test compilation and `git diff --check` passed. Evidence: backend/courtslot-backend/target/facility-t2-test.log and target/surefire-reports/.
- Reviewed all FacilityResponse constructor call sites and the controller/service authorization path. Existing H2 enum DDL warnings remain; these results do not certify PostgreSQL schema, locking or concurrency. PostgreSQL Testcontainers verification remains T3.
- T3-T5 remain unstarted. Status transition behavior and timezone-history protection remain pending T4/T5. No schema, dependency or frontend changes; no commit made.

## 2026-12-16 update: facility corrections T1

The user approved the facility-corrections specification and plan. T1 is implemented and tested, awaiting developer review before T2; it is not yet marked Done. The older audit below is historical and remains unchanged.

- Status controller now derives ownerId from the authenticated JWT and passes it through the service contract.
- Status service enforces OWNER and checks facility ownership after acquiring the existing facility lock, before booking queries or mutation. Existing uncommitted changes were preserved.
- Added four test cases covering a foreign OWNER, CUSTOMER, CUSTOMER assigned as facility owner (role independent of ownership), and missing/invalid authentication. Denials assert the persisted facility remains ACTIVE.
- Verification: `mvn -Dspring.profiles.active=test -Dtest=FacilityUpdateIntegrationTest test` passed: 15 tests, 0 failures/errors/skips. Main and test sources compiled. `git diff --check` passed. Evidence: backend/courtslot-backend/target/surefire-reports/com.courtslot.courtslot_backend.facility.FacilityUpdateIntegrationTest.txt.
- Initial sandboxed Maven run could not access dependencies; the authorized escalated run succeeded. Existing H2 enum DDL warnings remain. This is authorization regression evidence only, not PostgreSQL constraint/concurrency verification or successful status-transition coverage; those are T3/T4.
- Implementation review: checked all status service call sites and verified the role/ownership checks precede booking access and mutation. No schema or dependency changes. No commit made.
- T2-T5 remain: owner reads/404/status response, PostgreSQL harness, status transitions/Clock boundaries, timezone history protection. The existing always-INACTIVE status behavior remains pending T4.

Audit date: 2026-12-11 (Australia/Sydney).
Repository baseline: `02d8d3c` (`feat(owner): add facility management workspace`), plus existing uncommitted facility PATCH work and ignore-rule changes.
Status: **P0 foundations partially implemented; specification review and P0 core gate remain open.**
This report records evidence, not developer acceptance. No application code, dependencies, migrations, or configuration were changed during this audit. No commit was made.

## 1. Sources and approval status

- Read all 710 lines of [CourtSlot_PRD.md](../codex/docs/CourtSlot_PRD.md), version 1.0 AI-ready draft, referencing baseline v2.0 (2026-11-19). Its header explicitly says proposed, not mentor-approved or code/test-verified.
- The latest project instructions supplied in chat replace earlier instructions. Follow their spec -> questions -> plan -> tasks -> one approved task workflow. The older agent prompt embedded in PRD section 18 does not override them.
- Root `AGENTS.md`, `docs/PRD.md`, `docs/DECISIONS.md`, and `specs/` were absent at inspection. `codex/AGENTS.md`, `codex/docs/DECISIONS.md`, and `codex/docs/PROGRESS.md` exist but are empty.
- `/codex/` is intentionally ignored by Git. Consequently the only available PRD is local-only and will not accompany a fresh checkout. This report is saved at the canonical `docs/PROGRESS.md` specified in the current instructions; the empty ignored progress file is not another maintained tracker.
- The original S1 DOCX and S2 PDF referenced by the PRD were not present. This audit compares against the supplied PRD; it cannot independently validate its transcription of those sources.
- Existing `docs/superpowers/plans/` files document previous implementation work, are ignored, and are not approved feature specifications. Their checked boxes do not establish PRD completion.
- Refresh/logout and owner-only facility updates were explicitly requested earlier in this conversation. Record that provenance when reconciling D8d; do not silently remove refresh merely because the PRD proposes a simpler P0 default.
- D1-D7 and D8 remain unrecorded in an approved decision log. User-supplied critical invariants remain mandatory even where the draft labels surrounding details provisional.

## 2. Product understanding and architecture review

P0 delivers a customer journey from active court search through dynamic availability, booking, history and cancellation, and an owner journey through facility/court management, weekly hours, blackouts and owner-scoped booking reporting (FR-01-FR-12). Booking must use one court and a dynamic half-open interval, not a persisted slot ID. PostgreSQL constraints and service transactions protect correctness; browser availability is advisory. Pricing is calculated and snapshotted on the backend. Cancellation preserves history. P1 cache/email and P2 Kafka remain outside the current work.

The proposed modular monolith is appropriate for the stated single-developer MVP. Preserve the existing domain-oriented structure and controller -> service -> repository separation. Keep service transactions, DTO boundaries, PostgreSQL/Flyway, and React/TypeScript. A facility-first lock serializes schedule changes within a facility; this is an explicit correctness/throughput trade-off for the MVP, not a reason to introduce Redis locks or microservices (PRD sections 7-10, NFR-02/04).

Architecture dependencies are not yet satisfied: the repository has no operational booking, availability, idempotency, hours or blackout service, and no PostgreSQL integration harness. Schema/entity existence alone is not implementation of the corresponding business flow.

## 3. Repository structure verified

| Area | Observed structure | Assessment |
|---|---|---|
| Backend | `backend/courtslot-backend`, Java 21, Spring Boot 4.1.2, Maven; auth/facility/court/booking/user/token/security packages | Modular monolith foundation present; retain it |
| API layers | Controllers/services/repositories for auth and facility; DTOs at HTTP boundaries | Good separation in implemented areas; other domains mostly models |
| Database | PostgreSQL driver, Flyway V1-V7, production `ddl-auto: validate` | Intended source of truth matches stack; clean PostgreSQL migration not verified here |
| Frontend | `frontend`, React 19, TypeScript, Vite, React Router; API helpers and owner pages | Present; CSS is handwritten, Tailwind is not installed despite specified stack |
| Local infrastructure | Backend-local `docker-compose.yaml`, PostgreSQL 17 Alpine, persistent volume, loopback port 5433 | DB-only Compose; no full-stack container setup or deployment evidence |
| Tests | JUnit/Spring tests using H2, Node frontend tests, Playwright using mocked HTTP routes | Useful existing coverage; not real PostgreSQL concurrency or full-stack E2E |
| CI | `.github` contains modernization tooling; no `.github/workflows` pipeline found | CI not implemented |
| Documentation | Frontend README; ignored PRD and older plans; no root README or feature specs | SDD sources need reconciliation and version control |
| Optional infrastructure | No Redis/Kafka implementation found | Correctly deferred |

No `court_slots` schema or fixed `slotId` booking model was found. Landing-page references to a "slot" are marketing text, not evidence of a persisted fixed-slot design.

## 4. Requirement progress ledger

Status meanings: **partial** = useful code exists but acceptance gaps remain; **draft** = uncommitted/incomplete work; **not implemented** = no operational flow found; **deferred** = outside current P0 scope. No row is marked Done without developer review.

| Requirements / proposed roadmap group | Current evidence | Status / remaining gate |
|---|---|---|
| D01-D03, PRD sections 14/16 | PRD available locally; no approved decisions, API spec or feature spec/plan/tasks | Review pending; this audit is the D01 input, not its approval |
| D04-D05, DR-01-07, T03 | V1 users, V2 refresh tokens, V3 facilities/hours, V4 courts/blackouts, V5 bookings, V6 idempotency, V7 facility uniqueness | Partial: PostgreSQL migration, direct constraints and entity compatibility unverified |
| FR-01, D06-D07, T01-T02 | Sign-up/sign-in/me/refresh/logout; BCrypt; JWT verification; role checks; lifecycle tests | Partial: contract differences, incomplete T01 normalization/concurrency coverage, no owner signup contract |
| FR-02, S01, T02/T11 | Owner-authenticated create, validated fields, duplicate constraint, paginated shared list; draft ownership-checked PATCH | Partial/draft: no owner-only list/detail/status flow; inactive filtering and timezone-history guard missing |
| FR-03, S02 | Court entity and schema with facility/number uniqueness and nonnegative price constraint | Models/schema only; no create/update/status APIs or price snapshot behavior |
| FR-04, S03 | FacilityHour model and weekly-hours constraints | Models/schema only; no atomic hours API, booking revalidation or locking flow |
| FR-05, S04-S05 | Blackout table and Java model | Models/schema only; package defect noted below; no authorized mutation/read flow or cross-write race protection |
| FR-06, U01/T22 | Static pickleball landing and auth pages | Search/detail not implemented; public facility list is not court search |
| FR-07, B01-B02/T04-T06/T12-T14 | No availability service or injected Clock found | Not implemented; no DST/grid/lead-time/horizon tests |
| FR-08-FR-10, B03-B06/T07-T11/T15-T17 | Booking model and V5 `[)` CONFIRMED exclusion/cancellation constraints | No booking/history/cancel API or transaction; core invariants not exercised |
| FR-11, I01-I05/T18-T21 | Idempotency model and V6 user/key and booking uniqueness/status checks | No atomic claim/hash/replay implementation or concurrent/rollback tests |
| FR-12, U04/T23 | `/owner` welcome page and recent facilities | Owner landing exists; booking dashboard/aggregate does not |
| Owner UI, U03/T25 | Login routing, responsive nav, directory, create dialog, API errors, refresh/logout | Partial; shared directory, no edit/status/court/hours/blackout management; mocked browser tests only |
| Q01-Q03, T24-T25 | Node tests, Playwright fixtures, springdoc dependency | Partial test/tooling foundation; real journeys, reviewed OpenAPI/error schema and CI missing |
| R01-R05/F01-F05, T29 | Local DB Compose and frontend setup notes | Release gate not met; no verified cloud URL, smoke, complete README/report/video |
| FR-13-FR-15, T26-T28 | No implementation | Deferred P1/P2; do not start before required P0 gates |

Roadmap ID-to-description mappings above follow the PRD's explicitly proposed mapping, not an independently supplied original task tracker. Do not infer a completion percentage from partial rows.

## 5. Conflicts, missing requirements and risks

### Must resolve before resuming facility update

1. **Timezone changes can break history semantics.** The draft `FacilityServiceImp.updateFacility` changes timezone without checking any booking/blackout history. PRD section 4.1 and AC-02b prohibit this once either exists. It locks the facility only; scheduling writes must share the approved facility-before-court protocol. Do not call this draft complete (FR-02, section 9.1, D8f, T11/T17).
2. **Public and management reads are conflated.** `getFacilities` uses `findAll`, so public results include INACTIVE records if they exist. The owner page displays all owners' facilities rather than the owner's administrative list. Public discovery can legitimately contain other owners' ACTIVE facilities; it must not substitute for an owner-scoped management endpoint. Dedicated reads for inactive management are an unresolved D8c contract proposal (FR-02/06, section 11.1).
3. **Endpoint and response differences need an explicit compatibility choice.** Current `/facility` is singular; PRD uses `/facilities`. Current auth uses `/sign-up` (204), `/sign-in` and `{token}`; PRD uses `/register` (201), `/login`, with fuller DTOs proposed. `/me` currently returns email/createdAt, omitting the identity/role required by FR-01. List output is Spring `content` plus nested `page`, versus the proposed `items` envelope. Draft `canEdit` is an unreviewed response addition. Do not silently rename working routes (D03/D8i).
4. **Validation policy differs.** Existing invalid facility timezone returns 400, whereas AC-02a specifies 422. ZoneId validation also accepts fixed offsets, which is broader than IANA region IDs. Facility area is 64 characters in code/schema versus DR-02's 100. PATCH null/unknown-field rules are implemented in a draft DTO but have no reviewed spec (D3/D6/D8i).
5. **Edit UI is absent.** No frontend PATCH helper or edit form exists; the added browser test is red. Earlier frontend README statements about no edit endpoint also need revision when the draft becomes approved/shipped.

### Foundation and architecture gaps

- **Database test confidence:** `pom.xml` has H2 but no Testcontainers dependency. The test profile disables Flyway and generates schema. Passing tests emit DDL errors for `booking_status` and `idempotency_status`, so they do not even establish that the booking tables are available under H2. `FacilityUniquenessMigrationTest` applies only V7 to a minimal H2 table; it does not prove V1-V7 on PostgreSQL. A mocked PostgreSQL exception-handler test is not a real PostgreSQL constraint test (T03/T15-T21).
- **Schema drift:** V1 allows null role and lacks the trim/lower email CHECK required by DR-01. V4 permits null court sport/status/timestamps and lacks a status CHECK. V3 area length differs as noted above. V5 does contain the intended GiST `tstzrange(...,'[)')` exclusion for CONFIRMED; this is positive static evidence, not a successful migration run. Any fixes require new migrations, never edits to applied V1-V7.
- **Entity discovery:** `court/model/CourtBlackout.java` has no package declaration. It is outside the application package scanned by default; this must be corrected and verified before treating the blackout model as operational (FR-05/DR-05).
- **Registration gap:** normalization exists, but the duplicate-email check is a precheck followed by insert; the global handler only maps the named facility constraint. Concurrent duplicate registration is not proven to return 409. Mixed-case/whitespace normalization is not covered by the existing registration integration tests; validation runs before service trimming (AC-01a/T01).
- **Owner provisioning:** registration always creates CUSTOMER. The misleadingly named `AdminBootstrapService` actually creates OWNER; there is no ADMIN role. Decide demo owner provisioning versus self-signup rather than interpreting these class names as an admin feature (D8d).
- **Auth scope:** refresh/logout were user-requested and implemented; the PRD's no-refresh default is a proposal needing reconciliation, not grounds for deletion. Google OAuth configuration/dependencies and a placeholder UI button exist although PRD section 2 excludes unapproved OAuth. No end-to-end OAuth completion was verified.
- **Security defaults:** current resource routes have JWT/role checks, but `SecurityConfig.anyRequest().permitAll()` means new domains will need deliberate authorization. Existing auth tests do not certify every future API. No private `.env` values were read or reproduced in this audit; this is not a full secret-history/security audit.
- **Stack/UI drift:** frontend uses ordinary CSS rather than specified Tailwind. Product copy focuses on pickleball, while PRD describes multi-sport search and the Java sport enum currently contains PICKLEBALL/BADMINTON. Confirm the vocabulary and scope before implementing search (D8h).
- **Reproducibility/observability:** no root README, full-stack Dockerfiles, GitHub Actions pipeline, reviewed machine-readable contract or trace-ID error contract found. Base config requires a local `.env`; fresh-checkout/CI configuration needs validation. Do not equate the springdoc dependency with reviewed API documentation (NFR-08/09).
- **No full-stack acceptance evidence:** Playwright intercepts `/api/v1/**`; useful UI regression coverage, but not T24/T25 or actual cookie/database integration. Production owner components call real API helpers; mocked tests do not mean the application itself uses a mock backend.

## 6. Decisions for developer review

The following recommendations are **proposals only**. No approvals are inferred from existing code. Record confirmed choices in `docs/DECISIONS.md` with date, rationale and affected requirement IDs.

| Decision | Proposed review position / options | Blocks |
|---|---|---|
| Document location | Recommend reviewed canonical files in root `docs/` and root `AGENTS.md`; keep local Codex tooling ignored. Alternative: explicitly change canonical paths and tracking policy | Repeatable SDD review |
| D1 | Confirm >=60m lead time and 30x24h horizon; settle end boundary under D8b | B01/availability |
| D2 | Retain 1-4 elapsed whole hours on the opening-instant 60m grid | Booking/time rules |
| D3 | Confirm IANA timezone, Sydney default, one interval/day, no overnight, absent weekday closed; define permitted UTC spelling | Hours/DST/facility |
| D4 | Confirm facility area and normalized court sport/name/number; reconcile DR lengths | Schema/search |
| D5 | Retain atomic success-only idempotency, user/key scope, 200 replay of current state | Booking transaction |
| D6 | Confirm 400 syntax, 422 business validation, 409 conflicts, 403 ownership, repeated cancel 200 | API/error handling |
| D7 | P0 first; Redis/email P1, Kafka P2, consistent with current instructions | Roadmap gate; budget remains unconfirmed |
| D8a | English UI/README and AUD are suggested, not approved currency requirements | Pricing/display |
| D8b | Choose start-only versus whole-interval horizon; recommend whole interval only if explicitly approved as a BR clarification | Grid/UI consistency |
| D8c | Approve separate owner inactive reads and ACTIVE-only public reads; choose inactive availability 200 empty versus 404 | Owner UI and discovery |
| D8d | Record existing refresh/logout approval; settle registration role provisioning, password policy, TTL/storage and OAuth exclusion | Auth contract |
| D8e | Confirm owner dashboard date/count semantics and cross-timezone behavior | Dashboard |
| D8f | Enforce no timezone change after booking/blackout history; confirm error code and hours protection for ongoing bookings | Facility PATCH/hours |
| D8g | Define blackout past/future/deletion policy and positive offset-aware interval limits | Blackout |
| D8h | Choose supported sports and area/name matching; reconcile pickleball-focused UI | Search/court DTOs |
| D8i | Review exact routes, list/error DTOs, allowlisted fields/sorts, null handling, 400/422 split, and name/address uniqueness policy | Auth/facility spec |
| D8j | Defer cache invalidation/notification retry decisions to approved P1/P2 work | Optional features only |
| D8k | Record actual compatible versions, owner seed/demo setup and hosting supporting btree_gist; do not upgrade during audit | Foundation/deployment |
| D8l | Explicit offsets, facility-zone display and exact precision; no silent rounding | Availability/booking |
| Tailwind | Keep current UI while planning an approved Tailwind alignment task, or explicitly approve a stack exception; no wholesale rewrite in this audit | Frontend stack compliance |

V7's global facility name/address uniqueness is already implemented following earlier facility work but not stated in DR-02. Record the business policy explicitly rather than expanding or deleting it during reconciliation.

## 7. Verification executed for this audit

Environment: Windows PowerShell, Java 21.0.2, local Node/npm, Microsoft Edge via Playwright. All results below are from this audit on 2026-12-11, against `02d8d3c` plus the current uncommitted draft. No production database or cloud service was changed.

| Command / working directory | Result | Evidence and limits |
|---|---|---|
| `mvn -Dspring.profiles.active=test test` / `backend/courtslot-backend` | PASS: 54 tests, 0 failures/errors/skips | `target/progress-audit-test.log`, `target/surefire-reports/`; includes 11 draft PATCH cases. H2/DDL warnings described above; not PostgreSQL validation |
| `npm test` / `frontend` | PASS: 10 tests | Auth/session helper and registration contracts, mocked fetch |
| `npm run build` / `frontend` | PASS | TypeScript and Vite production build, 44 modules |
| `npm run lint` / `frontend` | PASS | oxlint, exit 0 |
| `npx playwright test --workers=1 --global-timeout=60000` / `frontend` | FAIL overall: 3 passed, 1 failed | Owner login/create/restore/logout, customer route denial and mobile checks passed. `owner edits only their facilities and preserves values after errors` failed: expected one Edit button, found zero. Evidence in `frontend/test-results/owner-owner-edits-only-the-db6a8-eserves-values-after-errors/error-context.md` |

These generated artifacts are local/ignored; the aggregate results are preserved here. Maven/browser runs required sandbox escalation for dependency/process access. Warnings also include JVM agent and Node experimental type-stripping warnings. No tests were altered to make this audit pass.

Not run: real PostgreSQL Testcontainers, clean PostgreSQL Flyway migration, booking concurrency/exclusion/DST/idempotency tests, real-backend customer/owner E2E, cloud smoke, performance benchmark. The necessary harness/flows are absent. T01 and T02 have only partial evidence; T03 and T04-T25/T29 acceptance must not be marked passed from this run.

## 8. Proposed next smallest task — D01 decision reconciliation

**Do not resume application implementation yet.** First review the document locations, D1-D7 and the immediate D8c/D8d/D8f/D8i conflicts above. Preserve current work; neither reset the repository nor mark draft PATCH accepted.

Minimal next task, pending approval:

1. Establish reviewed canonical `AGENTS.md`, `docs/PRD.md` and `docs/DECISIONS.md` without converting draft suggestions into approvals.
2. Record actual decisions, explicit deferrals and rationale; preserve BR/FR/DR IDs and the invariants below.
3. Review D02 schema differences and D03 contract compatibility before approving new implementation tasks. Draft a narrow `specs/facility-update/spec.md`, then reviewed `plan.md` and `tasks.md`; record history/timezone, ownership and error behavior explicitly.
4. Make real PostgreSQL migration/constraint verification a dependency of subsequent data-integrity and locking implementation. After approval, implement only one task at a time; do not bundle all remaining facility management or booking work.

Affected files for the immediate task are documentation only. Moving/copying the PRD into version control improves reproducibility but requires an explicit canonical-source decision to avoid competing documents. Keeping existing route names saves compatibility work; aligning with PRD plural routes gives consistency but needs a reviewed transition plan. Neither option is approved by this report.

D01 review acceptance: developer can explain dynamic ranges versus fixed slots, `[)` adjacency, atomic key/booking replay, cancellation history, and conflicting owner edits; approvals/deferrals are written down; no affected implementation proceeds with unresolved requirements.

Five edge cases to carry into approved acceptance tests:

1. Same court 10:00-12:00 and 12:00-13:00 may coexist; 11:00-13:00 conflicts. Twenty competing same-range bookings yield one creation and nineteen conflicts (BR-04, T06/T15).
2. Cancellation at exactly 12h succeeds; at 11h59m59s fails. Repeated cancellation preserves `cancelled_at` even after the cutoff (BR-05/06, T08).
3. A lost response retried with the same key and normalized payload returns the same booking; changed payload returns 409; replay after cancel returns CANCELLED (FR-11, T18-T21).
4. Sydney 2027-04-04 10:00 local resolves to 00:00Z; ambiguous/nonexistent operating boundaries must follow the approved rejection policy (NFR-05, T13/T14).
5. A foreign owner PATCH returns 403 without mutation; changing timezone after historical bookings/blackouts is rejected; schedule changes racing booking creation must serialize under the same lock order (AC-02b, BR-08/09, T02/T11/T17).

**Review checkpoint:** audit delivered; developer review and decisions pending. P0 is not complete. No next implementation task has been started by this audit.
