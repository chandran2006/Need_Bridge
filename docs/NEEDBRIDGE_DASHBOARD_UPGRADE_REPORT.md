# NeedBridge — Dashboard Upgrade Report

Date: 14 December 2026
This report lists what changed in this round and how it was checked.

## 1. Backend changes

| File | Change |
| --- | --- |
| `controller/RequestController.java` | New `GET /api/v1/requests/available` (provider feed, `RESOURCE_PROVIDER` or `ADMIN`). New `GET /api/v1/requests/{id}/deliveries` (admin, request owner, allocation party). |
| `service/RequestService.java` | `findAvailableForProvider`: open requests whose requirement category and unit match the provider's available stock, with remaining and own quantity. |
| `dto/RequestDtos.java` | `AvailableRequestResponse`, `AvailableRequirement`. |
| `config/DemoAdminInitializer.java` | The demo provider is seeded with an active provider profile, so adding stock works in the demo. |
| `repository/AllocationRepository.java` | Volunteer queue query (own assignments plus open `PENDING` deliveries). |
| `controller/AllocationController.java` | `GET /allocations` list for the signed-in user; accept, dispatch and complete are limited to the assigned volunteer or the owning provider. |
| `service/ResourceMatchingService.java` | `getAllocationsForUser` (admin all, provider own, volunteer queue). |

## 2. Frontend changes

| File | Change |
| --- | --- |
| `services/api.js` | `requestAPI.getAvailable`, `requestAPI.getDeliveries`, `allocationAPI.getMine`. |
| `App.jsx` | Real routes for `/dashboard/new`, `/dashboard/tracking`, `/dashboard/history`, `/dashboard/profile`, `/dashboard/provider/{available,allocations,inventory,history}`, `/dashboard/volunteer/{assignments,history}`, and the notifications page under each role prefix. |
| `layouts/Sidebar.jsx` | Provider and volunteer navigation now lists only working modules; requester gets Delivery Tracking. |
| `pages/ProviderDashboard.jsx` | Renders a module from the URL: resources, available requests, allocations, inventory, history. |
| `pages/provider/ProviderSections.jsx` | New: available requests with an offer modal, allocations with real actions, inventory table, delivery history. |
| `pages/VolunteerDashboard.jsx` | Renders the assignment and history module from the URL. |
| `pages/volunteer/VolunteerSections.jsx` | New: assignment list with accept, start, complete and a detail modal; history. |
| `pages/RequesterDashboard.jsx` | Renders tracking and history from the URL; `/dashboard/new` opens the create form. |
| `pages/requester/RequesterSections.jsx` | New: delivery tracking (allocations, verified quantity, outstanding quantity, delivery records) and audit history. |
| `pages/ProfilePage.jsx` | New: profile for every role, read from `/auth/me`, saved with `/auth/profile`. |

## 3. Behaviour that is now correct

- One request reaches the provider feed only when the provider has stock in the same category and a compatible unit. The allocation can then be created without a unit error.
- The requester sees allocation and delivery records for their own request only.
- The volunteer sees open deliveries and own assignments, never another volunteer's delivery.
- Provider actions (reject, dispatch, complete) and volunteer actions (accept, start, complete) are authorized on the backend.
- Every new module refreshes on the matching real-time events and after a reconnect.

## 4. Checks run

| Check | Result |
| --- | --- |
| `mvn -q test` | PASS — 82 tests, 0 failures |
| `npx vite build` | PASS |
| `node scripts/cross-dashboard-flow-check.mjs` | PASS — 27/27 |
| `node scripts/security-ownership-check.mjs` | PASS — 15/15 |
| `node scripts/realtime-cross-role-check.mjs` | PASS — 39/39 |
| Browser, desktop and 390 px | PASS for the pages checked |
| Console errors on the new pages | none |

## 5. Not done (honest list)

- Nearby request distance filter (needs coordinates on both sides; the search endpoint exists).
- Separate verification-status and settings pages; the profile page shows verification state instead.
- Resource edit and deactivate forms in the UI (the API supports them).
- Delivery proof upload, problem report, and extra delivery states `PICKED_UP` / `IN_TRANSIT`.
- Admin tabs for allocations, fulfilments, duplicates, unfulfilled needs, settings and exports.
- Production deployment of this change set (see `NEEDBRIDGE_FINAL_ACCEPTANCE_REPORT.md`).
