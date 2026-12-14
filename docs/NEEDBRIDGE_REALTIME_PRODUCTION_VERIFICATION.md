# NeedBridge — Real-Time Production Verification

Date: 14 December 2026
Scope: cross-dashboard real-time synchronization, WebSocket authorization, notification persistence, inventory safety, production configuration.

Status labels used in this report:

- **PASS** — verified with evidence.
- **FAIL** — tested and failed.
- **NOT TESTED** — not executed.
- **BLOCKED** — needs external access, credentials or a manual action.

---

## 1. Existing implementation findings

The repository already contained a working STOMP-over-SockJS stack. It was repaired, not replaced.

| Item | Finding |
| --- | --- |
| Endpoint | `/ws` (SockJS), broker prefix `/topic`, app prefix `/app` |
| STOMP auth | JWT in the `Authorization` header of the CONNECT frame |
| Session identity | `WebSocketAuthHandler` keeps `sessionId → User` because Spring did not copy the CONNECT principal to SUBSCRIBE frames |
| Subscription check | Backend `isAllowed(user, destination)`; denied SUBSCRIBE returns `null` and is logged |
| Topics | `/topic/admin/events`, `/topic/role/{ROLE}`, `/topic/user/{username}`, `/topic/public/updates` |
| Frontend client | One `RealtimeClient` (`src/services/realtime.js`), exponential backoff, `eventId` de-duplication, status reporting |
| Context | `RealtimeProvider`, `useRealtime`, `useRealtimeEvent` |
| Persistence | MongoDB Atlas via Spring Data; notifications stored in `notifications` |
| Fulfilment rule | Only `DELIVERED` / `CONFIRMED` fulfilments reduce the requirement |

## 2. Defects found and fixed

1. **Dead event channels.** `ResourceService.updateAvailability` sent a raw map to `/topic/resources`, `UnfulfilledNeedService` sent to `/topic/admin/escalations`, and `AdminService.reviewDuplicate` sent to `/topic/duplicates`. No client subscribed to any of them, so those changes never reached a dashboard. All three now publish through `RealtimePublisher` to allowed topics.
2. **Publish before save.** `ResourceService.updateAvailability` published before `repository.save`. Publishing now happens only after a successful save.
3. **Missing event types.** `REQUEST_UPDATED`, `USER_VERIFICATION_UPDATED`, `UNFULFILLED_NEED_ALERT`, `RESOURCE_UPDATED`, `RESOURCE_AVAILABILITY_CHANGED`, `DUPLICATE_REVIEWED` were never published.
4. **No requester notifications for provider actions.** Accept, reject, dispatch and verified delivery created no persisted notification for the requester (or the volunteer). They do now.
5. **Unfulfilled need monitoring was never started.** `processUnfulfilledNeeds()` had no caller and no scheduler. It now runs on a schedule with an open-escalation cooldown.
6. **Render port.** `application.yml` hard-coded `server.port: 8080`; Render sets `PORT`. Now `${PORT:8080}`.
7. **CORS duplicated as a literal.** `CorsConfig` hard-coded origin patterns while `WebSocketBrokerConfig` read `app.cors.allowed-origin-patterns`. Both now read the same property, so REST and STOMP cannot drift apart.
8. **No data refresh after reconnect.** The socket recovered, but a dashboard kept data it fetched before the disconnect. `useRealtimeReconnect` now refetches authoritative REST data in all four dashboards and the notification page.
9. **Event envelope lacked routing fields.** Added `entityType` and a monotonic `version` next to `eventId`, `eventType`, `entityId`, `timestamp`, `status`, `audience`, `data`.
10. **Missing layout fix from the previous step** (provider filter row, volunteer KPI row) — kept in this change set.

## 3. Files changed

Backend (main):

- `realtime/RealtimeEvent.java` — `entityType`, `version`
- `service/RequestService.java` — `REQUEST_UPDATED`, shared safe summary
- `service/AdminService.java` — `USER_VERIFICATION_UPDATED`, `DUPLICATE_REVIEWED` on the admin channel
- `service/ResourceService.java` — publish after save, `RESOURCE_UPDATED`, `RESOURCE_AVAILABILITY_CHANGED`
- `service/ResourceMatchingService.java` — requester/volunteer notifications after allocation actions
- `service/FulfilmentService.java` — requester notification on verified delivery
- `service/UnfulfilledNeedService.java` — `UNFULFILLED_NEED_ALERT` event, persisted admin notification, scheduled scan, cooldown
- `NeedBridgeApplication.java` — `@EnableScheduling`
- `config/CorsConfig.java` — origin patterns from property
- `src/main/resources/application.yml` — `PORT`, scan settings

Backend (test):

- `RequestServiceTest.java` — save-then-publish order, failed save publishes nothing, `REQUEST_UPDATED`
- `ResourceMatchingServiceTest.java`, `FulfilmentServiceTest.java` — new collaborators mocked
- new `ResourceServiceTest.java`, new `UnfulfilledNeedServiceTest.java`

Frontend:

- `services/realtime.js` — passes `entityType`, `version`, `audience`
- `context/RealtimeContext.jsx` — `useRealtimeReconnect`
- `pages/AdminDashboard.jsx`, `RequesterDashboard.jsx`, `ProviderDashboard.jsx`, `VolunteerDashboard.jsx`, `NotificationsPage.jsx` — refetch after reconnect
- `pages/RequestDetailPage.jsx` (from the previous step), `layouts/Header.jsx`, `utils/helpers.js`, `App.jsx`, `components/Common.jsx`

Verification tool: `needbridge-backend/scripts/realtime-cross-role-check.mjs`.

## 4. Backend event flow

Rule used everywhere: **write → save → publish**. `RealtimePublisher.send` catches every exception, so a socket failure never undoes a committed write. REST stays the source of truth.

| Business action | Saved document | Events published after save | Audience |
| --- | --- | --- | --- |
| Create request | `requests` | `REQUEST_CREATED` | admin, provider role, volunteer role, owner, public |
| Edit request | `requests` | `REQUEST_UPDATED` | admin, provider role, volunteer role, owner, public |
| Cancel request | `requests` | `REQUEST_CANCELLED` | admin, provider role, volunteer role, owner, public |
| Admin verify / reject request | `requests`, `audit_logs` | `REQUEST_VERIFIED` / `REQUEST_REJECTED` | admin, owner, public |
| Verify user | `users`, `audit_logs` | `USER_VERIFICATION_UPDATED` | admin, that user |
| Create resource | `resources` | `RESOURCE_UPDATED` | admin, owner provider |
| Edit resource | `resources` | `RESOURCE_UPDATED` | admin, owner provider |
| Change availability | `resources` | `RESOURCE_AVAILABILITY_CHANGED` | admin, owner provider |
| Create allocation | `allocations` (atomic `findAndModify` reservation) | `ALLOCATION_CREATED` | admin, requester, provider, volunteer |
| Accept allocation | `allocations` | `ALLOCATION_ACCEPTED` + notification | admin, requester, provider, volunteer |
| Reject allocation | `allocations` (reservation released) | `ALLOCATION_REJECTED` + notification | admin, requester, provider |
| Dispatch | `allocations`, `resources` | `RESOURCE_DISPATCHED`, `VOLUNTEER_ASSIGNED` + notifications | admin, requester, provider, volunteer |
| Complete delivery | `allocations`, `fulfilments` | `DELIVERY_UPDATED` | admin, requester, provider, volunteer |
| Verify delivery | `fulfilments`, `requests`, `resources` | `DELIVERY_VERIFIED`, `FULFILMENT_UPDATED` + notification | admin, requester, provider, public (safe) |
| Unfulfilled need scan | `escalation_records`, `notifications` | `UNFULFILLED_NEED_ALERT` | admin |
| Notification created | `notifications` | `NOTIFICATION_CREATED` | owner of the notification |

Payloads carry display-safe fields only: request id, title, category, priority, area name, status, counters, allocation quantity and unit. No phone number, no coordinates, no description text, no password, token or email. This was asserted by the cross-role script.

## 5. WebSocket authentication and authorization

- JWT is read from the CONNECT `Authorization` header, verified with `JwtService`, and the authenticated `User` becomes the Principal.
- Expired or invalid tokens are rejected before any subscription is accepted.
- Roles come from the stored user document, never from a client field.
- Every SUBSCRIBE is checked on the server: `/topic/public/**` any signed-in user, `/topic/user/{u}` only that user (admin may read all), `/topic/role/{R}` only that role, `/topic/admin/**` admin only, everything else denied.
- DISCONNECT removes the session entry.
- SockJS is used, so browser clients do not need a custom header on the HTTP handshake; the JWT is sent in the STOMP CONNECT frame.

Evidence: `WebSocketAuthHandlerTest` (9 cases), plus the live run where an outsider account subscribed to `/topic/user/demo.requester` and `/topic/admin/events` and received **0** events.

## 6. Topic and subscription design

Preserved the existing, already-authorized destinations instead of adding a second system:

- `/topic/admin/events`
- `/topic/role/RESOURCE_PROVIDER`, `/topic/role/VOLUNTEER`
- `/topic/user/{username}`
- `/topic/public/updates`

No `/user/queue/**` destinations were introduced. The user topic is protected by the backend ACL and gives the same guarantee. A private-queue migration is listed under limitations as an optional improvement, not a defect.

## 7. Dashboard synchronization

Each dashboard reacts to the event types it owns and refetches authoritative REST data (silent refresh), instead of trusting the event body:

- **Admin**: counters, notifications, open tab (requests, users, resources, audit). `REQUEST_CREATED`, verification, allocation, delivery and fulfilment events all trigger a silent dashboard reload.
- **Requester**: own request list, quantities, status, notifications.
- **Provider**: inventory and allocations, notifications.
- **Volunteer**: tasks and assignments, notifications.
- All four plus the notification page refetch after a reconnect.

Connection state is shown in the header of every dashboard (`Live`, `Connecting`, `Reconnecting`, `Offline`). REST actions still work while the socket is down.

## 8. Notification implementation

- Stored in MongoDB `notifications` with recipient, type, title, message, reference id/type, read flag, read time, created time.
- Created for: new request (admins), cancellation (admins), provider accept/reject, dispatch, verified delivery (requester), volunteer assignment, unfulfilled need (admins).
- Pushed live only after the save, on the recipient's own topic.
- Unread count, mark one read, mark all read, notification list page.
- Notification click opens the related request page (`/dashboard/requests/{id}`).

## 9. Request matching and inventory safety

- Atomic reservation with `findAndModify` on `availableQuantity >= quantity`, so two providers cannot take the same stock.
- Live check: a second allocation of 50 from a 60-unit resource after 50 were reserved returned `400 Insufficient resource quantity available`.
- Rejection and cancellation paths release reserved quantity.
- Completion does **not** reduce the requirement; only verified delivery does (asserted: fulfilled = 0 after `complete`, fulfilled = 50 after `confirm`).
- Duplicate detection stays advisory; nothing is merged or deleted.

## 10. Test and build results

| Check | Result | Evidence |
| --- | --- | --- |
| Backend `mvn -q clean package` with all tests | **PASS** | 56 tests, 0 failures, 0 errors |
| RequestService (save-then-publish, failed save, update) | **PASS** | 8 tests |
| ResourceMatchingService (over-allocation, category, requirement) | **PASS** | 6 tests |
| FulfilmentService (verified quantity, negative quantity) | **PASS** | 2 tests |
| ResourceService (publish after save, invalid status) | **PASS** | 2 tests |
| UnfulfilledNeedService (alert, cooldown, fresh request) | **PASS** | 3 tests |
| WebSocketAuthHandler ACL | **PASS** | 9 tests |
| Controller security and auth | **PASS** | 17 tests |
| Frontend `npx vite build` | **PASS** | build finished, no errors |
| Frontend unit tests | **NOT TESTED** | the project has no test runner (no vitest/jest); frontend behaviour was checked in the browser instead |
| AI service tests | **NOT TESTED** | no AI service files were changed in this step |

## 11. Cross-session real-time test results

Executed with `needbridge-backend/scripts/realtime-cross-role-check.mjs` against the local backend and the real MongoDB Atlas cluster: four independent authenticated STOMP sessions (requester, provider, volunteer, admin) plus one outsider session, and a fifth session opened after a disconnect.

**39 / 39 checks passed.**

Highlights, all observed in the run output:

- Request saved (`201`), `REQUEST_CREATED` reached admin, provider role, volunteer role, owner and public topic.
- Event carried `eventId`, `entityType=REQUEST`, `version=1`, `timestamp`; payload had no phone number and no coordinates.
- Admin verification saved; owner received `REQUEST_VERIFIED`.
- Allocation reserved inventory; owner and provider received `ALLOCATION_CREATED`; a second allocation was refused.
- Volunteer accepted; owner and volunteer received `ALLOCATION_ACCEPTED`.
- Provider dispatched; owner received `RESOURCE_DISPATCHED`; volunteer received `VOLUNTEER_ASSIGNED`.
- Volunteer completed, then verified: admin received `DELIVERY_VERIFIED`, owner and provider received `FULFILMENT_UPDATED`; requirement became 50/50 and status `FULFILLED`.
- Requester notifications saved: "Provider accepted your request", "Delivery on the way", "Delivery verified".
- Request edit produced `REQUEST_UPDATED`; cancel produced `REQUEST_CANCELLED` for admin and owner.
- Availability change produced `RESOURCE_AVAILABILITY_CHANGED` for the admin.
- Outsider session received no private events.
- Reconnected admin session received a new event exactly once.

Browser session (independent of the script, default Chrome profile, 1440×900):

- Admin dashboard open at `/admin`, total requests **23 → 24 without a page reload** after a request was created by a separate process using the requester account; the bell showed an unread badge **9+**.
- The new request appeared in the admin request table after opening the Requests tab.
- Page reload was not performed during the check (`performance.navigation.type = 0`).

## 12. MongoDB persistence verification

- Request, allocation, fulfilment, resource, notification and escalation writes were read back through the REST API after each step.
- Reload proof: the admin table and requester request list read the same data from REST after a fresh request, so data survives a reload and a new login.
- `deliveries`, `fulfilments` and `requests.requirements[].fulfilledQuantity` were consistent with the verified quantity (50 of 50).

## 13. Deployment configuration

Deployed frontend bundle (https://needbridge-frontend-puce.vercel.app) was downloaded and inspected:

| Check | Result | Evidence |
| --- | --- | --- |
| API base URL in the deployed bundle | **PASS** | `https://need-bridge.onrender.com/api/v1` |
| WebSocket URL in the deployed bundle | **PASS** | `https://need-bridge.onrender.com/ws` |
| Hard-coded `localhost:8080` in the deployed bundle | **PASS** | 0 matches |
| Deployed backend reachable | **PASS** | `GET /api/v1/public/stats` returned `200` (58 s cold start, then warm) |
| Deployed CORS preflight from the Vercel origin | **PASS** | `access-control-allow-origin: https://needbridge-frontend-puce.vercel.app`, credentials and `authorization` header allowed |
| Deployed `/ws/info` (SockJS) | **PASS** | `200`, `websocket: true`, CORS header for the Vercel origin |
| Deployed backend runs **this** change set | **BLOCKED** | the Render service still runs the earlier build; redeploy is needed for the new events and the `PORT` fix |

Required environment values (names already read by the code):

Render:

- `MONGO_URI`, `JWT_SECRET` (long random), `ADMIN_SIGNUP_KEY` (or `ADMIN_SECRET_KEY`), `AI_SERVICE_URL`
- `PORT` is provided by Render; the app now honours it
- Optional: `APP_CORS_ALLOWEDORIGINPATTERNS` (Spring relaxed binding for `app.cors.allowed-origin-patterns`), `UNFULFILLED_SCAN_ENABLED`, `UNFULFILLED_SCAN_INTERVAL_MS`
- For demo sign-in: `SEED_DEMO_USERS=true` plus the `DEMO_*` username/password variables
- `FRONTEND_URL` is **not** read by the current code; CORS comes from `app.cors.allowed-origin-patterns`

Vercel:

- `VITE_API_BASE_URL=https://need-bridge.onrender.com`
- `VITE_WS_URL=https://need-bridge.onrender.com/ws`
- `VITE_SHOW_DEMO_LOGIN=false` to hide the demo buttons in a non-demo deployment

No secret value is printed in logs or stored in the frontend.

## 14. Remaining limitations

- **Single instance broker.** The STOMP broker is in memory, so events reach clients connected to the same Render instance. Multiple backend instances would need a broker relay (RabbitMQ/ActiveMQ) or an outbox + fan-out. Not configured.
- **No multi-document transaction.** MongoDB writes happen in sequence and events are published after the last save. A crash between two writes can leave a notification without its event (or the reverse). An outbox collection would close this gap.
- **Public copies for admins.** An admin subscribed to `/topic/admin/events` also receives the safe `/topic/public/updates` copy, so one business change can appear as two different events. Dashboards refetch, so this is harmless but slightly wasteful.
- **Provider opportunity targeting.** Providers receive every new request on the role topic and filter by category in the UI. Category-targeted private events would reduce traffic.
- **`/user/queue/**` destinations** are not used; the ACL-protected user topic is used instead.
- **Unfulfilled scan delay.** Alerts start after the configured interval (10 minutes) and one open escalation per request blocks repeats until it is handled.
- **Demo login.** Demo accounts are refreshed from environment values at start when `SEED_DEMO_USERS=true`. Documented trade-off; disable in a real deployment.
- **Frontend unit tests** do not exist; browser checks and the cross-role script cover the behaviour.

## 15. Exact next deployment steps

1. Commit the change set (done locally; **not pushed** by the agent).
2. Push the branch and let Render rebuild, or run the Render deploy hook. Wait for `/api/v1/public/stats` to answer.
3. Confirm Render has `MONGO_URI`, `JWT_SECRET`, `ADMIN_SIGNUP_KEY`, `AI_SERVICE_URL`; `PORT` is injected by Render.
4. Confirm Vercel has `VITE_API_BASE_URL` and `VITE_WS_URL` as listed above, then redeploy the frontend so the new bundle is served.
5. Run the cross-role script against production by changing `BASE`/`WS` at the top of `needbridge-backend/scripts/realtime-cross-role-check.mjs` to the Render URLs (use `wss://need-bridge.onrender.com/ws/websocket`).
6. Keep two real devices or two browser profiles: requester creates 50 food packets in Hosur; admin, provider and volunteer watch their dashboards; requester confirms the final quantity. Record the request id and compare with MongoDB.
7. Watch Render logs for `Blocked STOMP subscription` lines; they show the ACL doing its job.

## 16. Acceptance summary

| Criterion | Status |
| --- | --- |
| Requester creates a request, saved in MongoDB | **PASS** (local + Atlas) |
| Admin sees it in real time without refresh | **PASS** (39/39 script, browser 23 → 24) |
| Eligible providers see the opportunity in real time | **PASS** (role topic, live session) |
| Volunteers see assignment at the right stage | **PASS** (`VOLUNTEER_ASSIGNED`, `ALLOCATION_ACCEPTED`) |
| Requester sees allocation and fulfilment changes | **PASS** |
| Notifications persisted and pushed | **PASS** |
| Counters and lists stay synchronized | **PASS** (admin counters, request table) |
| Unauthorized users cannot read private streams | **PASS** (backend ACL, outsider received nothing) |
| Reconnection restores current data | **PASS** (resubscribe + refetch; new event once) |
| Works across independent sessions | **PASS** (4 accounts + outsider + reconnect, browser vs. separate process) |
| Core operations work while the socket is down | **PASS** (all actions are REST; they succeeded) |
| Deployed production runs this change set and passed the same test | **BLOCKED** — needs the redeploy steps above |
