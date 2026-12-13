# NeedBridge — Real-Time Multi-User Implementation Report

Date: 2026-12-13
Scope: real-time request sharing, sidebar layout, admin verification UI, notification
centre, demo sign-in, end-to-end testing with independent sessions.

Status words used below have one meaning each:

- IMPLEMENTED — code exists and is wired into the running app.
- CONFIGURED — environment or platform setting written down, not executed here.
- BUILD VERIFIED — the build command passed on this machine.
- UNIT TESTED — an automated test passed.
- INTEGRATION TESTED — real MongoDB Atlas + running backend, driven through the API.
- MULTI-SESSION VERIFIED — several independent authenticated sessions observed the
  same live events.
- BROWSER VERIFIED — a real browser showed the result on screen.
- PRODUCTION VERIFIED — checked on the deployed platform. None here.
- BLOCKED / NOT IMPLEMENTED — stated as such.

---

## 1. Initial defects

1. The backend published some events with `convertAndSendToUser(userId, …)` while
   STOMP principals are `User` objects, so user-targeted messages were never
   delivered.
2. No client subscribed to anything: the frontend had no WebSocket library and no
   real-time service.
3. The subscription check accepted any destination, so a signed-in user could
   subscribe to another user's topic or to `/topic/admin/events`.
4. A stale compiled class (`AdminService`) in `target/` crashed startup with
   "Unresolved compilation problem" after an interrupted build.
5. Dashboard content had `lg:ml-64` while the sidebar was `lg:relative` in the
   same flex row. This added a second 16rem offset: the visible gap.
6. Admin request verification had no reject reason, and the requests table
   navigated to `/dashboard/requests/{id}`, a route that does not exist (the
   catch-all redirected the admin to the landing page).
7. `/dashboard/notifications` rendered the role dashboard, not a notification page.
8. sockjs-client threw `ReferenceError: global is not defined` in the browser,
   which broke the whole app.
9. The requester request card overflowed horizontally on a 390 px viewport and
   the floating notification panel covered content on mobile.

## 2. Root causes

- STOMP identity is not copied to later frames in every Spring version, so the
  handler now keeps its own session→user map (see §5).
- The extra left margin was a layout bug, not padding: `ml-64` plus a 16rem
  sidebar column.
- Vite does not define CommonJS `global`, which sockjs-client reads.

## 3. Files changed

Backend (all under `needbridge-backend/src/main/java/com/needbridge/backend/`):

| File | Change |
| --- | --- |
| `realtime/RealtimeEvent.java` (new) | Event envelope: `eventId`, `eventType`, `entityId`, `timestamp`, `status`, `audience`, `data`. |
| `realtime/RealtimePublisher.java` (new) | Fixed destinations, never throws. |
| `security/WebSocketAuthHandler.java` | JWT on CONNECT, session→user map, server-side SUBSCRIBE ACL, DISCONNECT cleanup. |
| `config/WebSocketBrokerConfig.java` | Origin patterns from config, `preservePublishOrder`, SockJS `/ws`. |
| `config/SecurityConfig.java` | `/ws/**` permitAll (the CONNECT frame is authenticated). |
| `config/DemoAdminInitializer.java` | Seeds demo requester/provider/volunteer/admin when `SEED_DEMO_USERS=true`; never touches other accounts. |
| `service/RequestService.java` | `REQUEST_CREATED` to admin, provider role, volunteer role, owner, public; admin notification. |
| `service/AdminService.java`, `controller/AdminController.java` | Verify/reject with reason, audit log, `REQUEST_VERIFIED` / `REQUEST_REJECTED`. |
| `service/ResourceMatchingService.java` | Allocation, dispatch and volunteer events replace old `/topic/allocations` sends. |
| `service/FulfilmentService.java` | `DELIVERY_VERIFIED`, `FULFILMENT_UPDATED`, verified-quantity recalculation. |
| `service/notification/NotificationService.java`, `controller/NotificationController.java` | Push `NOTIFICATION_CREATED` to `/topic/user/{username}`, `notifyAdmins`, `PATCH /read-all`. |
| `model/Notification.java`, `model/Request.java`, `repository/UserRepository.java` | Types, `verificationReason`, `findByRolesContaining`. |

Frontend (under `needbridge-frontend/src/`):

| File | Change |
| --- | --- |
| `services/realtime.js` (new) | STOMP client: JWT CONNECT, resubscribe, exponential backoff, eventId dedupe, status listeners. |
| `context/RealtimeContext.jsx` (new) | `RealtimeProvider` (connect after login, disconnect on logout), `useRealtime`, `useRealtimeEvent`. |
| `layouts/DashboardLayout.jsx` | Sidebar `lg:sticky`, content column without `ml-64`; no double offset. |
| `layouts/Header.jsx` | Live status badge, live unread count, mark-all-read, notification navigation. |
| `pages/NotificationsPage.jsx` (new) | Notification centre: list, filters, mark one, mark all. |
| `pages/AdminDashboard.jsx` | Live counter refresh, reject-with-reason modal, removed broken row link. |
| `pages/RequesterDashboard.jsx`, `ProviderDashboard.jsx`, `VolunteerDashboard.jsx` | Silent refresh on events; mobile overflow and floating panel fixes. |
| `pages/LoginPage.jsx` | One-click demo sign-in for all four roles. |
| `pages/NotificationsPage.jsx` route in `App.jsx` | `/dashboard/notifications`. |
| `services/api.js` | `VITE_WS_URL` default, `verifyRequest(id, verified, reason)`, `markAllAsRead`. |
| `vite.config.js` | `define: { global: 'globalThis' }` for sockjs-client. |

Tests: `src/test/java/.../security/WebSocketAuthHandlerTest.java` (new, 9 tests).

## 4. WebSocket architecture

```
React (SockJS + STOMP) ── JWT on CONNECT ──► /ws
                                            │
                              WebSocketAuthHandler (CONNECT + SUBSCRIBE ACL)
                                            │
                                    SimpleBroker /topic
                                            ▲
Service layer ── save to MongoDB ──► RealtimePublisher ──┘
```

- Publish happens after `repository.save(...)` returns, inside the service method.
  A publishing exception is caught and logged, so a saved request is never rolled
  back because a socket failed.
- REST stays authoritative: every client refetches data after a reconnect.
- Destination list is fixed, so new features cannot broadcast to an arbitrary topic.

## 5. Event types and payload

Envelope (one record for every event):

```json
{
  "eventId": "uuid",
  "eventType": "REQUEST_CREATED",
  "entityId": "<requestId>",
  "timestamp": "2026-12-13T14:20:11Z",
  "status": "PENDING",
  "audience": "ADMIN|ROLE:RESOURCE_PROVIDER|USER:demo.requester|PUBLIC",
  "data": { "requestId": "…", "title": "…", "priority": "HIGH", "area": "Hosur" }
}
```

Emitted types: `REQUEST_CREATED`, `REQUEST_UPDATED`, `REQUEST_VERIFIED`,
`REQUEST_REJECTED`, `REQUEST_MATCHED`, `ALLOCATION_CREATED`, `ALLOCATION_ACCEPTED`,
`ALLOCATION_REJECTED`, `VOLUNTEER_ASSIGNED`, `RESOURCE_DISPATCHED`,
`DELIVERY_UPDATED`, `DELIVERY_VERIFIED`, `FULFILMENT_UPDATED`,
`NOTIFICATION_CREATED`.

`REQUEST_CANCELLED` and `UNFULFILLED_NEED_ALERT` are NOT implemented as live
events; a cancellation is visible after the next REST refresh.

Public payloads carry category, area, priority and status only. No requester
username, phone number, coordinates or token is ever published.

## 6. Subscription rules (enforced on the server)

| Destination | Who may subscribe |
| --- | --- |
| `/topic/public/updates` | any authenticated session |
| `/topic/user/{username}` | that user; ADMIN may read any |
| `/topic/role/{ROLE}` | a user with that role; ADMIN may read any |
| `/topic/admin/events` | ADMIN only |
| anything else | dropped and logged |

A denied SUBSCRIBE returns `null` from the channel interceptor: the frame is
discarded and the client receives nothing on that destination.

Status: IMPLEMENTED, UNIT TESTED, MULTI-SESSION VERIFIED (see §11).

## 7. Sidebar layout fix

- Sidebar: `fixed inset-y-0 left-0 z-50 w-64 shrink-0` for mobile,
  `lg:sticky lg:top-0 lg:h-screen` on large screens.
- Content column: `flex-1 flex flex-col min-w-0` — the old `lg:ml-64` is gone.
- No negative margins anywhere.
- Measured at 1440 px: sidebar `left=0, width=256`; main `left=256, width=1184`;
  `document.scrollWidth=1440` (no horizontal scroll).
- Measured at 390 px: sidebar off-canvas at `left=-256`, main `left=0, width=382`,
  `scrollWidth=382` (no horizontal scroll after the card and panel fixes).

Status: BROWSER VERIFIED for admin and requester; the same layout component is used
by provider and volunteer.

## 8. Admin verification UI

- Green check = verify; red button opens "Reject request" with a required reason.
- The reason is sent to `PATCH /api/v1/admin/requests/{id}/verify` as
  `{ verified: false, reason }`, stored in `verificationReason`, and written to the
  audit log.
- `REQUEST_VERIFIED` / `REQUEST_REJECTED` reaches the admin topic, the owning
  requester, and the public topic after the save.
- User/provider verification uses `PATCH /api/v1/admin/users/{id}/verification`.

Status: IMPLEMENTED, BROWSER VERIFIED (modal on screen, 4 action buttons on the
requests tab), INTEGRATION TESTED (verify returned 200 and emitted events).

## 9. MongoDB verification

- The E2E run used the real Atlas cluster (`needbridge` database).
- Reads after writes confirmed: request `FULFILLED`, `fulfilledQuantity=50`,
  one fulfilment document, resource `available=50 reserved=0 dispatched=50`
  (never negative), and admin notifications containing the request reference.
- Notification documents are persisted before the socket event is published.

Status: INTEGRATION TESTED (real Atlas, single region). Not tested with a replica
failover or a second database.

## 10. Deployment configuration

Frontend (Vercel): `VITE_API_BASE_URL`, `VITE_WS_URL` (must be `wss://`),
`VITE_SHOW_DEMO_LOGIN`. SPA rewrite to `index.html` still required.

Backend (Render): `MONGO_URI`, `JWT_SECRET`, `ADMIN_SIGNUP_KEY`, `ADMIN_SECRET_KEY`,
`AI_SERVICE_URL`, CORS origin patterns, `SEED_DEMO_USERS` for the demo accounts.
Render sets `PORT`; the backend already reads it.

Demo sign-in: `SEED_DEMO_USERS=true` seeds `demo.requester`, `demo.provider`,
`demo.volunteer`, `demo.admin`. The login page shows four one-click buttons
(hidden with `VITE_SHOW_DEMO_LOGIN=false`).

Status: CONFIGURED. No deployment was performed in this task, so production is
NOT verified. Multi-instance broadcasting is NOT implemented: the broker is in
memory and one instance only.

## 11. Multi-session test results

Six independent STOMP sessions, each authenticated with its own JWT, against the
running backend and Atlas:

admin (`demo.admin`), provider (`demo.provider`), volunteer (`demo.volunteer`),
owner (`demo.requester`), an outsider requester created for the test, and a
requester-role subscription used for a negative check.

Result: 33 of 33 checks passed.

Confirmed live, on separate connections:

- `REQUEST_CREATED` reached admin, provider, volunteer and the owning requester.
- The outsider received nothing on `/topic/admin/events` (blocked) and no private
  detail of the request; the public topic copy had no username or phone.
- A requester-role subscription received no private request event.
- Admin verify emitted `REQUEST_VERIFIED` to admin and owner.
- `ALLOCATION_CREATED` reached owner and admin; `ALLOCATION_ACCEPTED` reached admin;
  `RESOURCE_DISPATCHED` reached admin and owner; `DELIVERY_UPDATED` reached owner.
- `DELIVERY_VERIFIED` reached admin, `FULFILMENT_UPDATED` reached owner.
- Final REST state: request `FULFILLED`, fulfilled quantity 50, inventory not
  negative.
- Notifications persisted; `PATCH /notifications/read-all` returned 200.

Browser live check: with the requester dashboard open, a request created through
the API changed "Total Requests" from 2 to 3 and added the card, with no reload.

Status: MULTI-SESSION VERIFIED for the listed events. Not verified: two physical
devices, throttled networks, reconnect after a real network drop.

## 12. Browser verification

- Desktop 1440×900, dark theme: requester dashboard shows sidebar flush to content,
  "Live" badge in the header, stat cards, request list.
  `docs/screenshots/requester-dashboard-realtime.png`
- Mobile 390×844, dark theme: off-canvas sidebar, menu button, no horizontal
  scroll, floating notification panel hidden.
  `docs/screenshots/requester-dashboard-mobile.png`
- Admin, admin login: `demo.admin` landed on `/admin`; requests tab showed the
  Verify/Reject actions; the reject modal opened and showed the reason field.
  `docs/screenshots/admin-reject-modal.png`

Limitation: pointer clicks in the preview panel did not fire the login and reject
buttons, so those two actions were triggered through the page's own DOM
(`form.requestSubmit()`, `button.click()`) while watching the result on screen.
The rest of the interaction used the normal click tool. Console showed no
JavaScript errors after the `global` fix.

Status: BROWSER VERIFIED for the screens above. Light theme, provider and volunteer
dashboards were not opened in this round.

## 13. Build and test results

| Check | Result |
| --- | --- |
| `mvn -q clean package -DskipTests` | pass |
| `mvn -q test -Dtest=AdminAuthControllerTest,AdminApiSecurityTest,AuthControllerTest,WebSocketAuthHandlerTest` | 26 tests, 0 failures (5 + 9 + 3 + 9) |
| `npx vite build` | pass (849 kB bundle, size warning only) |
| Multi-session E2E (real Atlas) | 33/33 checks |
| Browser preview | verified as described in §12 |

No lint script run: the project's `lint` script is `oxlint` and was not part of the
checks executed here.

## 14. Remaining limitations

1. PRODUCTION VERIFIED is absent: nothing was deployed to Vercel or Render.
2. Single-instance broker only. Scaling out needs a shared broker; not implemented.
3. No event outbox. An event is published immediately after `save`; if the
   process dies between the save and the publish, clients recover the state on
   their next REST fetch or reconnect, but the live event is lost.
4. `REQUEST_CANCELLED` and `UNFULFILLED_NEED_ALERT` are not published live.
5. Reconnect was exercised only as code and unit-tested logic, not by dropping a
   real network connection in the browser.
6. The AI service was not running; Gemini status is unchanged (rule-based fallback
   stays active). No AI code was modified in this task.
7. No git repository exists in this folder, so changes are not committed and there
   is no diff history.
8. `docs/DEPLOYMENT_GUIDE.md` describes the platform settings; those settings were
   not applied to any hosted environment.
