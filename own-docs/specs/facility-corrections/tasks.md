# Facility corrections tasks

Status: complete and developer-verified on 2026-12-16. The user confirmed "i have verified" and authorized commit/push. All implementation and verification work is finished: 90 backend tests passed, including 27 PostgreSQL tests.

- [x] T1: Secure status endpoint with authenticated identity, OWNER role and ownership checks; test unauthorized calls and unchanged data. User authorized proceeding to T2.
- [x] T2: Secure owner list, correct missing-resource responses and expose facility status; implemented and tested. User authorized proceeding to T3-T5.
- [x] T3: PostgreSQL Testcontainers/Flyway harness, clean V1-V7 migration, entity validation, database uniqueness and half-open booking exclusion tests. Developer accepted.
- [x] T4: Requested status transitions, injected Clock boundaries, preserved ownership and history, facility-lock serialization. Developer accepted.
- [x] T5: Booking/blackout timezone history checks, 422 rejection, unchanged-zone allowance, atomic rollback and concurrent history rechecks. Developer accepted.

For every task: acceptance criteria satisfied, relevant tests passed, security/data integrity reviewed, progress updated, limitations reported, and developer review completed before marking done. Do not mark skipped or blocked tests passed.
