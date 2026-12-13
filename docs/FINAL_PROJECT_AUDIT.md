# NeedBridge — Final Project Audit

Date: 2026-12-13
Scope: existing repository at `C:\Users\ganes\OneDrive\Desktop\NeedBridge`
Method: source inspection, builds, live API calls against MongoDB Atlas, browser checks in the running dev server.

## 1. Repository shape

| Part | Stack | Status |
|---|---|---|
| `needbridge-frontend` | React 19, Vite 8, Tailwind CSS 4, React Router 7, Axios, Leaflet, Recharts, i18next | Builds, runs on port 5173 |
| `needbridge-backend` | Java 17, Spring Boot 3.2, Spring Security, Spring Data MongoDB, JWT, WebSocket/STOMP | Builds, runs on port 8080, connected to Atlas |
| `needbridge-ai` | Python, FastAPI, spaCy, uvicorn | Runs on port 8000 |

The project is not a git repository (`git status` → "not a git repository"). No commits exist, so every change is local only.

## 2. Defects found and fixed in this session

### Critical

1. **Frontend had no Tailwind output.** `vite.config.js` did not register `@tailwindcss/vite`, so `@import "tailwindcss"` produced no utility classes. Every page rendered unstyled (16px text, no layout). Fixed by adding the plugin.
   - Evidence before fix: `h1` computed font-size 16px, 176 CSS rules total, body unstyled.
   - Evidence after fix: `h1` computed font-size 48px, 244+ rules, header `position: sticky`.

2. **Every registration and login failed.** The default `app.jwt.secret` (`change-me-in-production`) is 184 bits, and JJWT rejects HMAC keys under 256 bits, so `JwtService.generateToken` threw `WeakKeyException`. The user was saved but no token was returned.
   - Fixed in `JwtService.key()`: the secret is now hashed with SHA-256 to derive a 256-bit key. A long random `JWT_SECRET` is still required in production.

3. **Backend source did not compile.** `AiController` used record-style accessors on a Lombok class, `CandidateDto.setText` did not exist, `Map.of` rejected null values, and `RequestService` passed a `Request` to `detectDuplicates(Map)`. Fixed by adding a `detectDuplicates(Request)` overload, using DTO getters, and a null-tolerant map.

4. **Deliveries could never be verified.** No code created a `Fulfilment` record, so `POST /api/v1/fulfilments/{id}/confirm` could never be reached and outstanding quantity never changed. Fixed in `ResourceMatchingService.completeAllocation`: a `PENDING_DELIVERY` fulfilment is created once per completed allocation.

5. **CORS was configured but never enabled.** `CorsConfig` defined a `CorsConfigurationSource` bean, but the security chain did not call `.cors(...)`, so the browser blocked every API call (`net::ERR_FAILED`, "No 'Access-Control-Allow-Origin' header"). Fixed in `SecurityConfig`.

### Functional

6. **No admin endpoint to verify providers.** A provider could not become active, and `POST /api/v1/resources` always returned 403. Added `PATCH /api/v1/admin/users/{id}/verification`.
7. **Providers could not complete their own delivery.** `PATCH /allocations/{id}/complete` allowed only VOLUNTEER and ADMIN. Providers that own the allocation are now allowed.
8. **Hardcoded landing statistics.** The impact section always showed `0`. Added `GET /api/v1/public/stats` (permitted path, aggregates only) and the frontend now reads it.
9. **Hardcoded admin statistics.** `activeProviders`, `activeVolunteers` and `pendingVerification` were fixed at 0 in `AdminService`. They now come from the database.
10. **Wrong sidebar subtitle.** Every role saw "Admin Dashboard" under the logo. Now shows the platform tagline.
11. **Bad credentials returned 403.** `POST /api/v1/auth/login` now returns 401 with `{"error": "Invalid username or password"}`.
12. **Orphan accounts.** `register` saved the user before creating the token. The token is now created first.
13. **Duplicate detection never ran on new requests.** `DuplicateDetectionService` now has a `Request` overload that returns candidate ids and flags; requests are never merged or deleted.
14. **Accessibility warning** ("Blocked aria-hidden on an element because its descendant retained focus") from the closed mobile menu. Replaced `aria-hidden` with `inert`.
15. **Real MongoDB credentials were stored in `needbridge-backend/.env.example`.** Replaced with placeholders. The real URI is now only in the git-ignored `.env`.

## 3. Verified behaviour (this session)

| Check | Result |
|---|---|
| `mvn -q package -DskipTests` | exit 0 |
| `npx vite build` | exit 0, 601 kB JS / 36 kB CSS |
| Backend start with Atlas | `MongoDB ping OK (database=needbridge)`, 2dsphere indexes created |
| `GET /api/v1/public/stats` | 200, real counts |
| Register REQUESTER / PROVIDER / VOLUNTEER | 200 with token |
| Public ADMIN registration | 403 "Admin registration is not permitted via public endpoint" |
| Admin registration with secret | 200; wrong secret → 403 |
| Login (valid / invalid) | 200 / 401 |
| Create request with 2 requirements | 201, priority score and explanation returned |
| Provider creates resource after verification | 200 |
| Matching run | candidate found with score and reason |
| Allocation: accept → dispatch → complete | 200 / 200 / 200 |
| Fulfilment created automatically | `PENDING_DELIVERY` |
| Confirm delivery | 200, `DELIVERED`, requirement `fulfilledQuantity` = 20, request `FULFILLED` |
| RBAC: provider/requester → `/admin/users` | 403 |
| Request without token | 403 |
| Landing page in browser | full structure renders, live stats, map iframe loads |
| Theme light/dark/system | switches, persists in `needbridge-theme` |
| Language EN / தமிழ் / हिन्दी | full page translation, persists in `needbridge-language` |
| Login through the UI | redirect to `/dashboard`, requester dashboard renders |

## 4. Open issues

- **Browser screenshots:** the Freebuff window is covered, so full-page screenshots fail ("has not been drawn yet"). Layout was checked through the DOM and computed styles, not visually.
- **Gemini:** the configured key returns 503 from Google. AI extraction runs on the deterministic fallback.
- **Provider / volunteer dashboard screens:** reached through the UI only for the requester role. The provider and volunteer dashboards were exercised through the API, not through the browser.
- **Admin "Verify" action in the UI** is not wired to the new endpoint; only the API exists.
- **Duplicate detection is lexical** (token overlap), not the multilingual embedding model described in the design.
- **No automated frontend tests** and no end-to-end test suite in the repo.
