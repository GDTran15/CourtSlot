# Facility frontend tasks

Status: F1/F2 checkpoints accepted through the user's continuation requests on 2026-12-16. F3 implemented, verification in progress. F4 not started.

- [x] F1: Tailwind integration, facility DTO types, owner-scoped pages, responsive list/status badges, API/browser checks and beginner reading guide. User authorized proceeding to F2.
- [x] F2: Shared create/edit dialog, changed-field PATCH, validation, preserved drafts, contextual 400/403/404/409/422 errors, saving/focus behavior and Edit reading guide. User accepted continuation with "continue F3".
- [ ] F3: Implement activation/deactivation confirmation, 204 handling, busy-state protection and authoritative refresh. Test success, booking conflict and refresh failure after a committed write. Explain why backend results control UI state.
- [ ] F4: Complete integrated desktop/mobile/keyboard checks, update README, and write the beginner code-reading guide using actual files and an Edit walkthrough. Run build/lint/API/browser checks and record any real-backend smoke limitations.

Dependencies: specification and plan review before F1; F1 -> F2 -> F3 -> F4. Developer review is required before marking tasks Done. Preserve the approved backend contracts and business-rule IDs.
