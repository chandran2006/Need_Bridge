# NeedBridge — Security Report

Date: 14 December 2026
Scope: authentication, authorization, ownership, secrets, transport, WebSocket, audit.
Status labels: **PASS**, **PARTIAL**, **FAIL**, **NOT IMPLEMENTED**, **BLOCKED**.

---

## 1. Authentication

| Control | Status | Evidence |
| --- | --- | --- |
| Password hashing with BCrypt | PASS | `BCryptPasswordEncoder` bean, used in registration and admin creation |
| JWT signed with `JWT_SECRET` | PASS | `JwtService`; production value comes from the environment |
| JWT expiry enforced | PASS | Expired token rejected by `isTokenValid` |
| Stateless sessions | PASS | `SessionCreationPolicy.STATELESS` |
| Ordinary registration cannot create an admin | PASS | `AuthController` maps `ADMIN` to an error; tested by `AuthControllerTest` |
| Admin creation needs a sign-up key | PASS | `AdminAuthService` reads `ADMIN_SIGNUP_KEY` / `ADMIN_SECRET_KEY`; rate limited |
| Admin sign-in rate limited | PASS | `AdminRateLimiter`, covered by `AdminAuthControllerTest` |

## 2. Authorization and ownership

Verified by `needbridge-backend/scripts/security-ownership-check.mjs` — **15/15 checks pass** against the running backend, and by `OwnershipRulesTest` (19 backend tests) so the rules stay fixed.

| Rule | Result |
| --- | --- |
| A requester cannot create an allocation | 403 |
| A provider cannot reserve another provider's stock | 403 |
| A provider cannot change another provider's resource availability | 403 |
| A requester cannot accept a delivery | 403 |
| A volunteer accepts only for their own account | enforced — body `volunteerId` ignored for non-admins |
| A volunteer cannot take a delivery assigned to another volunteer | 403 |
| Only the assigned volunteer or the owning provider may dispatch or complete a delivery | 403 otherwise |
| A volunteer can list its own delivery work | 200 — `GET /allocations` |
| The volunteer list hides other volunteers' deliveries | verified — 0 foreign ids |
| A provider's resource list shows only its own stock | verified — 0 foreign resources |
| A stranger cannot read another requester's request | 403 |
| A stranger cannot list another request's deliveries | 403 |
| A stranger cannot read an allocation | 403 |
| A provider with an allocation can read the request | 200 |
| Unknown fulfilment id | 404, not a stub body |
| Request history | 200 with audit entries |
| Admin-only APIs | protected by `SecurityConfig` and `@PreAuthorize` |

Public paths are limited to `/api/v1/auth/**`, `/api/v1/public/**`, health, Swagger, `/ws/**` handshake, admin login and first-admin registration.

## 3. WebSocket security

| Control | Status | Evidence |
| --- | --- | --- |
| JWT required on STOMP CONNECT | PASS | `WebSocketAuthHandler`; missing or invalid token closes the frame |
| Identity stored per session | PASS | `sessionId → User` map, removed on DISCONNECT |
| Subscription checked on the server | PASS | `isAllowed` for public, user, role and admin topics |
| Another user's private topic rejected | PASS | locked by `WebSocketAuthHandlerTest`; live outsider session received 0 events |
| Admin topic rejected for non-admin | PASS | same test set and live run |
| Expired token rejected | PASS | unit test |

## 4. Secrets and repository hygiene

| Check | Status | Evidence |
| --- | --- | --- |
| Real secrets in source code | PASS — none found | `git grep` for `AIza…` and `mongodb+srv://user:pass@` in frontend, backend and AI source returned nothing |
| Real `.env` files tracked | PASS — none | only `.env.example` templates are tracked; `.gitignore` covers `.env` and `*.env` |
| Deployed bundle contains localhost or keys | PASS — none | deployed JS contains only the API and WS URLs |
| Logs do not print tokens or passwords | PASS | no token or password logging found in services; Mongo password is masked by the driver |

Left open:

- `needbridge-frontend/.env.production` is tracked. The file is template-protected and could not be read by the tool, so its content is **not verified** here. If it holds a real value, remove it from the repository and use Vercel environment variables.
- `needbridge-frontend/.env.example` does not list `VITE_WS_URL`. Add it by hand; the file is template-protected for automated edits.

## 5. Transport and browser exposure

| Topic | Status | Note |
| --- | --- | --- |
| HTTPS and WSS in production | PASS | Vercel and Render serve HTTPS; deployed `/ws/info` reports `websocket: true` |
| CORS allow-list | PASS | `https://*.vercel.app` and localhost patterns; preflight verified against the deployed origin |
| JWT stored in `localStorage` | PARTIAL | readable by any script on the page, so an XSS bug becomes token theft. An httpOnly cookie would remove this. Documented, not changed |
| Content-Security-Policy | NOT IMPLEMENTED | No CSP header is set |
| Token revocation / logout blacklist | NOT IMPLEMENTED | Logout drops the token on the client only |
| General API rate limiting | NOT IMPLEMENTED | Only admin auth is rate limited |

## 6. Data exposure

| Rule | Status |
| --- | --- |
| Public topic carries no phone, coordinates, description, email or token | PASS — asserted in the cross-role run |
| Precise location shown only to admins and allocation parties | PARTIAL — the request detail exposes the phone to the owner and admin only; providers see the area, not coordinates |
| Notification APIs scoped to the owner | PASS — reads resolve the user from the JWT |
| Error bodies | PASS — `{ "error": "message" }`, no stack trace |

## 7. Audit trail

- `audit_logs` records request create, update, status change, verification, rejection, duplicate review and user verification.
- `GET /requests/{id}/history` now returns those entries instead of a placeholder.
- Admin audit page reads the same collection.

## 8. Recommended next steps, in order

1. Move the JWT to an httpOnly, Secure, SameSite cookie, or shorten its life and add a refresh token.
2. Add a CSP and `X-Content-Type-Options` header at the backend or Vercel edge.
3. Add rate limiting to `/auth/login`, `/auth/register` and `/requests`.
4. Rotate the Atlas password that was shared in an earlier chat and keep it only in Render.
5. Read `needbridge-frontend/.env.production` by hand and remove it if it holds any real value.
6. Disable demo accounts in production (`SEED_DEMO_USERS` unset) once the demo is over.
