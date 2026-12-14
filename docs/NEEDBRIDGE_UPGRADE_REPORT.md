# NeedBridge — Upgrade Report

Date: 14 December 2026
What this round changed, why, and what was verified.

---

## 1. Priority list used

| Priority | Work | Result |
| --- | --- | --- |
| P0 | Ownership and role checks on allocation, resource and fulfilment APIs; remove stub endpoints | Done, 12/12 live checks pass |
| P1 | Real-time events for every saved change; requester notifications; reconnect refresh | Done, 39/39 cross-role checks pass |
| P2 | Unfulfilled need scan, alert cooldown, audit-based request history | Done, unit tested |
| P3 | Mobile layout fixes, request detail page, documentation set | Done; screenshots/measurements recorded |

## 2. Files changed in this round

Backend:

- `controller/MatchingController.java` — provider/admin only, own resource only
- `controller/AllocationController.java` — volunteer/admin only, self-accept, allocation read rules
- `controller/ResourceController.java` — availability requires ownership
- `controller/FulfilmentController.java` — ownership on list and single read, stub replaced
- `controller/RequestController.java` — allocation parties may read; history from audit logs
- `repository/AuditLogRepository.java` — history query
- `service/FulfilmentService.java` — `getById`

New verification script:

- `needbridge-backend/scripts/security-ownership-check.mjs` (12 checks)

Previous round (still part of the same change set):

- `realtime/RealtimeEvent.java`, `service/RequestService.java`, `service/AdminService.java`, `service/ResourceService.java`, `service/ResourceMatchingService.java`, `service/UnfulfilledNeedService.java`, `service/FulfilmentService.java`, `NeedBridgeApplication.java`, `config/CorsConfig.java`, `src/main/resources/application.yml`
- tests: `RequestServiceTest`, `ResourceMatchingServiceTest`, `FulfilmentServiceTest`, new `ResourceServiceTest`, new `UnfulfilledNeedServiceTest`
- frontend: `services/realtime.js`, `context/RealtimeContext.jsx`, `pages/RequestDetailPage.jsx`, all four dashboards, `NotificationsPage.jsx`, `Header.jsx`, `helpers.js`, `App.jsx`, `Common.jsx`

## 3. Behaviour now

- Every business write is saved first; the event follows.
- A requester sees: own request, verification, allocation, dispatch, delivery, verified quantity, and notifications for each provider action.
- An admin sees: counters, request table, audit log, resource changes, unfulfilled alerts.
- A provider sees: new requests, its allocations, its inventory changes.
- A volunteer sees: assignments, dispatch, delivery status, notifications.
- A stranger sees: nothing private. Role and ownership checks run on the server.
- After a socket drop the dashboards refetch REST data, so no update is lost.

## 4. Verified results

| Check | Result |
| --- | --- |
| Backend build + all tests | PASS — 56 tests |
| Frontend build | PASS |
| Cross-role real-time run (4 accounts + outsider + reconnect) | PASS — 39/39 |
| Ownership and role run | PASS — 12/12 |
| AI service per-file tests | PASS — 53 tests across 5 files |
| AI English extraction | PASS — FLOOD, Hosur, 30 families, 3 requirements, HIGH, confidence 0.61 |
| AI Tamil extraction | PARTIAL — incident, families and requirements found; location missing |
| Deployed production with this build | BLOCKED — needs redeploy |

## 5. Not changed on purpose

- MongoDB stays. No collection was reset or migrated.
- Spring Boot stays. Controllers stay thin; logic stays in services.
- The FastAPI service stays. No model names were invented.
- The public navbar keeps Home, How It Works, Categories, Impact, Map, About, language, theme, Sign In, Get Started — and no dashboard shortcuts.
- Security was tightened, never relaxed to make a screen work.

## 6. Known cost of the change

- A provider now must own a resource before it can allocate from it. Any older client that allocated on behalf of another provider gets `403`.
- A volunteer can no longer pass another volunteer's id. An admin can still assign by id.
- `GET /fulfilments?requestId=` returns `403` for a stranger instead of a list. The requester and admin are unaffected.
