# Facility corrections plan

Status: completed and developer-accepted on 2026-12-16. The user authorized completing T3-T5 together, then confirmed verification and authorized commit/push.

1. Secure status mutations first: pass authenticated owner ID through controller and service contract; enforce OWNER and ownership before querying bookings or changing status. Add focused authorization regression tests. Preserve the current facility lock.
2. Secure the owner list, map missing facility results to 404, and add persisted status to response mapping. Test 401/403, list isolation and response compatibility.
3. Establish PostgreSQL Testcontainers verification using existing Flyway migrations. Resolve actual harness or mapping failures narrowly; do not edit applied migrations. Current tests use H2 with Flyway disabled, and the prior offline Maven attempt could not resolve the Spring Boot parent.
4. Honor requested status. Use an injected Clock and enforce the unfinished CONFIRMED guard only for INACTIVE. Verify ongoing/future, ended/cancelled and exact end boundaries on PostgreSQL. Test facility lock serialization using coordinated transactions.
5. Protect timezone changes with booking and blackout existence queries under the facility lock. Correct CourtBlackout's missing package declaration if using its JPA repository. Test cancelled/past bookings, blackout history, unchanged timezone, and multi-field rollback on PostgreSQL.
6. Inspect the diff, run relevant checks, and record evidence and limitations in PROGRESS.md. Per the subsequent user instruction, complete T3-T5 sequentially and present the combined result for final developer review.

Expected files: facility controller/service/interface/mapper/response DTO; focused facility tests; narrowly scoped missing-resource handling; booking and blackout repositories; Clock configuration; CourtBlackout mapping if needed; Maven test dependencies and PostgreSQL test configuration; progress documentation.

Risks: enabling blackout entity scanning may reveal mapping drift; dependency availability and Docker may block execution. A passing isolated lock test does not establish correctness of future scheduling endpoints. Preserve all pre-existing uncommitted work.

## Verification commands

From backend/courtslot-backend with Java 21, Maven and Docker running:

- `mvn -Dtest=FacilityPostgresTest test`: fresh PostgreSQL 17 Testcontainers database, Flyway enabled and Hibernate schema validation. Covers status/timezone behavior, constraints, rollback and lock waits. Requires Docker; tests fail rather than silently skip if Docker is unavailable.
- `mvn -Dspring.profiles.active=test test`: full backend regression suite, including PostgreSQL tests. Legacy H2 tests still produce known enum DDL warnings and are not PostgreSQL correctness evidence.

No development database is used by FacilityPostgresTest. Container lifecycle and cleanup are managed by Testcontainers.
